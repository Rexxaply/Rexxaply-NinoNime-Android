package com.ninonime.desktop.ui.player

import com.ninonime.app.data.Anime
import com.ninonime.desktop.player.Phase
import com.ninonime.desktop.player.ServerGroup
import com.ninonime.desktop.player.ServerQuality
import com.ninonime.desktop.ui.detail.EpisodeList

/** Semua yang tampil di halaman menonton. */
class PlayerView(
    val anime: Anime, val eps: EpisodeList, val thumbs: Map<Int, String>, val episode: Int, val phase: Phase,
    val servers: List<ServerGroup>, val server: ServerGroup?, val quality: ServerQuality?, val hidden: Int,
    /** Dibaca saat menggambar saja: berubah dua kali per detik, dan halamannya tidak perlu disusun ulang untuk itu. */
    val progress: () -> Float, val auto: Boolean, val next: Int?,
)

interface PlayerEvents {
    fun back()
    fun episode(n: Int)
    fun server(g: ServerGroup)
    fun quality(q: ServerQuality)
    fun auto(on: Boolean)
    fun retry()
    fun replay()
    /** Buka pilihan arsip Batch saat streaming gagal (hanya bila didukung). */
    fun downloadBatch() {}
}
