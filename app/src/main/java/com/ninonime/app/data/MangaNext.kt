package com.ninonime.app.data

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.komik.KOMIK_SOURCES
import com.ninonime.app.data.komik.KomikApi
import com.ninonime.app.data.komik.KomikBackup
import com.ninonime.app.data.komik.KomikChapter
import com.ninonime.app.data.komik.KomikHistItem
import com.ninonime.app.data.komik.KomikLibrary
import com.ninonime.app.data.source.SourceHttp
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.Request

/** Komik di sumber Ninokuu yang dituju tombolnya. */
data class MangaTarget(val src: String, val id: String, val title: String, val cover: String)

/**
 * Tombol "Lanjut ke Manga" di satu halaman Info (HP dan PC). Tombolnya tampil begitu manganya diketahui; chapter dan sumbernya menyusul di
 * latar belakang, dan apa pun yang gagal atau lambat hanya membuat tulisannya tetap "Lanjut ke Manga".
 */
@Stable
class MangaNext {
    var rel by mutableStateOf<MangaRel?>(null); private set
    /** Baris riwayat baca manga ini, bila sudah pernah dibuka. */
    var read by mutableStateOf<KomikHistItem?>(null); private set
    var from by mutableStateOf<MangaFrom?>(null); private set
    var busy by mutableStateOf(false); private set

    val label: String get() {
        val r = read; val f = from
        return when {
            r != null -> if (r.chapter.any { it.isDigit() }) "Lanjut baca ch. ${r.chapter}" else "Lanjut baca manganya"
            f != null -> "Lanjut ke Manga · Ch. ${f.ch}"
            else -> "Lanjut ke Manga"
        }
    }
    /** Catatan di bawah tombol, hanya bila animenya melompati sebagian cerita. */
    val note: String? get() = if (read == null && from?.jumps == true) "Animenya melewatkan beberapa chapter sebelum ini." else null

    suspend fun load(a: Anime, x: DetailExtras) {
        val m = x.manga ?: return
        rel = m
        if (!KomikLibrary.loaded) KomikLibrary.loadLocalSnapshot()          // salinan di perangkat; tidak mengambil apa pun dari server
        read = KomikLibrary.hist.firstOrNull { MangaNextLogic.same(m.titles, it.title) }
        // batas adaptasi baru berarti setelah semua episodenya tayang
        if (read != null || from != null || statusName(a).let { it != "Tamat" && !it.equals("Completed", true) }) return
        try {
            val end = MangaBaka.end(m.id) ?: return
            val next = MangaNextLogic.next(end, x.about?.titles.orEmpty() + a.title, a.type, x.relations) ?: return
            val t = find(m) ?: return
            if (MangaShelf.confirmed(m.id) != next.ch) {
                val d = KomikApi.detail(t.src, t.id)
                if (!MangaNextLogic.has(d.chapters.map { it.ch }, next.ch, d.moreOffset != null)) return
                MangaShelf.keep(m.id, t, next.ch)
            }
            from = next
        } catch (e: CancellationException) { throw e } catch (_: Exception) { /* tanpa chapter; tombolnya tetap bisa dipakai */ }
    }

    /** Tombol diketuk: komik yang dibuka, atau null bila tidak ada judul yang persis sama (dibuka pencarian). */
    suspend fun open(): MangaTarget? {
        val m = rel ?: return null
        read?.let { return MangaTarget(it.src, it.id, it.title, it.cover) }
        busy = true
        return try {
            withTimeoutOrNull(12_000) { find(m) }?.also { t -> from?.let { MangaStart.at[t.src + "|" + t.id] = it.ch } }
        } catch (e: CancellationException) { throw e } catch (_: Exception) { null } finally { busy = false }
    }

    private suspend fun find(m: MangaRel): MangaTarget? {
        MangaShelf.known(m.id)?.let { return it }
        if (MangaShelf.missing(m.id)) return null
        val ready = KOMIK_SOURCES.filter { it.ready }.map { it.id }
        var failed = false
        for (src in ready.sortedBy { s -> KomikBackup.BK_SOURCE_PRIORITY.indexOf(s).let { if (it < 0) 99 else it } }) for (t in m.titles) {
            val items = try { KomikApi.browse(src, q = KomikBackup.titleQ(t), limit = 12).items } catch (e: CancellationException) { throw e } catch (_: Exception) { failed = true; break }
            items.firstOrNull { MangaNextLogic.same(m.titles, it.title, it.alt) }?.let { hit -> return MangaTarget(hit.src, hit.id, hit.title, hit.cover).also { MangaShelf.keep(m.id, it, "") } }
        }
        if (!failed) MangaShelf.miss(m.id)
        return null
    }
}

/** Chapter pembuka untuk komik yang dibuka dari halaman anime; hanya selama aplikasi terbuka dan kalah oleh riwayat baca. */
object MangaStart {
    val at = mutableStateMapOf<String, String>()
    fun of(src: String, id: String, all: List<KomikChapter>): KomikChapter? {
        val n = at["$src|$id"]?.toDoubleOrNull()?.toInt() ?: return null
        return all.mapNotNull { c -> c.ch.trim().replace(',', '.').toDoubleOrNull()?.let { it to c } }.filter { it.first.toInt() == n }.minByOrNull { it.first }?.second
    }
}

/** Batas chapter tiap season dari MangaBaka (gratis, tanpa kunci). Disimpan 7 hari; setelah gagal tidak dicoba lagi selama 10 menit. */
private object MangaBaka {
    private val http by lazy { SourceHttp.client.newBuilder().callTimeout(4, TimeUnit.SECONDS).build() }
    private val notes = Notes("nn_manga_end", 7 * 86_400_000L)
    @Volatile private var restUntil = 0L

    /** "" = tidak tercatat di sana; null = belum bisa diketahui. */
    suspend fun end(id: Int): String? {
        notes.get("$id")?.let { return it.firstOrNull().orEmpty() }
        if (System.currentTimeMillis() < restUntil) return null
        val got = withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder().url("https://api.mangabaka.org/v1/source/anilist/$id?with_series=true").header("Accept", "application/json").header("User-Agent", "NinoNime (https://ninokuu.site)").build()
                http.newCall(req).execute().use { r -> if (r.code == 404) "" else if (r.isSuccessful) parse(r.body?.string().orEmpty()) else null }
            }.getOrNull()
        }
        if (got == null) restUntil = System.currentTimeMillis() + 600_000 else notes.put("$id", got)
        return got
    }

    private fun parse(text: String): String {
        val data = (Supa.json.parseToJsonElement(text) as? JsonObject)?.get("data") as? JsonObject
        val series = (data?.get("series") as? JsonArray)?.firstOrNull() as? JsonObject
        return (((series?.get("anime") as? JsonObject)?.get("end")) as? JsonPrimitive)?.contentOrNull.orEmpty()
    }
}

/** Komik yang sudah ditemukan untuk sebuah manga AniList (7 hari), dan yang memang tidak ada (1 hari), supaya tidak dicari berulang kali. */
private object MangaShelf {
    private val found = Notes("nn_manga_found", 7 * 86_400_000L)
    private val none = Notes("nn_manga_none", 86_400_000L)
    fun known(id: Int): MangaTarget? = found.get("$id")?.takeIf { it.size >= 4 }?.let { MangaTarget(it[0], it[1], it[2], it[3]) }?.takeIf { t -> KOMIK_SOURCES.any { it.id == t.src && it.ready } }
    fun confirmed(id: Int): String = found.get("$id")?.getOrNull(4).orEmpty()
    fun keep(id: Int, t: MangaTarget, ch: String) = found.put("$id", t.src, t.id, t.title, t.cover, ch)
    fun missing(id: Int) = none.get("$id") != null
    fun miss(id: Int) = none.put("$id", "")
}

/** Catatan kecil di perangkat, satu baris per kunci; yang kedaluwarsa atau terlama dibuang. */
private class Notes(private val name: String, private val ttl: Long) {
    private var rows: LinkedHashMap<String, List<String>>? = null

    private fun open(): LinkedHashMap<String, List<String>> = rows ?: LinkedHashMap<String, List<String>>().also { m ->
        Supa.prefs().getString(name, null).orEmpty().split('\n').map { it.split('\t') }.filter { it.size >= 3 }.forEach { m[it[0]] = it.drop(1) }
        rows = m
    }
    @Synchronized fun get(key: String): List<String>? = open()[key]?.takeIf { r -> System.currentTimeMillis() - (r[0].toLongOrNull() ?: 0L) < ttl }?.drop(1)
    @Synchronized fun put(key: String, vararg values: String) {
        val m = open(); m.remove(key)
        m[key] = listOf("${System.currentTimeMillis()}") + values.map { it.replace('\t', ' ').replace('\n', ' ') }
        while (m.size > 200) m.remove(m.keys.first())
        Supa.prefs().edit().putString(name, m.entries.joinToString("\n") { (k, v) -> k + "\t" + v.joinToString("\t") }).apply()
    }
}
