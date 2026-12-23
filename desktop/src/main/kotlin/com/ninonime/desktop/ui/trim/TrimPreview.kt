package com.ninonime.desktop.ui.trim

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.BannerInfo
import com.ninonime.app.data.BannerRules
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.IconBtn
import java.awt.Cursor

/** Letak video dan kotak potongannya di dalam pratinjau seukuran [w]×[h] piksel. */
private class Place(v: BannerInfo, w: Float, h: Float) {
    private val k = minOf(w / v.w, h / v.h)
    val video = Size(v.w * k, v.h * k)
    val left = (w - video.width) / 2; val top = (h - video.height) / 2
    val box = minOf(video.width, video.height * BannerRules.ASPECT).let { Size(it, it / BannerRules.ASPECT) }
    val slackX = video.width - box.width; val slackY = video.height - box.height
}

/** Pratinjau yang terus berulang. Kotak emas bisa diseret; di luar kotak digelapkan karena tidak ikut disimpan. */
@Composable
internal fun TrimPreview(t: Trim, now: ImageBitmap?, at: Float, paused: Boolean, work: Float?, onPause: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.aspectRatio(BannerRules.ASPECT).clip(RoundedCornerShape(18.dp)).background(Color.Black)) {
        now?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
        Canvas(Modifier.fillMaxSize().pointerHoverIcon(PointerIcon(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR))).pointerInput(t, work == null) {
            if (work == null) detectDragGestures { c, d ->
                c.consume(); val p = Place(t.video.info, size.width.toFloat(), size.height.toFloat())
                t.pan(if (p.slackX > 1f) d.x / p.slackX else 0f, if (p.slackY > 1f) d.y / p.slackY else 0f)
            }
        }) {
            val p = Place(t.video.info, size.width, size.height)
            val x = p.left + p.slackX * t.panX; val y = p.top + p.slackY * t.panY; val b = p.box; val shade = Color(0xB3000000)
            drawRect(shade, Offset.Zero, Size(size.width, y)); drawRect(shade, Offset(0f, y + b.height), Size(size.width, size.height - y - b.height))
            drawRect(shade, Offset(0f, y), Size(x, b.height)); drawRect(shade, Offset(x + b.width, y), Size(size.width - x - b.width, b.height))
            drawRect(Nn.Gold, Offset(x, y), b, style = Stroke(2.dp.toPx()))
            val phone = minOf(b.width, b.height * PHONE).let { Size(it, it / PHONE) }
            drawRect(Color.White.copy(alpha = .85f), Offset(x + (b.width - phone.width) / 2, y + (b.height - phone.height) / 2), phone, style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))))
        }
        val pill = Modifier.background(Color(0xB3000000), RoundedCornerShape(50))
        Text("${clock(at)} / ${clock(t.length)}", Modifier.align(Alignment.BottomStart).padding(12.dp).then(pill).padding(horizontal = 12.dp, vertical = 6.dp), Color.White, 13.sp, fontWeight = FontWeight.Bold)
        if (work == null) IconBtn(if (paused) "play" else "pause", if (paused) "Putar" else "Jeda", Modifier.align(Alignment.BottomEnd).padding(9.dp).then(pill), Color.White, onClick = onPause)
        else Box(Modifier.fillMaxSize().background(Color(0xB3000000)), Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator({ work }, Modifier.size(44.dp), Nn.Red, 4.dp, Color.White.copy(alpha = .18f))
                Text("Memproses ${(work * 100).toInt()}%", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}

/** Kira-kira bagian banner yang terlihat di HP. */
private const val PHONE = 1.06f
