package com.ninonime.desktop.player

import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimeCache
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.cast.CastFound
import com.ninonime.app.data.cast.CastWatch
import com.ninonime.app.data.source.VideoStream
import com.ninonime.app.data.source.VideoSubtitle
import com.ninonime.app.data.withStoredSource
import com.ninonime.desktop.link.LinkEpisodes
import com.ninonime.desktop.link.LinkPayload
import com.ninonime.desktop.platform.WindowControl
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/** Video kiriman HP yang hanya dikenal lewat alamatnya: episodenya dicari HP, jadi tidak masuk riwayat dan tidak punya panel di sini. */
class Guest(val payload: LinkPayload) { var episodes: LinkEpisodes? = null; var ask = 0 }

/** Menerjemahkan antara perintah HP (pc/PROTOKOL.md) dan [Player]. Murni pemetaan; keadaannya tetap di [Player]. */
internal object PlayerRemote {
    fun stream(p: LinkPayload): VideoStream? = p.url.takeIf { it.isNotEmpty() }?.let { u ->
        VideoStream(p.watch?.server?.ifBlank { null } ?: "Dari HP", p.watch?.quality.orEmpty(), u, headers = p.headers, isHls = p.hls, subtitles = p.subs.map { VideoSubtitle(it.label, it.url, it.lang, it.pick) })
    }

    fun anime(w: CastWatch): Anime {
        val cat = ContentCategory.entries.firstOrNull { it.name == w.category && it != ContentCategory.MATURE } ?: ContentCategory.ANIME
        return withStoredSource(AnimeCache.get(w.animeId), Anime(id = w.animeId, title = w.title, cover = w.cover, category = cat, sourceId = w.sourceId, sourceKey = w.sourceKey))
    }

    fun watch(a: Anime, episode: Int, total: Int, g: ServerGroup?, q: ServerQuality?): CastWatch? =
        CastWatch(a.id, a.title, a.cover, a.category.name, a.sourceId, a.sourceKey, episode, total, g?.name.orEmpty(), q?.label.orEmpty()).takeIf { a.id != 0 && episode > 0 && a.category != ContentCategory.MATURE }

    /** "playing", "paused", … seperti yang dimengerti HP. [next] = episode berikutnya segera dimulai sendiri, jadi belum dianggap selesai. */
    fun state(p: Phase, paused: Boolean, buffering: Boolean, next: Boolean) = when (p) {
        Phase.Idle -> "idle"
        is Phase.Preparing -> "loading"
        Phase.Playing -> if (paused) "paused" else if (buffering) "buffering" else "playing"
        Phase.Finished -> if (next) "loading" else "ended"
        is Phase.Failed -> "error"
    }

    /** Trek dari properti "track-list" mpv. */
    fun JsonObjectBuilder.putTracks(list: JsonElement?, subsShown: Boolean) {
        val l = (list as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        fun JsonObject.t(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull
        fun of(kind: String, word: String) = JsonArray(l.filter { it.t("type") == kind }.mapIndexed { i, t ->
            val on = (t["selected"] as? JsonPrimitive)?.booleanOrNull == true && (kind != "sub" || subsShown)
            buildJsonObject { put("id", (t["id"] as? JsonPrimitive)?.longOrNull ?: 0); put("label", CastFound.cleanName(t.t("title") ?: t.t("lang")?.uppercase() ?: "$word ${i + 1}")); put("selected", on) }
        })
        put("subs", of("sub", "Subtitle")); put("audios", of("audio", "Audio"))
    }

    /** Jendela dimunculkan untuk video kiriman, kecuali tontonannya memang sedang melayang. */
    fun reveal(full: Boolean, floating: Boolean) { if (!floating) { WindowControl.show(); if (full) WindowControl.full = true } }
}
