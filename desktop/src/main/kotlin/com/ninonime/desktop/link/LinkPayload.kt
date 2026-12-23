package com.ninonime.desktop.link

import com.ninonime.app.data.cast.CastFound
import com.ninonime.app.data.cast.CastWatch
import com.ninonime.desktop.player.mpv.webUrl
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

class LinkSub(val url: String, val label: String, val lang: String, val pick: Boolean)

/** Perintah putar dari HP. [url] kosong = HP tidak punya alamat yang bisa dikirim; aplikasi ini mencari servernya sendiri lewat [watch]. */
class LinkPayload(
    val title: String, val url: String, val headers: Map<String, String>, val startMs: Long, val speed: Float, val subs: List<LinkSub>, val subOff: Boolean, val hls: Boolean, val watch: CastWatch?,
) {
    companion object {
        private val NAME = Regex("[A-Za-z0-9!#$%&'*+.^_`|~-]{1,100}")

        /** Datang dari jaringan: yang bentuknya tidak dikenal ditolak dengan alasannya. */
        fun parse(o: JsonObject): LinkPayload {
            fun s(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
            require((o["v"] as? JsonPrimitive)?.longOrNull == 1L) { "versi payload tidak didukung" }
            val watch = CastWatch.parse(o["watch"] as? JsonObject)
            val url = s("url")
            require(url.isEmpty() && watch != null || webUrl(url)) { "alamat video harus http atau https" }
            val raw = (o["headers"] as? JsonObject).orEmpty(); val subs = (o["subtitles"] as? JsonArray).orEmpty()
            require(raw.size <= 40 && subs.size <= 60) { "payload terlalu besar" }
            val headers = raw.mapValues { (k, v) ->
                val t = (v as? JsonPrimitive)?.contentOrNull.orEmpty()
                require(NAME.matches(k) && t.length <= 8_192 && t.none { it < ' ' && it != '\t' || it == '\u007f' }) { "header tidak sah" }
                t
            }
            return LinkPayload(
                CastFound.cleanName(s("title")), url, headers, ((o["start_ms"] as? JsonPrimitive)?.longOrNull ?: 0).coerceAtLeast(0),
                ((o["speed"] as? JsonPrimitive)?.doubleOrNull ?: 1.0).toFloat().takeIf { it in .25f..4f } ?: 1f,
                subs.mapNotNull { e ->
                    val x = e as? JsonObject ?: return@mapNotNull null
                    fun t(k: String) = (x[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
                    if (!webUrl(t("url"))) null else LinkSub(t("url"), CastFound.cleanName(t("label")), t("lang").take(16), (x["default"] as? JsonPrimitive)?.booleanOrNull == true)
                },
                (o["sub_off"] as? JsonPrimitive)?.booleanOrNull == true, (o["hls"] as? JsonPrimitive)?.booleanOrNull == true, watch,
            )
        }
    }
}

/** Episode yang bisa dipilih untuk video kiriman yang hanya dikenal HP ("ask" di status mengembalikan [code]-nya). */
class LinkEpisode(val code: Int, val label: String, val season: Int, val no: Int)
class LinkEpisodes(val castId: Long, val now: Int, val items: List<LinkEpisode>) {
    companion object {
        fun parse(o: JsonObject): LinkEpisodes {
            fun JsonObject.n(k: String) = (this[k] as? JsonPrimitive)?.longOrNull ?: 0L
            val l = (o["items"] as? JsonArray).orEmpty()
            require(l.size <= 3_000) { "daftar episode terlalu panjang" }
            return LinkEpisodes(o.n("cast_id"), o.n("now").toInt(), l.mapNotNull { e ->
                (e as? JsonObject)?.let { LinkEpisode(it.n("code").toInt(), (it["label"] as? JsonPrimitive)?.contentOrNull.orEmpty().filter { c -> c >= ' ' }.take(20), it.n("season").toInt(), it.n("no").toInt()) }?.takeIf { it.code > 0 }
            })
        }
    }
}
