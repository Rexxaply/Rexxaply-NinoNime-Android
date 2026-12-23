package com.ninonime.desktop.player

import com.ninonime.app.data.AniSkipClient
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.SkipRules
import com.ninonime.app.data.SkipTimes

/** Tombol "Lewati Intro" dan "Lewati Ending" untuk satu episode; aturannya sama dengan HP. */
internal class SkipButton(private val a: Anime, private val episode: Int) {
    var times: SkipTimes? = null
        private set
    private var loading = false
    private var used = false

    suspend fun load(durMs: Long) {
        if (a.category != ContentCategory.ANIME || a.id <= 0 || durMs <= 0) return
        loading = true
        try { times = AniSkipClient.fetch(a.id, episode, (durMs + 500) / 1000) } finally { loading = false }
    }

    private fun ending(pos: Long, dur: Long) = SkipRules.showEnding(times, pos) ?: (dur > 300_000 && pos >= dur - 100_000 && pos < dur - 1_500)

    /** Tulisan tombolnya; kosong = tidak tampil. Film tidak punya lagu pembuka. */
    fun label(pos: Long, dur: Long, single: Boolean): String = when {
        single -> ""
        SkipRules.showIntro(times, loading, used, pos, dur) -> "Lewati Intro"
        ending(pos, dur) -> "Lewati Ending"
        else -> ""
    }

    /** Tujuan lompatan; null = langsung ke episode berikutnya. */
    fun target(pos: Long, dur: Long, hasNext: Boolean): Long? {
        if (SkipRules.showIntro(times, loading, used, pos, dur)) {
            times?.op?.let { return if (dur > 0) minOf(it.endMs, dur) else it.endMs }
            used = true
            return pos + SkipRules.FALLBACK_JUMP_MS
        }
        times?.ed?.let { SkipRules.endingTarget(it, dur) }?.let { return it }
        return if (hasNext) null else (dur - 1_000).coerceAtLeast(0)
    }
}
