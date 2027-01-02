package com.ninonime.app.ui.cover

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimeExtras
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.RadioLogic
import com.ninonime.app.data.Supa
import com.ninonime.app.data.source.hdCoverUrl
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/**
 * Sampul tajam untuk tempat yang besar. Sampul dari sumber streaming sering hanya ±225 piksel lebarnya, jadi pecah di poster depan; penggantinya
 * sampul terbesar dari AniList, atau versi asli dari sumbernya bila AniList tidak punya. Gambarnya dimuat dulu sampai berhasil, baru dipakai, dan
 * alamatnya diingat di HP. Dicari hanya untuk judul yang sampulnya memang tampil besar ([want]), karena AniList membatasi permintaan.
 */
internal object SharpCovers {
    private const val KEY = "sampul_hd"
    private const val MAX = 500

    private var all by mutableStateOf(read())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val waiting = LinkedHashMap<Int, Anime>()
    private val tried = HashSet<Int>()
    private var job: Job? = null

    private fun fits(a: Anime) = a.category == ContentCategory.ANIME || a.category == ContentCategory.DONGHUA
    private fun read(): Map<Int, String> = runCatching {
        (Supa.json.parseToJsonElement(Supa.prefs().getString(KEY, null).orEmpty()) as JsonObject).entries.mapNotNull { (k, v) ->
            val u = (v as? JsonPrimitive)?.contentOrNull; val id = k.toIntOrNull(); if (id != null && u != null && u.startsWith("https://")) id to u else null
        }.toMap()
    }.getOrDefault(emptyMap())
    private fun keep(m: Map<Int, String>) {
        all = m
        Supa.prefs().edit().putString(KEY, buildJsonObject { m.forEach { (k, v) -> put("$k", v) } }.toString()).apply()
    }

    fun of(a: Anime): String? = if (fits(a)) all[a.id] else null

    /** Alamatnya ternyata tidak bisa dimuat: kembali ke sampul dari sumbernya. */
    fun failed(url: String) { if (all.containsValue(url)) keep(all.filterValues { it != url }) }

    fun want(ctx: Context, l: List<Anime>) {
        for (a in l) if (fits(a) && a.id !in all && a.id !in tried) waiting[a.id] = a
        if (waiting.isEmpty() || job?.isActive == true) return
        val app = ctx.applicationContext
        job = scope.launch {
            while (waiting.isNotEmpty()) {
                val a = waiting.values.first(); waiting.remove(a.id); tried += a.id
                val ani = try { AnimeExtras.matchOf(a)?.let { m -> RadioLogic.infos(AnimeExtras.ask(RadioLogic.INFO, buildJsonObject { put("ids", JsonArray(listOf(JsonPrimitive(m.anilistId)))) }))[m.anilistId]?.cover } }
                    catch (e: CancellationException) { throw e } catch (e: Exception) { null }
                for (u in listOfNotNull(ani?.ifEmpty { null }, hdCoverUrl(a.cover).takeIf { it != a.cover && it.startsWith("https://") })) {
                    if (app.imageLoader.execute(ImageRequest.Builder(app).data(u).build()) !is SuccessResult) continue
                    keep((all + (a.id to u)).entries.toList().takeLast(MAX).associate { it.toPair() }); break
                }
            }
        }
    }
}
