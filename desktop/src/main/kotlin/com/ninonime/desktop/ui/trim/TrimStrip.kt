package com.ninonime.desktop.ui.trim

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.ninonime.desktop.theme.Nn
import java.awt.Cursor
import kotlin.math.abs

private enum class Grip { HEAD, TAIL, BODY }

/** Jejeran gambar videonya. Pegangan emas mengubah awal dan akhir, bagian tengahnya menggeser keduanya. [at] = posisi putar di seluruh video. */
@Composable
internal fun TrimStrip(t: Trim, thumbs: List<ImageBitmap>, at: Float, enabled: Boolean) {
    Box(
        Modifier.fillMaxWidth().height(68.dp).clip(RoundedCornerShape(14.dp)).background(Nn.S2).pointerHoverIcon(PointerIcon(Cursor.getPredefinedCursor(Cursor.E_RESIZE_CURSOR))).pointerInput(t, enabled) {
            if (!enabled) return@pointerInput
            var grip = Grip.BODY; val near = 22.dp.toPx()
            detectDragGestures({ p ->
                val a = p.x - size.width * t.start / t.dur; val b = p.x - size.width * t.end / t.dur
                grip = if (minOf(abs(a), abs(b)) <= near || a < 0 || b > 0) { if (abs(a) <= abs(b)) Grip.HEAD else Grip.TAIL } else Grip.BODY
            }) { c, _ ->
                c.consume(); val ms = (c.position.x / size.width * t.dur).coerceIn(0f, t.dur)
                when (grip) { Grip.HEAD -> t.head(ms); Grip.TAIL -> t.tail(ms); Grip.BODY -> t.slide((c.position.x - c.previousPosition.x) / size.width * t.dur) }
            }
        },
    ) {
        Row(Modifier.fillMaxSize()) { for (b in thumbs) Image(b, null, Modifier.weight(1f).fillMaxHeight(), contentScale = ContentScale.Crop) }
        Canvas(Modifier.fillMaxSize()) {
            val x0 = size.width * t.start / t.dur; val x1 = size.width * t.end / t.dur; val shade = Color(0xB3000000)
            drawRect(shade, Offset.Zero, Size(x0, size.height)); drawRect(shade, Offset(x1, 0f), Size(size.width - x1, size.height))
            val line = 3.dp.toPx(); val grip = 12.dp.toPx(); val round = CornerRadius(5.dp.toPx())
            drawRoundRect(Nn.Gold, Offset(x0 + line / 2, line / 2), Size(x1 - x0 - line, size.height - line), round, Stroke(line))
            for (x in listOf(x0, x1 - grip)) {
                drawRoundRect(Nn.Gold, Offset(x, 0f), Size(grip, size.height), round)
                drawRoundRect(Color(0xFF2A1600), Offset(x + grip / 2 - 1.dp.toPx(), size.height * .34f), Size(2.dp.toPx(), size.height * .32f), CornerRadius(1.dp.toPx()))
            }
            val x = (size.width * at / t.dur).coerceIn(x0 + grip, (x1 - grip).coerceAtLeast(x0 + grip))
            drawLine(Color.White, Offset(x, line), Offset(x, size.height - line), 2.dp.toPx())
        }
    }
}
