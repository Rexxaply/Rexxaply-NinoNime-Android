package com.ninonime.desktop.ui.common

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.desktop.layout.Fit
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.layout.RowPages
import com.ninonime.desktop.theme.Nn

/** Judul seksi dengan isi di sisi kanannya (tombol geser, tautan). */
@Composable
fun SectionHead(title: String, end: @Composable () -> Unit = {}) = Row(
    Modifier.fillMaxWidth().heightIn(min = 44.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
) {
    Text(title, fontSize = LocalMetrics.current.h2.sp, fontWeight = FontWeight.Bold)
    end()
}

/**
 * Baris kartu yang digeser per halaman. Isinya selalu bilangan bulat kartu ([fit]), jadi tidak ada sampul yang terbelah di tepi.
 * Kartu di luar halaman (kecuali tetangganya) tidak dibuat, supaya daftar panjang tetap ringan.
 */
@Composable
fun <T> PagedRow(title: String, items: List<T>, fit: Fit, id: (T) -> Any, modifier: Modifier = Modifier, card: @Composable (T, Int) -> Unit) {
    val m = LocalMetrics.current
    var page by rememberSaveable(title) { mutableIntStateOf(0) }
    val pages = RowPages(items.size, fit.count, page)
    val shift by animateFloatAsState(-pages.first * (fit.width + m.gap), tween(550, easing = CubicBezierEasing(.32f, .72f, 0f, 1f)))
    Column(modifier.fillMaxWidth().padding(horizontal = m.pad.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHead(title) {
            if (pages.last > 0) Row {
                IconBtn("back", "Geser $title ke kiri", enabled = pages.page > 0) { page = pages.page - 1 }
                IconBtn("chev", "Geser $title ke kanan", enabled = pages.page < pages.last) { page = pages.page + 1 }
            }
        }
        // dipotong hanya ke samping; bayangan kartu yang disorot tetap utuh ke atas dan ke bawah
        val edge = 8.dp
        Box(Modifier.fillMaxWidth().drawWithContent { clipRect(-edge.toPx(), -60f, size.width + edge.toPx(), size.height + 60f) { this@drawWithContent.drawContent() } }) {
            Row(
                Modifier.wrapContentWidth(Alignment.Start, unbounded = true).graphicsLayer { translationX = shift.dp.toPx() },
                horizontalArrangement = Arrangement.spacedBy(m.gap.dp),
            ) {
                items.forEachIndexed { i, it ->
                    key(id(it)) { Box(Modifier.width(fit.width.dp)) { if (i in pages.first - fit.count until pages.first + 2 * fit.count) card(it, i) } }
                }
            }
        }
    }
}
