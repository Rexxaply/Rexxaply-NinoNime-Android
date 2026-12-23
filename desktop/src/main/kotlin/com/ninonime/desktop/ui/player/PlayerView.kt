package com.ninonime.desktop.ui.player

import com.ninonime.app.data.Anime
import com.ninonime.app.data.source.VideoStream
import com.ninonime.desktop.player.Phase
import com.ninonime.desktop.ui.detail.EpisodeList

/** Semua yang tampil di halaman menonton. */
class PlayerView(
    val anime: Anime, val eps: EpisodeList, val thumbs: Map<Int, String>, val episode: Int, val phase: Phase,
    val streams: List<VideoStream>, val hidden: Int, val server: Int, val variant: Int, val failed: Set<Int>,
    val progress: Float, val auto: Boolean, val next: Int?,
)

interface PlayerEvents {
    fun back()
    fun episode(n: Int)
    fun server(i: Int)
    fun variant(i: Int)
    fun auto(on: Boolean)
    fun retry()
    fun replay()
}
