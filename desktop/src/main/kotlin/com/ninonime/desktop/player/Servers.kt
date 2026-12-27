package com.ninonime.desktop.player

import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.source.SourceHttp
import com.ninonime.app.data.source.VideoStream
import com.ninonime.app.data.source.drama.StreamSessions
import com.ninonime.app.ui.player.ServerPolicy
import com.ninonime.app.ui.player.SubOpt
import com.ninonime.app.ui.player.SubtitleLogic
import com.ninonime.app.ui.player.serverOrder
import com.ninonime.app.ui.player.spareWebServers
import com.ninonime.app.ui.player.startServer
import com.ninonime.desktop.player.mpv.Media
import com.ninonime.desktop.player.mpv.MediaSub
import com.ninonime.desktop.player.mpv.localPath
import com.ninonime.desktop.player.mpv.webUrl

/** Memilih server dan menyiapkan videonya; urutan utamanya sama dengan HP. */
internal object Servers {
    /** Halaman WEB dan alamat bertoken hanya bisa diputar di HP; berkas unduhan lokal boleh. */
    fun playable(s: VideoStream) = !s.isEmbed && (webUrl(s.url) || localPath(s.url)) && !StreamSessions.has(s.url)

    /** Server awal dari [list] yang sudah disaring [playable]. */
    fun first(list: List<VideoStream>, a: Anime, pref: String?): Int = startServer(list.map { it.serverName }, list.map { it.isEmbed }, a.category, pref, ServerPolicy.rules(a.category, a.genres)).coerceIn(0, maxOf(0, list.lastIndex))

    /** Urutan tampil dan urutan cadangan: Drama & Film menurut DramaPriority, kategori lain seperti yang dikirim sumbernya. */
    fun order(list: List<VideoStream>, c: ContentCategory?): List<Int> = serverOrder(list.indices.toList(), list.map { it.serverName }, list.map { it.isEmbed }, c)

    /** Jumlah server di [all] yang hanya bisa diputar di HP. Server web cadangan tidak dihitung selama ada server langsung, sama seperti di HP. */
    fun hidden(all: List<VideoStream>, c: ContentCategory?): Int {
        val spare = spareWebServers(all.map { it.serverName }, all.map { it.isEmbed }, c, emptySet())
        return all.indices.count { it !in spare && !playable(all[it]) }
    }

    /** Server berikutnya yang belum pernah dicoba; null = habis. */
    fun next(count: Int, current: Int, tried: Set<Int>): Int? = (1..count).map { (current + it).mod(count) }.firstOrNull { it !in tried }

    /** Server berikutnya saat gagal. Drama & Film selalu kembali ke yang paling diutamakan, sebab server susulan ditambahkan di ujung daftar. */
    fun next(list: List<VideoStream>, current: Int, tried: Set<Int>, c: ContentCategory?): Int? =
        if (c == ContentCategory.DRAMA) order(list, c).firstOrNull { it !in tried } else next(list.size, current, tried)

    /** Resolusi awal: yang alamatnya sama dengan bawaan servernya, selain itu yang tertinggi. -1 = servernya tidak punya pilihan resolusi. */
    fun firstVariant(s: VideoStream) = if (s.variants.isEmpty()) -1 else s.variants.indexOfFirst { it.url == s.url }.coerceAtLeast(0)

    fun media(s: VideoStream, variant: Int, title: String, startMs: Long): Media {
        val v = s.variants.getOrNull(variant)
        val url = v?.url ?: s.url
        val raw = v?.headers?.ifEmpty { null } ?: s.headers
        val headers = if (localPath(url)) emptyMap() else if (raw.keys.any { it.equals("User-Agent", true) }) raw else raw + ("User-Agent" to SourceHttp.UA)
        val pick = SubtitleLogic.pickDefault(s.subtitles.mapIndexed { i, t -> SubOpt(t.label, 0, i, t.language) })
        return Media(
            url, headers, title, v?.isHls ?: s.isHls, s.subtitles.mapIndexed { i, t -> MediaSub(t.url, t.label, t.language, i == pick) }, startMs,
        )
    }
}
