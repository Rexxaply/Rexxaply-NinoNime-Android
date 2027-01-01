package com.ninonime.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/**
 * Koleksi tab Favorit: daftar simpanan dari server (nn_saved_list), disimpan di memori supaya tab langsung tampil saat dibuka lagi.
 * [items] null = belum dimuat. Perubahan dari halaman Info (Simpan/lonceng) ikut lewat [apply]/[remove].
 */
object Library {
    var items by mutableStateOf<List<SavedItem>?>(null)
        private set
    var failed by mutableStateOf(false)
        private set

    /** [items] tanpa judul Drama selama Drama masih "Coming Soon" (build global); null = belum dimuat. */
    val shown: List<SavedItem>? get() = items?.let { l -> if (com.ninonime.app.data.source.drama.DramaConfig.open) l else l.filter { it.category != ContentCategory.DRAMA } }

    suspend fun load() {
        try { items = Social.savedList(); failed = false; LibraryDisk.save() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { failed = true }
    }

    /** Keadaan tayang item: dari data anime yang sedang dikenal (paling baru) → kolom tersimpan → null bila tak diketahui. */
    fun airOf(s: SavedItem): AirState? {
        (com.ninonime.app.data.source.MetadataCache.get(s.id)?.takeIf { it.status.isNotEmpty() || it.airing } ?: AnimeCache.get(s.id)?.takeIf { it.status.isNotEmpty() })
            ?.let { libraryAir(it) }?.let { return it }
        return libraryAir(s.air)
    }

    /** Pengelompokan Favorit: status dinormalkan (huruf besar-kecil & istilah sumber diabaikan); null hanya bila benar-benar tak diketahui. Beda dengan Jadwal, hari siaran tidak dipersyaratkan. */
    fun libraryAir(a: Anime): AirState? {
        if (airState(a) == AirState.TAMAT) return AirState.TAMAT
        val byText = libraryAir(a.status)
        return when {
            byText == AirState.TAMAT -> AirState.TAMAT
            a.airing -> AirState.ONGOING
            byText != null -> byText
            else -> airState(a).takeIf { it == AirState.DITUNDA }
        }
    }

    fun libraryAir(raw: String): AirState? {
        val t = raw.trim().lowercase()
        return when {
            t.isEmpty() -> null
            t == "tamat" || listOf("complet", "finished", "selesai", "ended").any { t.contains(it) } -> AirState.TAMAT
            t == "end" -> AirState.TAMAT
            t == "ditunda" -> AirState.DITUNDA
            listOf("ongoing", "airing", "currently", "berlangsung").any { t.contains(it) } -> AirState.ONGOING
            else -> runCatching { AirState.valueOf(raw.trim().uppercase()) }.getOrNull()?.takeIf { it != AirState.OTHER }
        }
    }

    /** Isi awal dari salinan di HP (hanya bila belum ada data dari server). */
    fun seed(l: List<SavedItem>) { if (items == null) items = l }

    fun setNotify(id: Int, on: Boolean) { items = items?.map { if (it.id == id) it.copy(notify = on && notifyAllowed(it.category)) else it } }
    fun remove(id: Int) { items = items?.filter { it.id != id }; LibraryDisk.save() }
    fun forget() { items = null; failed = false; LibraryDisk.forget() }
}

/** Satu baris Riwayat: episode terakhir yang dibuka suatu anime. [posMs]/[durMs] = posisi & panjang tontonan (0 = belum diketahui). */
data class WatchEntry(
    val animeId: Int, val title: String, val cover: String, val category: ContentCategory, val sourceId: String,
    val episode: Int, val posMs: Long, val durMs: Long, val at: Long, val sourceKey: String = "",
) {
    val progress get() = if (durMs > 0) (posMs.toFloat() / durMs).coerceIn(0f, 1f) else 0f
    /** Item untuk dibuka ke Info: data lengkap dari [AnimeCache] bila ada, dilengkapi sumber & kunci judul yang tersimpan di riwayat; entri lama tanpa keduanya tetap membawa judul (dicocokkan ulang lewat judul). */
    val anime get() = withStoredSource(AnimeCache.get(animeId), Anime(id = animeId, title = title, cover = cover, category = category, sourceId = sourceId, sourceKey = sourceKey))
}

/**
 * Item rintisan dari penyimpanan HP (riwayat tonton, lalu favorit) untuk id [id]; null bila tidak ada. Dipakai saat halaman Info dipulihkan
 * setelah aplikasi dimatikan sistem (AnimeCache di RAM kosong, tapi sumber & kunci judulnya masih tersimpan).
 */
fun storedAnime(id: Int): Anime? {
    WatchHistory.ensure()
    WatchHistory.entries.firstOrNull { it.animeId == id }?.let { return Anime(id = id, title = it.title, cover = it.cover, category = it.category, sourceId = it.sourceId, sourceKey = it.sourceKey) }
    LibraryDisk.restore()      // daftar favorit di memori belum termuat setelah proses baru pulih → pulihkan salinan lokal di HP
    return Library.items?.firstOrNull { it.id == id }?.let { Anime(id = id, title = it.title, cover = it.cover, category = it.category, sourceId = it.sourceId, sourceKey = it.sourceKey) }
}

/** Gabungkan item cache dengan item rintisan dari penyimpanan (riwayat/favorit): sumber & kunci yang kosong di cache diisi dari rintisan. */
fun withStoredSource(cached: Anime?, stub: Anime): Anime {
    if (cached == null) return stub
    val sameSource = cached.sourceId.isEmpty() || stub.sourceId.isEmpty() || cached.sourceId == stub.sourceId
    return cached.copy(
        title = cached.title.ifEmpty { stub.title }, cover = cached.cover.ifEmpty { stub.cover },
        sourceId = cached.sourceId.ifEmpty { stub.sourceId },
        sourceKey = if (cached.sourceKey.isEmpty() && sameSource) stub.sourceKey else cached.sourceKey,
    )
}

/**
 * Riwayat tontonan, disimpan di HP (SharedPreferences, terpisah per akun). Satu anime = satu baris (episode terakhir),
 * ditambah daftar semua episode yang pernah ditonton ([EpState]). Pemutar (tahap 6) cukup memanggil [record] saat episode dibuka
 * dan tiap beberapa detik dengan posisi terbaru; tab Favorit, Terakhir Ditonton di Beranda, dan penanda merah muda di daftar episode ikut otomatis.
 */
object WatchHistory {
    private const val MAX = 200
    private fun key() = "watch_${Supa.session?.userId ?: "anon"}"

    var entries by mutableStateOf<List<WatchEntry>>(emptyList())
        private set

    /** [entries] tanpa judul Drama selama Drama masih "Coming Soon" (build global). Dipakai semua daftar yang tampil; data aslinya tidak dihapus. */
    val shown: List<WatchEntry> get() = if (com.ninonime.app.data.source.drama.DramaConfig.open) entries else entries.filter { it.category != ContentCategory.DRAMA }
    private var watchedEps = HashMap<Int, MutableSet<Int>>()
    private var loadedFor: String? = null

    /** Muat dari penyimpanan bila akun berganti. Aman dipanggil berulang. */
    fun ensure() {
        val k = key()
        if (loadedFor == k) return
        loadedFor = k
        if (Supa.session != null) WatchSync.onForeground(force = true)       // akun baru masuk / berganti: ambil riwayat dari perangkat lain
        val raw = Supa.prefs().getString(k, null)
        val root = runCatching { Json.parseToJsonElement(raw.orEmpty()) as? JsonObject }.getOrNull()
        entries = (root?.get("e") as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let(::entryOf) }
        watchedEps = HashMap()
        (root?.get("w") as? JsonObject)?.forEach { (id, v) ->
            val i = id.toIntOrNull() ?: return@forEach
            watchedEps[i] = (v as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.intOrNull }.toMutableSet()
        }
    }

    private fun entryOf(o: JsonObject): WatchEntry? {
        fun s(k: String) = (o[k] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty()
        fun l(k: String) = (o[k] as? JsonPrimitive)?.longOrNull ?: 0L
        val id = l("id").toInt().takeIf { it != 0 } ?: return null
        return WatchEntry(
            id, s("t"), s("c"), runCatching { ContentCategory.valueOf(s("k")) }.getOrDefault(ContentCategory.ANIME), s("s"),
            l("ep").toInt(), l("pos"), l("dur"), l("at"), s("sk"),
        )
    }

    private fun toJson(e: WatchEntry) = buildJsonObject {
        put("id", e.animeId); put("t", e.title); put("c", e.cover); put("k", e.category.name); put("s", e.sourceId)
        put("ep", e.episode); put("pos", e.posMs); put("dur", e.durMs); put("at", e.at)
        if (e.sourceKey.isNotEmpty()) put("sk", e.sourceKey)
    }

    private fun save() {
        val root = buildJsonObject {
            put("e", buildJsonArray { entries.forEach { add(toJson(it)) } })
            put("w", buildJsonObject { watchedEps.forEach { (id, set) -> if (set.isNotEmpty()) put(id.toString(), buildJsonArray { set.sorted().forEach { add(JsonPrimitive(it)) } }) } })
        }
        Supa.prefs().edit().putString(key(), root.toString()).apply()
    }

    fun watched(animeId: Int, ep: Int): Boolean { ensure(); return watchedEps[animeId]?.contains(ep) == true }

    /**
     * Catat episode yang diputar (dipanggil pemutar saat episode mulai dan tiap beberapa detik). [durMs] 0 = panjang belum diketahui.
     * Anime ini naik ke paling atas Riwayat. 18+ dialihkan ke Riwayat 18+ lokal ([MatureLib]), tidak pernah masuk Riwayat utama.
     */
    fun record(a: Anime, episode: Int, posMs: Long = 0, durMs: Long = 0, finished: Boolean = false) {
        if (a.category == ContentCategory.MATURE) { MatureLib.open(a.id); return }
        ensure()
        if (episode <= 1 && entries.none { it.animeId == a.id }) FinishParty.begin(a.id)
        val e = WatchEntry(a.id, a.title, a.cover, a.category, a.sourceId, episode, posMs, durMs, System.currentTimeMillis(), a.sourceKey)
        entries = (listOf(e) + entries.filter { it.animeId != a.id }).take(MAX)
        val epsChanged = (finished || (durMs > 0 && posMs >= durMs * 0.9)) && watchedEps.getOrPut(a.id) { mutableSetOf() }.add(episode)
        save()
        WatchSync.touch(a.id, epsChanged)       // sinkron antar perangkat: dikumpulkan & dikirim tertunda (lihat WatchSync)
        if (finished) WatchSync.flushNow()
    }

    /** Hapus riwayat beberapa anime sekaligus (hapus satu = satu id). Tanda "sudah ditonton" episodenya ikut hilang. */
    fun remove(ids: Set<Int>) {
        ensure()
        entries = entries.filter { it.animeId !in ids }
        ids.forEach { watchedEps.remove(it) }
        save()
        WatchSync.deleted(ids)
    }

    fun clear() { remove(entries.map { it.animeId }.toSet()) }

    // ---------- sinkron antar perangkat (lihat WatchSync) ----------
    /** Salinan netral untuk sinkron; 18+ tidak pernah ikut. Dipanggil di thread utama. */
    fun syncRows(): List<SyncRow> {
        ensure()
        return entries.filter { it.category != ContentCategory.MATURE }.map {
            SyncRow(it.animeId, it.category.name, it.sourceId, it.sourceKey, it.title, it.cover, it.episode, it.posMs, it.durMs, it.at, watchedEps[it.animeId]?.toSet().orEmpty())
        }
    }

    /** Terapkan hasil gabungan dari server. Entri lokal yang lebih baru dari baris masuk dipertahankan (pemutar bisa mencatat di sela-selanya). Tidak memicu kirim ulang. */
    fun applySync(rows: List<SyncRow>, removed: Set<Int>) {
        ensure()
        val cur = entries.associateBy { it.animeId }.toMutableMap()
        removed.forEach { cur.remove(it); watchedEps.remove(it) }
        for (r in rows) {
            val cat = runCatching { ContentCategory.valueOf(r.category) }.getOrNull()?.takeIf { it != ContentCategory.MATURE } ?: continue
            val old = cur[r.animeId]
            if (old == null || r.at >= old.at) cur[r.animeId] = WatchEntry(r.animeId, r.title, r.cover, cat, r.sourceId, r.episode, r.posMs, r.durMs, r.at, r.sourceKey)
            if (r.eps.isNotEmpty()) watchedEps.getOrPut(r.animeId) { mutableSetOf() }.addAll(r.eps)
        }
        entries = cur.values.sortedByDescending { it.at }.take(MAX)
        save()
    }

    // ---------- backup / pulihkan ----------
    fun exportJson(): JsonObject { ensure(); return buildJsonObject {
        put("e", buildJsonArray { entries.forEach { add(toJson(it)) } })
        put("w", buildJsonObject { watchedEps.forEach { (id, set) -> if (set.isNotEmpty()) put(id.toString(), buildJsonArray { set.sorted().forEach { add(JsonPrimitive(it)) } }) } })
    } }

    /** Gabungkan riwayat dari cadangan (yang lebih baru menang per anime). Mengembalikan jumlah anime yang ditambah/diperbarui. */
    fun importJson(o: JsonObject): Int {
        ensure()
        val incoming = (o["e"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let(::entryOf) }
        val cur = entries.associateBy { it.animeId }.toMutableMap()
        var n = 0
        for (e in incoming) { val old = cur[e.animeId]; if (old == null || e.at > old.at) { cur[e.animeId] = e; n++ } }
        entries = cur.values.sortedByDescending { it.at }.take(MAX)
        (o["w"] as? JsonObject)?.forEach { (id, v) ->
            val i = id.toIntOrNull() ?: return@forEach
            watchedEps.getOrPut(i) { mutableSetOf() }.addAll((v as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.intOrNull })
        }
        save()
        WatchSync.touchMany(incoming.filter { it.category != ContentCategory.MATURE }.map { it.animeId })
        return n
    }
}
