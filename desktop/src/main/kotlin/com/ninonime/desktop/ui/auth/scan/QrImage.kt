package com.ninonime.desktop.ui.auth.scan

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder

private val Ink = Color(0xFF0B1018)

/** QR hitam di atas putih supaya terbaca semua kamera. Koreksi tertinggi (H), jadi logo kecil di tengahnya aman. */
@Composable
fun QrImage(text: String, modifier: Modifier = Modifier) {
    val m = remember(text) { Encoder.encode(text, ErrorCorrectionLevel.H).matrix }
    Canvas(modifier.semantics { contentDescription = "Kode QR untuk masuk dari HP" }) {
        val n = m.width; val u = size.width / n
        val dots = Path()
        for (y in 0 until n) for (x in 0 until n) if (m.get(x, y).toInt() == 1 && !eye(x, y, n)) dots.addRect(Rect(Offset(x * u, y * u), Size(u * 1.01f, u * 1.01f)))
        drawPath(dots, Ink)
        for ((x, y) in listOf(0 to 0, n - 7 to 0, 0 to n - 7)) drawEye(x * u, y * u, u)
    }
}

/** Tiga kotak besar di sudut, digambar sendiri dengan sudut membulat. */
private fun eye(x: Int, y: Int, n: Int) = (x < 7 && y < 7) || (x >= n - 7 && y < 7) || (x < 7 && y >= n - 7)

private fun DrawScope.drawEye(x: Float, y: Float, u: Float) {
    fun box(inset: Float, side: Float, radius: Float, color: Color) = drawRoundRect(color, Offset(x + inset * u, y + inset * u), Size(side * u, side * u), CornerRadius(radius * u))
    box(0f, 7f, 1.7f, Ink); box(1f, 5f, 1.1f, Color.White); box(2f, 3f, .8f, Ink)
}
