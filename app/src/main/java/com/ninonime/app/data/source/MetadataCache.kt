package com.ninonime.app.data.source

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.Anime
import com.ninonime.app.data.Broadcast
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.MatureMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.File

/**
 * Cache metadata lengkap satu judul (genre, studio, sinopsis, tahun, dst.) supaya kartu daftar Beranda menampilkan
 * data lengkap tanpa memanggil halaman detail berulang kali.
 * - RAM selalu; salinan JSON di `cacheDir` untuk judul non-18+ (TTL 7 hari, maks 500 entri LRU).
 * - 18+/MATURE hanya di RAM (tidak pernah ditulis ke disk) dan dibersihkan saat sakelar 18+ dimatikan.
 * - [enrichInBackground] melengkapi banyak item sekaligus dengan paling banyak 2 permintaan berjalan.
 */
object MetadataCache {
    private const val MAX_ENTRIES = 500
    private const val TTL_MS = 7L * 24 * 60 * 60 * 1000
    private const val SAVE_DEBOUNCE_MS = 800L

    private class Entry(val at: Long, val anime: Anime)

    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private val lock = Any()
    private val entries = object : LinkedHashMap<Int, Entry>(64, 0.75f, true) {}
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var saveJob: Job? = null
    @Volatile private var dir: File? = null

    /** Dibaca UI untuk memicu komposisi ulang saat metadata baru masuk. */
    var version by mutableStateOf(0)
        private set

    fun init(ctx: Context) {
        if (dir != null) return
        dir = File(ctx.cacheDir, "metadata").apply { runCatching { mkdirs() } }
        scope.launch { loadFromDisk() }
    }

    private fun file(): File? = dir?.let { File(it, "anime.json") }

    private fun trim() {
        while (entries.size > MAX_ENTRIES) {
            val oldest = entries.keys.firstOrNull() ?: break
            entries.remove(oldest)
        }
    }

    /** Simpan metadata lengkap (dipanggil dari [SourceRegistry.info]). */
    fun put(a: Anime) {
        if (a.id == 0 || a.title.isBlank()) return
        synchronized(lock) {
            entries.remove(a.id)
            entries[a.id] = Entry(System.currentTimeMillis(), a)
            trim()
        }
        version++
        if (a.category != ContentCategory.MATURE) scheduleSave()
    }

    fun get(id: Int): Anime? {
        readVersion()
        val now = System.currentTimeMillis()
        return synchronized(lock) {
            val e = entries[id] ?: return@synchronized null
            if (now - e.at > TTL_MS) { entries.remove(id); null } else e.anime
        }
    }

    /** Terapkan metadata tersimpan ke item daftar (identitas & kunci dari item tetap dipakai). */
    fun hydrate(items: List<Anime>): List<Anime> {
        readVersion()
        if (items.isEmpty()) return items
        val now = System.currentTimeMillis()
        return synchronized(lock) {
            items.map { a ->
                val e = entries[a.id] ?: return@map a
                if (now - e.at > TTL_MS) { entries.remove(a.id); return@map a }
                merge(a, e.anime)
            }
        }
    }

    private fun readVersion(): Int = version

    private fun isFresh(id: Int): Boolean {
        val now = System.currentTimeMillis()
        return synchronized(lock) {
            val e = entries[id] ?: return@synchronized false
            if (now - e.at > TTL_MS) { entries.remove(id); false } else true
        }
    }

    /**
     * Lengkapi item daftar di latar belakang (maksimal 2 permintaan serentak). [onUpdated] dipanggil di utas utama
     * dengan hasil [hydrate] setelah semua item selesai (sebagian item gagal tetap dilewati).
     */
    fun enrichInBackground(items: List<Anime>, onUpdated: (List<Anime>) -> Unit = {}) {
        val matureAllowed = MatureMode.show
        val targets = items
            .filter { it.id != 0 && it.sourceId.isNotEmpty() && (it.category != ContentCategory.MATURE || matureAllowed) }
            .filter { !isFresh(it.id) }
            .distinctBy { it.id }
        if (targets.isEmpty()) return
        scope.launch {
            val gate = Semaphore(2)
            targets.map { a ->
                async {
                    gate.withPermit {
                        runCatching { SourceRegistry.info(a.id, a.category, a.sourceId, a.sourceKey) }
                            .onSuccess { put(it) }
                    }
                }
            }.awaitAll()
            withContext(Dispatchers.Main) { runCatching { onUpdated(hydrate(items)) } }
        }
    }

    /** Buang semua entri 18+ dari RAM (dipanggil saat sakelar 18+ dimatikan). */
    fun clearMature() {
        synchronized(lock) {
            entries.entries.removeAll { it.value.anime.category == ContentCategory.MATURE }
        }
        version++
    }

    // ---------------------------------------------------------------- persistensi

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = scope.launch { delay(SAVE_DEBOUNCE_MS); persist() }
    }

    private fun persist() {
        val f = file() ?: return
        val now = System.currentTimeMillis()
        val rows = synchronized(lock) {
            entries.values
                .filter { now - it.at <= TTL_MS && it.anime.category != ContentCategory.MATURE }
                .map { e -> buildJsonObject { put("at", e.at); put("a", encode(e.anime)) } }
        }
        val root = buildJsonObject {
            put("v", 1)
            put("items", buildJsonArray { rows.forEach { add(it) } })
        }
        runCatching {
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(root.toString())
            if (f.exists()) f.delete()
            tmp.renameTo(f)
        }
    }

    private fun loadFromDisk() {
        val f = file() ?: return
        if (!f.exists()) return
        val root = runCatching { json.parseToJsonElement(f.readText()) as? JsonObject }.getOrNull() ?: return
        val arr = root["items"] as? JsonArray ?: return
        val now = System.currentTimeMillis()
        synchronized(lock) {
            for (el in arr) {
                val row = el as? JsonObject ?: continue
                val at = (row["at"] as? JsonPrimitive)?.longOrNull ?: continue
                if (now - at > TTL_MS) continue
                val a = decode(row["a"] as? JsonObject ?: continue) ?: continue
                if (a.category == ContentCategory.MATURE) continue
                entries[a.id] = Entry(at, a)
            }
            trim()
        }
        version++
    }

    // ---------------------------------------------------------------- serialisasi manual

    private fun encode(a: Anime): JsonObject = buildJsonObject {
        put("id", a.id); put("title", a.title); put("alt", a.alt); put("cover", a.cover)
        put("score", a.score); put("eps", a.eps); put("status", a.status); put("airing", a.airing)
        put("type", a.type); put("year", a.year); put("season", a.season); put("members", a.members)
        put("rating", a.rating); put("duration", a.duration)
        put("studios", buildJsonArray { a.studios.forEach { add(JsonPrimitive(it)) } })
        put("genres", buildJsonArray { a.genres.forEach { add(JsonPrimitive(it)) } })
        put("synopsis", a.synopsis); put("trailer", a.trailer); put("from", a.from)
        put("category", a.category.name); put("sourceId", a.sourceId); put("sourceKey", a.sourceKey)
        if (a.backdrop.isNotEmpty()) put("backdrop", a.backdrop)
        a.bc?.let { b -> put("bc", buildJsonObject { put("day", b.day); put("time", b.time) }) }
    }

    private fun decode(o: JsonObject): Anime? {
        val id = o.int("id") ?: return null
        val title = o.str("title").ifBlank { return null }
        val cat = runCatching { ContentCategory.valueOf(o.str("category")) }.getOrDefault(ContentCategory.ANIME)
        val bc = (o["bc"] as? JsonObject)?.let { b ->
            val day = b.str("day")
            if (day.isEmpty()) null else Broadcast(day, b.str("time"))
        }
        return Anime(
            id = id, title = title, alt = o.str("alt"), cover = o.str("cover"),
            score = o.dbl("score"), eps = o.int("eps"), status = o.str("status"),
            airing = o.bool("airing"), type = o.str("type"), year = o.int("year"), season = o.str("season"),
            members = o.long("members") ?: 0L, rating = o.str("rating"), duration = o.str("duration"),
            studios = o.strList("studios"), genres = o.strList("genres"), synopsis = o.str("synopsis"),
            bc = bc, trailer = o.str("trailer"), from = o.str("from"),
            category = cat, sourceId = o.str("sourceId"), sourceKey = o.str("sourceKey"), backdrop = o.str("backdrop"),
        )
    }

    private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
    private fun JsonObject.int(k: String) = (this[k] as? JsonPrimitive)?.intOrNull
    private fun JsonObject.long(k: String) = (this[k] as? JsonPrimitive)?.longOrNull
    private fun JsonObject.dbl(k: String) = (this[k] as? JsonPrimitive)?.doubleOrNull
    private fun JsonObject.bool(k: String) = (this[k] as? JsonPrimitive)?.booleanOrNull ?: false
    private fun JsonObject.strList(k: String): List<String> =
        (this[k] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.takeIf { s -> s.isNotBlank() } }

    /** Gabungkan metadata lengkap tanpa mengubah identitas/sumber/bc item daftar. */
    private fun merge(list: Anime, full: Anime): Anime = list.copy(
        alt = list.alt.ifEmpty { full.alt },
        cover = list.cover.ifEmpty { full.cover },
        backdrop = list.backdrop.ifEmpty { full.backdrop },
        score = list.score ?: full.score,
        eps = list.eps ?: full.eps,
        status = full.status.ifEmpty { list.status },
        airing = if (full.status.contains("finished", true)) false else full.airing || list.airing,
        type = full.type.ifEmpty { list.type },
        year = full.year ?: list.year,
        season = full.season.ifEmpty { list.season },
        members = if (full.members > 0) full.members else list.members,
        rating = full.rating.ifEmpty { list.rating },
        duration = full.duration.ifEmpty { list.duration },
        studios = if (full.studios.isNotEmpty()) full.studios else list.studios,
        genres = if (full.genres.isNotEmpty()) full.genres else list.genres,
        synopsis = full.synopsis.ifEmpty { list.synopsis },
        from = full.from.ifEmpty { list.from },
    )
}
