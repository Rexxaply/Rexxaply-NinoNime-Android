package com.ninonime.desktop.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.ninonime.desktop.data.Title

private fun hsv(h: Float, s: Float, v: Float) = Color.hsv(h.mod(360f), s, v)

/**
 * Gambar mock dari [Title.hue]. Fase 1 belum memuat gambar jaringan: bila posterUrl/backdropUrl terisi nanti,
 * pemuat gambar cukup menimpa isi komponen ini (ukuran/clip diatur pemanggil).
 */
@Composable
fun PosterArt(t: Title, modifier: Modifier = Modifier, initialsSize: TextUnit = 40.sp) {
    Box(
        modifier.background(Brush.linearGradient(listOf(hsv(t.hue, 0.55f, 0.55f), hsv(t.hue + 40f, 0.65f, 0.22f)))),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            t.name.split(' ').take(2).joinToString("") { it.take(1) },
            color = Color.White.copy(alpha = 0.35f), fontSize = initialsSize, fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
fun BackdropArt(t: Title, modifier: Modifier = Modifier) {
    Box(
        modifier.background(Brush.linearGradient(listOf(hsv(t.hue, 0.5f, 0.42f), hsv(t.hue + 70f, 0.6f, 0.16f), hsv(t.hue + 20f, 0.4f, 0.30f)))),
    ) { Box(Modifier.fillMaxSize()) }
}
