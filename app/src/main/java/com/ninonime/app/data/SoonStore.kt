package com.ninonime.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.source.SourceHttp
import com.ninonime.app.data.source.SourceRanges
import com.ninonime.app.data.source.SourceRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** Bentuk umum untuk kartu, Simpan, dan Favorit. */
fun SoonAnime.toAnime() = Anime(
    id = id, title = title, alt = english.ifEmpty { native }, cover = cover, eps = eps.takeIf { it > 0 }, status = "Not yet aired", type = format,
    year = y.takeIf { it > 0 }, duration = if (minutes > 0) "$minutes menit" else "", studios = studios, genres = genres, synopsis = synopsis, trailer = trailer,
    from = SoonLogic.day(this)?.toString().orEmpty(), category = ContentCategory.ANIME, sourceId = SRC_SOON,
)

/**
 * Anime Segera Tayang: daftar Beranda, rincian halaman Info, dan perpindahannya ke sumber streaming setelah rilis.
 * - Data dari AniList (nomor MyAnimeList ikut di dalamnya); tidak menjawab = Tenrai, penerus Jikan yang bentuk jawabannya sama. Keduanya tanpa kunci.
 * - Disimpan di HP 12 jam. Gagal memuat = daftar lama tetap dipakai.
 * - Yang sudah ditemukan di sumber streaming dicatat permanen ([linkOf]), jadi halamannya langsung membuka versi tetapnya.
 */
object SoonStore {
    private const val TTL = 12L * 3600_000
    private const val TENRAI = "https://api.tenrai.org/v1"
    private const val MISS_TTL = 30L * 60_000
    private const val FIELDS = "idMal isAdult title{romaji english native} synonyms coverImage{extraLarge large} format episodes duration genres source(version:3) season seasonYear " +
        "startDate{year month day} description(asHtml:false) trailer{id site} studios(isMain:true){nodes{name}} popularity nextAiringEpisode{airingAt episode}"
    private const val Q_LIST = "query(\$from:FuzzyDateInt,\$to:FuzzyDateInt){" +
        "near:Page(perPage:30){media(type:ANIME,status:NOT_YET_RELEASED,isAdult:false,countryOfOrigin:\"JP\",startDate_greater:\$from,startDate_lesser:\$to,sort:POPULARITY_DESC){$FIELDS}} " +
        "loved:Page(perPage:12){media(type:ANIME,status:NOT_YET_RELEASED,isAdult:false,countryOfOrigin:\"JP\",sort:POPULARITY_DESC){$FIELDS}}}"
    private const val Q_ONE = "query(\$id:Int){one:Page(perPage:1){media(idMal:\$id,type:ANIME){$FIELDS}}}"

    private var sp: SharedPreferences? = null
    private val gate = Mutex()
    private var at = 0L
    /** Rincian yang pernah dibuka atau disimpan di luar daftar Beranda: id → (waktu, isi). */
    private val seen = LinkedHashMap<Int, Pair<Long, SoonAnime>>()
    private val missAt = HashMap<Int, Long>()

    /** null = belum pernah dimuat. */
    var items by mutableStateOf<List<SoonAnime>?>(null); private set
    var failed by mutableStateOf(false); private set

    /** Naik tiap kali simpanan dipindahkan ke versi tetapnya ([moveSaved]). */
    var moved by mutableStateOf(0); private set

    private val now get() = System.currentTimeMillis()

    fun init(ctx: Context) {
        if (sp != null) return
        val p = ctx.applicationContext.getSharedPreferences("nn_soon", Context.MODE_PRIVATE); sp = p
        read(p.getString("list", null)).let { if (it.isNotEmpty()) { items = SoonLogic.order(it, now); at = p.getLong("list_at", 0) } }
        read(p.getString("seen", null)).forEach { seen[it.id] = 0L to it }
        SoonReminder.init(ctx.applicationContext)
    }
    private fun read(raw: String?): List<SoonAnime> =
        runCatching { (Supa.json.parseToJsonElement(raw.orEmpty()) as? JsonArray)?.mapNotNull { (it as? JsonObject)?.let(SoonLogic::fromJson) } }.getOrNull().orEmpty()

    /** Yang sudah ditemukan di sumber streaming tidak lagi "segera tayang". */
    val shown: List<SoonAnime> get() = items.orEmpty().filter { linkOf(it.id) == null }.take(20)

    suspend fun load(force: Boolean = false) = gate.withLock {
        if (!force && items != null && now - at < TTL) return@withLock
        val got = quiet { fetchList() }.orEmpty()
        if (got.isEmpty()) { failed = items == null; return@withLock }
        items = SoonLogic.order(got, now); at = now; failed = false
        sp?.edit()?.putString("list", SoonLogic.encode(got))?.putLong("list_at", at)?.apply()
        SoonReminder.refresh(got)
    }

    private suspend fun fetchList(): List<SoonAnime> {
        val t = SoonLogic.today(now); fun fuzzy(d: java.time.LocalDate) = d.year * 10_000 + d.monthValue * 100 + d.dayOfMonth
        val a = quiet { SoonLogic.parseAniList(AnimeExtras.ask(Q_LIST, buildJsonObject { put("from", fuzzy(t.minusDays(30))); put("to", fuzzy(t.plusDays(200))) })) }.orEmpty()
        return a.ifEmpty { SoonLogic.parseTenrai(tenrai("/seasons/upcoming?sfw=true&limit=25")) }
    }
    private suspend fun fetchOne(id: Int): SoonAnime? =
        quiet { SoonLogic.parseAniList(AnimeExtras.ask(Q_ONE, buildJsonObject { put("id", id) })).firstOrNull { it.id == id } }
            ?: quiet { (tenrai("/anime/$id/full")["data"] as? JsonObject)?.let(SoonLogic::fromTenrai)?.takeIf { it.id == id } }

    private val http by lazy { SourceHttp.client.newBuilder().callTimeout(15, TimeUnit.SECONDS).build() }
    private suspend fun tenrai(path: String): JsonObject = withContext(Dispatchers.IO) {
        http.newCall(Request.Builder().url(TENRAI + path).header("Accept", "application/json").build()).execute().use { r ->
            if (!r.isSuccessful) throw ApiError("HTTP ${r.code}", r.code)
            Supa.json.parseToJsonElement(r.body?.string().orEmpty()) as JsonObject
        }
    }
    private suspend fun <T> quiet(block: suspend () -> T): T? = try { block() } catch (e: CancellationException) { throw e } catch (_: Exception) { null }

    fun cached(id: Int): SoonAnime? = seen[id]?.second ?: items?.firstOrNull { it.id == id }

    /** Rincian satu judul; yang di HP dipakai selama belum 12 jam. null = tidak ditemukan dan belum pernah tersimpan. */
    suspend fun info(id: Int, force: Boolean = false): SoonAnime? {
        val old = cached(id)
        val fresh = seen[id]?.let { now - it.first < TTL } == true || (items?.any { it.id == id } == true && now - at < TTL)
        if (old != null && fresh && !force) { keep(old); return old }
        return fetchOne(id)?.also(::keep) ?: old
    }
    private fun keep(s: SoonAnime) {
        seen.remove(s.id); seen[s.id] = now to s
        while (seen.size > 60) seen.remove(seen.keys.first())
        sp?.edit()?.putString("seen", SoonLogic.encode(seen.values.map { it.second }))?.apply()
    }

    /** Apakah halaman [id] ini Segera Tayang. Notifikasi pengingat dan daftar lama tidak membawa sumbernya, jadi dikenali dari yang pernah dilihat. */
    fun isSoon(id: Int, sourceId: String): Boolean =
        id in 1 until SourceRanges.KISSKH && (sourceId == SRC_SOON || sourceId.isEmpty() && (cached(id) != null || SoonReminder.has(id) || linkOf(id) != null))

    // ---------------------------------------------------------------- perpindahan ke sumber streaming
    /** Versi tetap judul ini yang sudah pernah ditemukan. */
    fun linkOf(id: Int): Anime? {
        val f = sp?.getString("link_$id", null)?.split('\t')?.takeIf { it.size == 5 } ?: return null
        val real = f[0].toIntOrNull() ?: return null
        return Anime(id = real, title = f[3], cover = f[4], category = ContentCategory.ANIME, sourceId = f[1], sourceKey = f[2]).takeIf { SourceRanges.consistent(real, it.category, it.sourceId) }
    }
    private fun link(id: Int, a: Anime) {
        fun c(s: String) = s.replace('\t', ' ')
        sp?.edit()?.putString("link_$id", listOf("${a.id}", a.sourceId, a.sourceKey, a.title, a.cover).joinToString("\t", transform = ::c))?.apply()
    }

    /**
     * Mencari judul ini di semua sumber Anime (Samehadaku, Kuronime, dan cadangannya) lewat judul romaji, Inggris, dan judul lainnya. Yang ditemukan harus
     * benar-benar punya episode dan masuk akal sebagai rilis baru ([SoonLogic.plausible]), jadi versi lama yang berjudul sama tidak tertukar.
     * null = belum ada di mana pun; tidak dicari ulang selama 30 menit kecuali [force].
     */
    suspend fun find(s: SoonAnime, force: Boolean = false): Anime? {
        linkOf(s.id)?.let { return it }
        if (!force && now - (missAt[s.id] ?: 0L) < MISS_TTL) return null
        val wants = SoonLogic.wants(s)
        val queries = (wants.take(3).flatMap { AnimeExtrasLogic.queryVariants(it) } + SourceRanges.searchQueries(s.title)).distinctBy { it.lowercase() }.take(5)
        val tried = HashSet<Int>()
        var asked = 0
        for (q in queries) {
            val hits = quiet { withTimeoutOrNull(20_000) { SourceRegistry.searchIn(ContentCategory.ANIME, q, "", 1).items } } ?: continue
            asked++
            val left = hits.filter { it.id !in tried && !it.type.equals("BD", true) }.toMutableList()
            for (n in 0 until 3) {
                val hit = left.getOrNull(AnimeExtrasLogic.bestTitleMatch(wants, left.map { listOf(it.title, it.alt) }) ?: break) ?: break
                left.remove(hit); tried += hit.id
                val real = quiet { verify(s, hit) } ?: continue
                link(s.id, real); return real
            }
        }
        if (asked > 0) missAt[s.id] = now          // semua sumber gagal dihubungi bukan berarti belum rilis
        return null
    }
    private suspend fun verify(s: SoonAnime, hit: Anime): Anime? {
        val a = SourceRegistry.infoFor(hit.id, hit.category, hit.sourceId, hit.sourceKey, hit.title)
        val year = a.year ?: Regex("(19|20)\\d{2}").find(a.from)?.value?.toIntOrNull()
        val eps = SourceRegistry.episodes(a).size
        if (!SoonLogic.plausible(s, year, eps, now)) return null
        return a.copy(cover = a.cover.ifEmpty { hit.cover }).also(AnimeCache::put)
    }

    /**
     * Simpanan judul ini dipindahkan ke versi tetapnya [real]: versi tetap disimpan dulu, baru yang lama dilepas, jadi gagal di tengah tidak menghilangkan apa pun
     * dan diulang saat halamannya dibuka lagi. Pengingat yang menyala menjadi lonceng episode baru.
     */
    suspend fun moveSaved(id: Int, real: Anime) {
        quiet {
            val reminded = SoonReminder.isOn(id)
            if (Social.savedState(id).saved) {
                Social.save(real, notify = if (reminded) true else null)
                Social.unsave(id); Library.remove(id); moved++; Library.load()
            }
            SoonReminder.off(id)
        }
    }
}
