package com.ninonime.app.data.clip

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceInputStream
import androidx.media3.datasource.DataSpec
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlaySettings
import com.ninonime.app.data.source.MediaHttp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Subtitle terpisah (softsub `.vtt`/`.srt`) yang sedang aktif di pemutar saat Clip dibuka. */
class ClipSubtitle(val label: String, val url: String)

/**
 * Pemuat subtitle Clip. Jaringannya SAMA dengan pemutar ([MediaHttp.dataSourceFactory] dibuat dari URL MEDIA): Referer/Origin
 * ikut, Cookie hanya ke host yang sama dengan media, token sesi CDN ditempel interceptor. Hanya http(s); ukuran dibatasi 2 MB.
 */
@UnstableApi
object ClipSubtitleLoader {
    private const val MAX_BYTES = 2 * 1024 * 1024

    /** Semua cue berkas; kosong bila gagal diunduh/dibaca (ekspor lalu berjalan tanpa subtitle). Panggil dari coroutine mana pun. */
    suspend fun load(src: ClipSource): List<SubtitleCues.Cue> = withContext(Dispatchers.IO) {
        val sub = src.subtitle ?: return@withContext emptyList()
        runCatching<List<SubtitleCues.Cue>> {
            val uri = Uri.parse(sub.url)
            if (uri.scheme != "http" && uri.scheme != "https") return@runCatching emptyList()
            val ds = MediaHttp.dataSourceFactory(src.url, src.headers).createDataSource()
            val input = DataSourceInputStream(ds, DataSpec(uri))
            val bytes = try {
                val buf = java.io.ByteArrayOutputStream()
                val tmp = ByteArray(16 * 1024)
                while (true) {
                    val n = input.read(tmp)
                    if (n < 0) break
                    buf.write(tmp, 0, n)
                    if (buf.size() > MAX_BYTES) return@runCatching emptyList()      // terlalu besar: bukan subtitle biasa
                }
                buf.toByteArray()
            } finally { runCatching { input.close() } }
            SubtitleCues.parse(String(bytes, Charsets.UTF_8))
        }.getOrDefault(emptyList())
    }
}

/**
 * Overlay Transformer yang menggambar teks subtitle permanen (hardsub) di bawah bingkai keluaran: putih tebal + garis tepi hitam.
 * [cues] sudah digeser ke awal klip ([SubtitleCues.window]); waktu presentasi Transformer dimulai dari 0 di awal klip.
 * [outW]x[outH] = ukuran bingkai keluaran (piksel), dipakai untuk ukuran huruf dan lebar baris.
 */
@UnstableApi
class SubtitleOverlay(private val cues: List<SubtitleCues.Cue>, private val outW: Int, private val outH: Int) : BitmapOverlay() {
    private val blank: Bitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
    private var cachedText: String? = null
    private var cachedBmp: Bitmap = blank
    private val shown = OverlaySettings.Builder().setBackgroundFrameAnchor(0f, -1f).setOverlayFrameAnchor(0f, -1f).build()
    private val hidden = OverlaySettings.Builder().setAlphaScale(0f).build()

    private fun textAt(presentationTimeUs: Long) = SubtitleCues.textAt(cues, presentationTimeUs / 1000)

    override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings =
        if (textAt(presentationTimeUs) == null) hidden else shown

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        val text = textAt(presentationTimeUs) ?: return blank
        if (text != cachedText) { cachedBmp = render(text); cachedText = text }
        return cachedBmp
    }

    private fun render(text: String): Bitmap {
        val size = (minOf(outW, outH) * 0.056f).coerceAtLeast(16f)
        val fill = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size; color = Color.WHITE; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val stroke = TextPaint(fill).apply { style = Paint.Style.STROKE; strokeWidth = size * 0.16f; strokeJoin = Paint.Join.ROUND; color = Color.BLACK }
        val maxW = (outW * 0.9f).toInt().coerceAtLeast(8)
        fun layoutOf(p: TextPaint) = StaticLayout.Builder.obtain(text, 0, text.length, p, maxW)
            .setAlignment(Layout.Alignment.ALIGN_CENTER).setLineSpacing(0f, 1.05f).setMaxLines(4)
            .setEllipsize(android.text.TextUtils.TruncateAt.END).build()
        val lf = layoutOf(fill); val ls = layoutOf(stroke)
        val pad = size * 0.08f
        val bottom = (outH * 0.05f).coerceAtLeast(8f)
        val bmp = Bitmap.createBitmap(outW.coerceAtLeast(2), (lf.height + pad * 2 + bottom).toInt().coerceAtLeast(2), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.translate((outW - maxW) / 2f, pad)
        ls.draw(c); lf.draw(c)
        return bmp
    }
}
