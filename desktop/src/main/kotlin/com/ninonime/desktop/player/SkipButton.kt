package com.ninonime.desktop.player

import com.ninonime.app.data.AniSkipClient
import com.ninonime.app.data.Anime
import com.ninonime.app.data.SkipRules
import com.ninonime.app.data.SkipSegment
import com.ninonime.app.data.SkipState
import kotlinx.serialization.json.JsonElement

/** Tombol "Lewati Intro" dan "Lewati Ending" untuk satu episode; aturannya sama dengan HP. */
internal class SkipButton(private val a: Anime, private val episode: Int, private val noText: String) {
    private var state = SkipState()
    val segments: List<SkipSegment> get() = state.segments
    private fun now() = System.nanoTime() / 1_000_000

    /** Dari AniSkip; bila kosong, dari bab bawaan videonya ([chapters]) kalau ada yang bernama OP atau Ending. */
    suspend fun load(durMs: Long, chapters: suspend () -> JsonElement?) {
        state = SkipState(AniSkipClient.load(a, episode, noText, durMs).ifEmpty { SkipRules.fromChapters(chapters(), durMs) })
    }

    /** Tulisan tombolnya; kosong = tidak tampil. */
    fun label(pos: Long): String = state.label(pos, now())
    /** Tujuan lompatannya; null = posisinya sudah di luar bagian itu. */
    fun target(pos: Long): Long? = state.skip(pos, now())
}
