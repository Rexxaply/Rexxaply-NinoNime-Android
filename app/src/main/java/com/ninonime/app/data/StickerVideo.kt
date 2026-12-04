package com.ninonime.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.media.MediaMetadataRetriever
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.coroutines.coroutineContext
import kotlin.math.min
import kotlin.math.roundToInt

/** Hasil pembuatan stiker dari video: berkas WebP animasi + info untuk ditampilkan. */
class StickerClip(val bytes: ByteArray, val size: Int, val frames: Int, val frameMs: Int)

/**
 * Mengubah potongan video menjadi WebP animasi (seperti stiker animasi WhatsApp), seluruhnya di HP tanpa pustaka tambahan:
 * frame diambil dengan MediaMetadataRetriever, tiap frame dipadatkan jadi WebP lossy bawaan Android, lalu dirangkai ke
 * wadah WebP animasi (VP8X + ANIM + ANMF). Ukuran dan kualitas diturunkan bertahap sampai muat di [Stickers.MAX_ANIM_BYTES].
 */
object StickerVideo {
    const val MAX_MS = 6_000L
    const val MIN_MS = 1_000L
    private const val BASE = 512
    private const val FPS = 10

    /** Panjang video (ms), atau 0 bila tidak terbaca. */
    fun durationMs(ctx: Context, uri: Uri): Long {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(ctx, uri)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Exception) { 0L } finally { runCatching { r.release() } }
    }

    /**
     * Buat stiker dari [uri] pada [startMs] sepanjang [lenMs]. Bingkai persegi: [zoom] (>=1) dan titik tengah ([cx],[cy]) 0..1
     * dari video (sama dengan pratinjau). [onProgress] menerima 0..1 (frame 0..0,8; pemadatan 0,8..1).
     */
    suspend fun make(ctx: Context, uri: Uri, startMs: Long, lenMs: Long, zoom: Float, cx: Float, cy: Float, onProgress: (Float) -> Unit): StickerClip =
        withContext(Dispatchers.Default) {
            val len = lenMs.coerceIn(MIN_MS, MAX_MS)
            val n = ((len * FPS) / 1000L).toInt().coerceAtLeast(8)
            val stepUs = len * 1000L / n
            val frames = ArrayList<Bitmap>(n)
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(ctx, uri)
                for (i in 0 until n) {
                    coroutineContext.ensureActive()
                    val src = r.getFrameAtTime(startMs * 1000L + i * stepUs, MediaMetadataRetriever.OPTION_CLOSEST)
                        ?: frames.lastOrNull()?.let { it.copy(it.config ?: Bitmap.Config.RGB_565, false) }
                        ?: throw IllegalStateException("Frame video tidak bisa dibaca.")
                    frames += squareCrop(src, zoom, cx, cy)
                    onProgress(0.8f * (i + 1) / n)
                }
            } catch (e: Throwable) {
                frames.forEach { it.recycle() }; throw e
            } finally { runCatching { r.release() } }

            pack(frames, len, onProgress)
        }

    /** Padatkan [frames] (dan daur ulang) jadi WebP animasi sepanjang [len] ms yang muat di batas ukuran. */
    private suspend fun pack(frames: List<Bitmap>, len: Long, onProgress: (Float) -> Unit): StickerClip {
        try {
            // tangga ukuran/kualitas dari yang terbaik ke yang paling hemat; lalu frame dijarangkan
            val ladder = listOf(512 to 60, 512 to 45, 448 to 45, 384 to 50, 384 to 38, 320 to 40, 256 to 45, 256 to 30, 192 to 35)
            for (step in 1..2) {
                val use = if (step == 1) frames else frames.filterIndexed { i, _ -> i % 2 == 0 }
                val ms = (len / use.size).toInt().coerceAtLeast(20)
                for ((k, lq) in ladder.withIndex()) {
                    coroutineContext.ensureActive()
                    onProgress(0.8f + 0.2f * ((k + 1f) / ladder.size))
                    val b = AnimWebp.encode(use, lq.first, ms, lq.second)
                    if (b.size <= Stickers.MAX_ANIM_BYTES) return StickerClip(b, lq.first, use.size, ms)
                }
            }
            throw IllegalStateException("Potongan terlalu rumit untuk muat 500 KB. Coba potongan yang lebih pendek.")
        } finally { frames.forEach { it.recycle() } }
    }

    /**
     * GIF / WebP animasi → stiker: dimainkan sekali dengan [android.graphics.drawable.AnimatedImageDrawable] lalu tiap ~100 ms
     * digambar jadi frame (maks 6 detik), dipotong persegi di tengah, dan dipadatkan seperti video. Butuh Android 9+.
     */
    suspend fun fromAnimated(ctx: Context, uri: Uri, onProgress: (Float) -> Unit): StickerClip = withContext(Dispatchers.Default) {
        if (android.os.Build.VERSION.SDK_INT < 28) throw IllegalStateException("Butuh Android 9 atau lebih baru.")
        val d = android.graphics.ImageDecoder.decodeDrawable(android.graphics.ImageDecoder.createSource(ctx.contentResolver, uri)) { dec, info, _ ->
            if (maxOf(info.size.width, info.size.height) > 1200) dec.setTargetSampleSize(2)
        } as? android.graphics.drawable.AnimatedImageDrawable ?: throw IllegalStateException("Berkas ini bukan gambar bergerak.")
        val w = d.intrinsicWidth.coerceAtLeast(1); val h = d.intrinsicHeight.coerceAtLeast(1)
        var ended = false
        d.registerAnimationCallback(object : android.graphics.drawable.Animatable2.AnimationCallback() { override fun onAnimationEnd(x: android.graphics.drawable.Drawable?) { ended = true } })
        d.repeatCount = 0
        d.setBounds(0, 0, w, h)
        val frames = ArrayList<Bitmap>()
        val t0 = android.os.SystemClock.uptimeMillis()
        try {
            d.start()
            while (true) {
                coroutineContext.ensureActive()
                val el = android.os.SystemClock.uptimeMillis() - t0
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                Canvas(bmp).also { it.drawColor(android.graphics.Color.BLACK); d.draw(it) }
                frames += squareCrop(bmp, 1f, 0.5f, 0.5f)
                onProgress(0.8f * (el / MAX_MS.toFloat()).coerceIn(0f, 1f))
                if (ended || el >= MAX_MS || frames.size >= 60) break
                kotlinx.coroutines.delay(1000L / FPS)
            }
            d.stop()
        } catch (e: Throwable) { frames.forEach { it.recycle() }; throw e }
        val len = (android.os.SystemClock.uptimeMillis() - t0).coerceIn(MIN_MS, MAX_MS)
        if (frames.size < 2) { frames.forEach { it.recycle() }; throw IllegalStateException("Gambar bergerak terlalu singkat.") }
        pack(frames, len, onProgress)
    }

    /** Potong persegi (zoom/pusat sama dengan pratinjau) lalu kecilkan ke [BASE]; hasil RGB_565 agar hemat memori. */
    private fun squareCrop(src: Bitmap, zoom: Float, cx: Float, cy: Float): Bitmap {
        val w = src.width; val h = src.height
        val side = (min(w, h) / zoom.coerceAtLeast(1f))
        val hx = side / 2f / w; val hy = side / 2f / h
        val x = ((cx.coerceIn(hx, 1f - hx) * w) - side / 2f).roundToInt().coerceIn(0, (w - 1))
        val y = ((cy.coerceIn(hy, 1f - hy) * h) - side / 2f).roundToInt().coerceIn(0, (h - 1))
        val s = side.roundToInt().coerceAtLeast(1).coerceAtMost(min(w - x, h - y))
        val out = Bitmap.createBitmap(BASE, BASE, Bitmap.Config.RGB_565)
        val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        Canvas(out).drawBitmap(src, Rect(x, y, x + s, y + s), Rect(0, 0, BASE, BASE), p)
        if (src !== out) src.recycle()
        return out
    }
}

/** Perangkai WebP animasi: tiap frame dipadatkan jadi WebP lossy diam, bagian "VP8 " diambil dan dibungkus chunk ANMF. */
internal object AnimWebp {
    fun encode(frames: List<Bitmap>, size: Int, frameMs: Int, quality: Int): ByteArray {
        val chunks = ArrayList<ByteArray>(frames.size)
        for (f in frames) {
            val sc = if (f.width == size) f else Bitmap.createScaledBitmap(f, size, size, true)
            val bo = ByteArrayOutputStream(24_000)
            @Suppress("DEPRECATION")
            val fmt = if (android.os.Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
            sc.compress(fmt, quality, bo)
            if (sc !== f) sc.recycle()
            chunks += vp8Chunk(bo.toByteArray())
        }
        val out = ByteArrayOutputStream(chunks.sumOf { it.size + 32 } + 64)
        val body = ByteArrayOutputStream()
        // VP8X: bendera animasi, kanvas size x size
        body.write(tag("VP8X")); body.write(le32(10))
        body.write(byteArrayOf(0x02, 0, 0, 0)); body.write(le24(size - 1)); body.write(le24(size - 1))
        // ANIM: latar transparan, ulang tanpa henti
        body.write(tag("ANIM")); body.write(le32(6)); body.write(byteArrayOf(0, 0, 0, 0, 0, 0))
        for (c in chunks) {
            val payload = 16 + c.size
            body.write(tag("ANMF")); body.write(le32(payload))
            body.write(le24(0)); body.write(le24(0)); body.write(le24(size - 1)); body.write(le24(size - 1))
            body.write(le24(frameMs)); body.write(byteArrayOf(0x02))   // tanpa blending, tanpa dispose
            body.write(c)
            if (payload % 2 == 1) body.write(0)
        }
        val b = body.toByteArray()
        out.write(tag("RIFF")); out.write(le32(4 + b.size)); out.write(tag("WEBP")); out.write(b)
        return out.toByteArray()
    }

    /** Ambil chunk "VP8 " (lengkap dengan header & padding) dari WebP diam. */
    private fun vp8Chunk(webp: ByteArray): ByteArray {
        var p = 12
        while (p + 8 <= webp.size) {
            val t = String(webp, p, 4, Charsets.ISO_8859_1)
            val sz = (webp[p + 4].toInt() and 0xFF) or ((webp[p + 5].toInt() and 0xFF) shl 8) or ((webp[p + 6].toInt() and 0xFF) shl 16) or ((webp[p + 7].toInt() and 0xFF) shl 24)
            val end = p + 8 + sz + (sz and 1)
            if (t == "VP8 " || t == "VP8L") return webp.copyOfRange(p, minOf(end, webp.size))
            p = end
        }
        throw IllegalStateException("Format WebP frame tidak dikenali.")
    }

    private fun tag(s: String) = s.toByteArray(Charsets.ISO_8859_1)
    private fun le32(v: Int) = byteArrayOf(v.toByte(), (v shr 8).toByte(), (v shr 16).toByte(), (v shr 24).toByte())
    private fun le24(v: Int) = byteArrayOf(v.toByte(), (v shr 8).toByte(), (v shr 16).toByte())
}
