package com.ninonime.desktop.ui.detail

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.lazy.LazyListState

/**
 * Satu-satunya penggulir halaman Info: roda tetikus di mana pun menggerakkan halaman ([list]) dan kolom info di sampingnya ([info]).
 *
 * Kolom info menempel di atas begitu kepala halaman lewat. Sejak itu ia ikut bergulir sampai ujungnya terlihat, dan sebaliknya saat kembali
 * ke atas. Sisa guliran yang tidak terpakai yang satu diteruskan ke yang lain, jadi tidak ada yang mentok selagi masih ada isinya.
 *
 * Daftar dan kolomnya sendiri tidak boleh punya penggulir roda: dua penggulir untuk satu daftar saling membatalkan, dan yang kalah tidak
 * pernah merespons lagi.
 */
internal class PageScroll(private val list: LazyListState, private val info: ScrollState?) : ScrollableState by ScrollableState({ d -> move(list, info, d) }) {
    override val canScrollForward: Boolean get() = list.canScrollForward || info?.canScrollForward == true
    override val canScrollBackward: Boolean get() = list.canScrollBackward || info?.canScrollBackward == true
}

private fun move(list: LazyListState, info: ScrollState?, d: Float): Float {
    if (info == null) return list.dispatchRawDelta(d)
    val stuck = list.firstVisibleItemIndex > 0
    return if (d > 0) {
        val a = list.dispatchRawDelta(d); val b = info.dispatchRawDelta(if (stuck) d else d - a)
        if (stuck) maxOf(a, b) else a + b
    } else {
        val b = info.dispatchRawDelta(d); val a = list.dispatchRawDelta(if (stuck) d else d - b)
        if (stuck) minOf(a, b) else a + b
    }
}
