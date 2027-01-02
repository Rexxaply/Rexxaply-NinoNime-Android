package com.ninonime.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.source.SourceHttp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Isi Radio anime, dipakai HP dan PC; pemutarnya milik masing-masing. Lagunya versi TV (±1:30) dari AnimeThemes, diputar langsung dari sana.
 * Sampul dan penanda dewasa dari AniList. Tidak lewat Supabase.
 */
object Radio {
    private const val URL = "https://graphql.animethemes.moe/"
    private const val LIKE_KEY = "radio_suka"
    private const val MAX_LIKES = 300

    /** Lagu yang disukai, terbaru di depan. Disimpan di perangkat ini saja. */
    var likes by mutableStateOf<List<RadioSong>>(emptyList()); private set
    private var loaded = false
    fun ensure() { if (loaded) return; loaded = true; likes = RadioLogic.load(runCatching { Supa.json.parseToJsonElement(Supa.prefs().getString(LIKE_KEY, null).orEmpty()) }.getOrNull()) }
    fun liked(s: RadioSong) = likes.any { it.id == s.id }
    fun toggleLike(s: RadioSong) {
        ensure()
        likes = if (liked(s)) likes.filter { it.id != s.id } else (listOf(s) + likes).take(MAX_LIKES)
        Supa.prefs().edit().putString(LIKE_KEY, RadioLogic.save(likes)).apply()
    }

    /** Anime dan donghua yang pernah ditonton atau difavoritkan; bahan stasiun "Untukmu". */
    fun mine(): List<Anime> {
        WatchHistory.ensure()
        val ok = setOf(ContentCategory.ANIME, ContentCategory.DONGHUA)
        return (WatchHistory.entries.filter { it.category in ok }.map { it.anime } +
            Library.items.orEmpty().filter { it.category in ok }.map { Anime(id = it.id, title = it.title, cover = it.cover, category = it.category, sourceId = it.sourceId, sourceKey = it.sourceKey) }).distinctBy { it.id }
    }

    /** Stasiun yang bisa dipilih sekarang: "Untukmu" butuh riwayat, "Disukai" butuh lagu. */
    fun stations(hasMine: Boolean): List<RadioStation> = RadioStation.entries.filter { it != RadioStation.MINE || hasMine }.filter { it != RadioStation.LIKED || likes.isNotEmpty() }

    /** Lagu berikutnya untuk [s]; kosong = tidak ada. Gangguan dilempar sebagai [ApiError]. */
    suspend fun more(s: RadioStation, played: Set<Int>): List<RadioSong> = when (s) {
        RadioStation.LIKED -> { ensure(); likes.shuffled() }
        RadioStation.MINE -> forMe(played).ifEmpty { shuffle(RadioStation.MIX, played) }
        else -> shuffle(s, played)
    }

    private suspend fun ask(query: String, vars: JsonObject): JsonObject = try {
        Supa.json.parseToJsonElement(SourceHttp.postJson(URL, buildJsonObject { put("query", query); put("variables", vars) }.toString())) as? JsonObject
    } catch (e: CancellationException) { throw e } catch (e: Exception) { null } ?: throw ApiError("Lagunya belum bisa dimuat. Cek internetmu, lalu coba lagi.")

    private suspend fun shuffle(s: RadioStation, played: Set<Int>): List<RadioSong> {
        val l = RadioLogic.shuffled(ask(RadioLogic.SHUFFLE, buildJsonObject { put("n", 40); put("i", RadioLogic.input(s)) })) ?: throw broken()
        return RadioLogic.choose(RadioLogic.known(l, infos(l)), played)
    }

    private fun broken() = ApiError("Layanan lagunya sedang bermasalah. Coba lagi nanti.")

    private suspend fun infos(l: List<RadioSong>): Map<Int, RadioInfo>? {
        val ids = l.map { it.ani }.filter { it > 0 }.distinct().take(50)
        if (ids.isEmpty()) return null
        return try {
            withTimeoutOrNull(7_000) { RadioLogic.infos(AnimeExtras.ask(RadioLogic.INFO, buildJsonObject { put("ids", JsonArray(ids.map { JsonPrimitive(it) })) })) }?.ifEmpty { null }
        } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
    }

    /** Lagu dari anime pilihan acak di riwayat dan favorit. Nomor AniList-nya disimpan di HP, jadi makin sering dipakai makin cepat. */
    private suspend fun forMe(played: Set<Int>): List<RadioSong> {
        val ids = LinkedHashSet<Int>()
        withTimeoutOrNull(9_000) {
            for (a in mine().shuffled().take(10)) {
                val m = try { AnimeExtras.matchOf(a) } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
                if (m != null) ids += m.anilistId
                if (ids.size >= 7) break
            }
        }
        if (ids.isEmpty()) return emptyList()
        val l = RadioLogic.ofAnime(ask(RadioLogic.OF_ANIME, buildJsonObject { put("id", JsonArray(ids.map { JsonPrimitive(it) })) })) ?: throw broken()
        return RadioLogic.mixMine(RadioLogic.known(l, infos(l)), played)
    }
}
