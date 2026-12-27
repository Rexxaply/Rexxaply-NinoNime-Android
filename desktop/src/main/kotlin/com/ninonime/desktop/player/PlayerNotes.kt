package com.ninonime.desktop.player

import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.EpCode
import com.ninonime.app.data.SkipLabel
import com.ninonime.app.data.SkipSegment
import com.ninonime.app.data.SkipType
import com.ninonime.app.ui.player.SubStyle
import com.ninonime.desktop.link.LinkEpisodes
import com.ninonime.desktop.ui.detail.EpisodeList

/** Titipan untuk tampilan di dalam video (`user-data/ninonime`), dalam bentuk yang dibaca `resources/mpv/pemutar/keadaan.lua`. */
internal object PlayerNotes {
    /** Gaya subtitle pilihan pengguna dalam properti mpv. Gaya bawaan berkasnya baru diabaikan bila warna atau latarnya dipilih. */
    fun subtitles(s: SubStyle): Map<String, Any> = mapOf(
        "sub-scale" to (s.scale / SubStyle().scale).toDouble(), "sub-color" to "#%08X".format(s.textArgb), "sub-back-color" to "#%08X".format(s.backgroundArgb),
        "sub-border-style" to if (s.background == 0) "outline-and-shadow" else "background-box", "sub-ass-override" to if (s.overridesEmbedded) "force" else "scale",
        "user-data/ninonime/subpos" to 100 - Math.round((s.bottomFraction - SubStyle().bottomFraction) * 100),
    )

    fun episodes(a: Anime, l: EpisodeList, now: Int): Map<String, Any> = mapOf("now" to now, "items" to if (l.single) emptyList() else l.all.takeLast(3_000).map { c ->
        buildMap<String, Any> { put("code", c); put("label", l.short(c)); if (a.category == ContentCategory.DRAMA && EpCode.season(c) > 0) { put("season", EpCode.season(c)); put("no", EpCode.no(c)) } }
    })

    fun episodes(l: LinkEpisodes): Map<String, Any> = mapOf("now" to l.now, "items" to l.items.map { e -> buildMap<String, Any> { put("code", e.code); put("label", e.label); if (e.season > 0) { put("season", e.season); put("no", e.no) } } })

    /** Nomornya mulai dari 1, mengikuti Lua. */
    fun servers(groups: List<ServerGroup>, now: ServerGroup?): Map<String, Any> =
        mapOf("now" to groups.indexOf(now) + 1, "items" to groups.map { mapOf("label" to it.name, "note" to if (it.failed) "gagal" else it.summary) })

    fun qualities(g: ServerGroup?, now: ServerQuality?): Map<String, Any> {
        val l = g?.qualities.orEmpty().filter { it.label.isNotEmpty() }
        return mapOf("now" to l.indexOf(now) + 1, "items" to l.map { mapOf("label" to it.label) })
    }

    fun source(g: ServerGroup?, q: ServerQuality?) = listOfNotNull(g?.name, q?.label?.takeIf { it.isNotEmpty() }).joinToString(", ")

    /** Tombol lewati; "ikut" = hanya tampil bersama kontrolnya (tombol cadangan). */
    fun skip(b: SkipLabel?): Map<String, Any> = mapOf("label" to b?.text.orEmpty(), "ikut" to (b?.withControls == true))

    /** Lagu pembuka dan penutup di garis waktu, dalam detik. */
    fun chapters(l: List<SkipSegment>): List<Map<String, Any>> =
        l.map { mapOf("from" to it.startMs / 1000.0, "to" to it.endMs / 1000.0, "label" to if (it.type == SkipType.INTRO) "Lagu pembuka" else "Lagu penutup") }

    /** Keterangan di jendela melayang selama belum ada gambar. */
    fun waiting(title: String, p: Phase): Map<String, Any> = mapOf("title" to title, "busy" to (p is Phase.Preparing), "note" to when (p) {
        is Phase.Preparing -> p.note
        is Phase.Failed -> p.why
        Phase.Finished -> "Episode ini sudah selesai."
        else -> ""
    })
}
