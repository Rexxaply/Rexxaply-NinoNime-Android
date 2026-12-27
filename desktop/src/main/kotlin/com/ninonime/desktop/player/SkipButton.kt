package com.ninonime.desktop.player

import com.ninonime.app.data.AniSkipClient
import com.ninonime.app.data.Anime
import com.ninonime.app.data.SkipAction
import com.ninonime.app.data.SkipLabel
import com.ninonime.app.data.SkipPlan
import com.ninonime.app.data.SkipRules
import com.ninonime.app.data.SkipSegment
import com.ninonime.app.data.SkipState
import kotlinx.serialization.json.JsonElement

/** Tombol "Lewati Intro" dan "Lewati Ending" untuk satu episode; aturannya sama dengan HP. [known] = judulnya dikenal, bukan video titipan HP. */
internal class SkipButton(private val a: Anime, val episode: Int, private val noText: String, known: Boolean = true) {
    private val plan = if (known) SkipRules.plan(a.category, a.id) else SkipPlan.NONE
    private var state = SkipState(guess = plan != SkipPlan.NONE)
    val segments: List<SkipSegment> get() = state.segments
    private fun now() = System.nanoTime() / 1_000_000

    /**
     * Anime: dari AniSkip, dan yang tidak ada di sana dari bab bawaan videonya ([chapters]) yang bernama OP atau Ending. Donghua: langsung dari
     * babnya. Film & Drama: tidak mencari apa pun, babnya pun tidak dibaca. Dipanggil lagi saat server berganti; yang sudah diklik tetap diingat.
     */
    suspend fun load(durMs: Long, chapters: suspend () -> JsonElement?) {
        if (plan == SkipPlan.NONE) return
        state = state.loading(now())
        val sure = if (plan == SkipPlan.LOOKUP) AniSkipClient.load(a, episode, noText, durMs) else emptyList()
        state = state.loaded(if (sure.size == 2) sure else SkipRules.fill(sure, SkipRules.fromChapters(chapters(), durMs)))
    }

    /** Tombol di posisi ini; null = tidak ada. Yang cadangan disembunyikan bersama kontrolnya oleh `isyarat.lua`, yang tahu kapan kontrolnya tampil. */
    fun button(pos: Long, dur: Long, hasNext: Boolean): SkipLabel? = state.button(pos, dur, hasNext, now())
    /** Yang harus dikerjakan saat diklik; null = tombolnya sudah tidak tampil. */
    fun click(pos: Long, dur: Long, hasNext: Boolean): SkipAction? = state.click(pos, dur, hasNext, now())
}
