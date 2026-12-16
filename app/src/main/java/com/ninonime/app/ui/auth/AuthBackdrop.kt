package com.ninonime.app.ui.auth

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.HomeStore
import com.ninonime.app.ui.common.CoverImage
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Latar halaman masuk/daftar: kolase 3 kolom poster anime vertikal, dimiringkan (rotationZ -12°, skala 1,25) dan bergulir pelan tanpa henti
 * (kolom 1 & 3 ke atas, kolom 2 ke bawah), ditutup gradien gelap 75-85% supaya form tetap kontras.
 * Poster diambil dari Beranda yang sudah tersimpan atau katalog publik; gagal / belum ada → hanya latar gelap polos (tanpa galat).
 * Animasi mati bila pengaturan animasi sistem dimatikan.
 */
@Composable
fun AuthBackdrop(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    var covers by remember { mutableStateOf(HomeStore.hot?.map { it.cover }?.filter { it.isNotBlank() }.orEmpty().distinct()) }
    LaunchedEffect(Unit) {
        if (covers.size < 9) {
            val r = withTimeoutOrNull(8_000) { runCatching { com.ninonime.app.data.source.SourceRegistry.hot() }.getOrNull() }
            if (!r.isNullOrEmpty()) { if (HomeStore.hot == null) HomeStore.hot = r; covers = r.map { it.cover }.filter { it.isNotBlank() }.distinct() }
        }
    }
    val animate = remember { runCatching { android.provider.Settings.Global.getFloat(ctx.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f }.getOrDefault(true) }
    Box(modifier.fillMaxSize().clipToBounds()) {
        if (covers.size >= 6) {
            val pool = remember(covers) { generateSequence { covers }.flatten().take(18).toList() }     // minimal 6 poster per kolom
            // State dibaca hanya di lambda graphicsLayer: tiap frame hanya menggambar ulang, tidak menyusun ulang daftar poster
            val t: State<Float> = if (animate) {
                val inf = rememberInfiniteTransition(label = "mq")
                inf.animateFloat(0f, 1f, infiniteRepeatable(tween(90_000, easing = LinearEasing), RepeatMode.Restart), label = "t")
            } else remember { mutableStateOf(0f) }
            BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                // wadah lebih besar dari layar supaya sudut tetap tertutup setelah dimiringkan
                Row(
                    Modifier.requiredSize(maxWidth * 1.2f, maxHeight * 1.1f).graphicsLayer { rotationZ = -12f; scaleX = 1.25f; scaleY = 1.25f },
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    for (c in 0..2) PosterColumn(pool.filterIndexed { i, _ -> i % 3 == c }, up = c != 1, t = t, phase = c * .33f, Modifier.weight(1f))
                }
            }
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Nn.Bg.copy(alpha = .84f), Nn.Bg.copy(alpha = .76f), Nn.Bg.copy(alpha = .86f))),
            ),
        )
    }
}

@Composable
private fun PosterColumn(urls: List<String>, up: Boolean, t: State<Float>, phase: Float, modifier: Modifier) {
    var period by remember { mutableFloatStateOf(0f) }     // tinggi satu putaran daftar poster (px)
    Box(modifier.fillMaxHeight().clipToBounds()) {
        Column(
            Modifier.fillMaxWidth().wrapContentHeight(align = Alignment.Top, unbounded = true)
                .onSizeChanged { period = it.height / 2f }
                .padding(bottom = 10.dp)
                .graphicsLayer {
                    val p = (t.value + phase) % 1f
                    translationY = if (up) -p * period else -(1f - p) * period
                },
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            repeat(2) { urls.forEach { u -> CoverImage(u, "", Modifier.fillMaxWidth().aspectRatio(.68f).clip(RoundedCornerShape(14.dp))) } }
        }
    }
}

/** Pemisah "Atau masuk dengan". */
@Composable
fun OrDivider(text: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).height(1.dp).background(Nn.Line))
        Text(text, color = Nn.Mu, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp))
        Box(Modifier.weight(1f).height(1.dp).background(Nn.Line))
    }
}

/** Tombol pill putih penuh "Masuk dengan Google": logo 4 warna, teks gelap #1F1F1F, keadaan memuat. */
@Composable
fun GoogleButton(text: String, onClick: () -> Unit, busy: Boolean, enabled: Boolean = true, modifier: Modifier = Modifier) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val ink = Color(0xFF1F1F1F)
    Row(
        modifier.fillMaxWidth().height(52.dp)
            .graphicsLayer { val s = if (pressed) .97f else 1f; scaleX = s; scaleY = s; alpha = if (enabled) 1f else .6f }
            .clip(RoundedCornerShape(26.dp)).background(Color.White)
            .clickable(src, null, enabled = enabled && !busy, role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(20.dp), color = ink, strokeWidth = 2.dp) else GoogleLogo(Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(text, color = ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

/** Huruf "G" Google empat warna (digambar dengan busur; sudut 0° = jam 3, searah jarum jam). */
@Composable
fun GoogleLogo(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val s = size.minDimension
        val w = s * .2f
        val tl = Offset(w / 2, w / 2); val sz = Size(s - w, s - w)
        fun arc(c: Long, from: Float, sweep: Float) = drawArc(Color(c), from, sweep, false, tl, sz, style = Stroke(w))
        arc(0xFFEA4335, 215f, 105f)    // merah (atas)
        arc(0xFFFBBC05, 145f, 70f)     // kuning (kiri)
        arc(0xFF34A853, 40f, 105f)     // hijau (bawah)
        arc(0xFF4285F4, -2f, 42f)      // biru (kanan bawah)
        // palang biru di tengah
        drawRect(Color(0xFF4285F4), Offset(s / 2f, s / 2f - w / 2), Size(s / 2f - w / 2 + w * .1f, w))
    }
}
