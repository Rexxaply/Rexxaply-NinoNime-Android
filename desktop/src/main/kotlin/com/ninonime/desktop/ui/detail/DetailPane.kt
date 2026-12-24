package com.ninonime.desktop.ui.detail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.layout.Metrics

/** Panel kanan halaman Info. Isinya memakai [m] milik panel, jadi jumlah kartunya mengikuti lebar panel. */
class DetailPane(val m: Metrics, private val start: Float, private val section: Float) {
    @Composable
    fun Room(content: @Composable () -> Unit) = CompositionLocalProvider(LocalMetrics provides m) { Box(Modifier.fillMaxWidth().padding(start = start.dp)) { content() } }

    /** Paket baris ke-[index] dari satu daftar kartu: didekatkan ke paket sebelumnya, supaya jaraknya sama dengan jarak antarbaris di dalamnya. */
    fun follow(index: Int): Modifier = if (index == 0) Modifier else Modifier.layout { x, c ->
        val up = (section - m.gap).coerceAtLeast(0f).dp.roundToPx(); val p = x.measure(c)
        layout(p.width, (p.height - up).coerceAtLeast(0)) { p.place(0, -up) }
    }

    companion object {
        /** Kolom info ditaruh di samping mulai selebar ini; di bawahnya pindah ke atas tab. */
        fun wide(m: Metrics) = m.content >= 860f
        fun side(m: Metrics) = (m.content * .2f).coerceIn(230f, 340f)
        fun of(m: Metrics): DetailPane = if (!wide(m)) DetailPane(m, 0f, m.section) else (m.pad + side(m)).let { DetailPane(Metrics.inside(m.content - it, m.height), it, m.section) }
    }
}
