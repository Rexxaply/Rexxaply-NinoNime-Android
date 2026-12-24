package com.ninonime.app.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import com.ninonime.app.data.source.SourceHttp
import com.ninonime.app.data.source.hdCoverUrl
import okhttp3.Request
import java.net.URLDecoder
import java.util.concurrent.TimeUnit
import kotlin.math.max

/**
 * Sampul untuk notifikasi sistem. Diunduh dengan klien gambar yang sama dengan aplikasi (DNS lewat HTTPS, User-Agent & Referer situsnya),
 * karena banyak situs menolak permintaan polos dan DNS operator sering memblokirnya.
 */
internal object PushImage {
    private const val MAX_BYTES = 6L * 1024 * 1024
    // Android hanya memberi waktu singkat sesudah pesan push diterima sebelum prosesnya boleh dihentikan
    private val http by lazy { SourceHttp.imageClient.newBuilder().connectTimeout(5, TimeUnit.SECONDS).readTimeout(6, TimeUnit.SECONDS).callTimeout(7, TimeUnit.SECONDS).build() }

    /** Unduh sampul: versi besarnya dulu, lalu alamat aslinya. null = tidak ada / gagal (notifikasi tetap tampil tanpa gambar). Bukan di utas utama. */
    fun load(url: String): Bitmap? {
        val clean = url.trim().takeIf { it.startsWith("https://") } ?: return null
        // sampul Ninokuu bisa membawa Referer yang diminta situsnya: "...jpg#r=https%3A%2F%2Fkomiku.org%2F"
        val ref = clean.substringAfter("#r=", "").takeIf { it.isNotEmpty() }?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrNull() }?.takeIf { it.startsWith("https://") }
        val (base, proxied) = com.ninonime.app.data.komik.KomikImg.parts(clean.substringBefore('#'))
        val t0 = System.nanoTime()
        for (u in listOf(hdCoverUrl(base), base).distinct()) {
            if (System.nanoTime() - t0 > 5_000_000_000L) return null
            runCatching { fetch(u, ref ?: proxied.takeIf { it.startsWith("https://") }) }.getOrNull()?.let { return it }
        }
        return null
    }

    private fun fetch(url: String, ref: String?): Bitmap? {
        val req = Request.Builder().url(url).apply { if (ref != null) header("Referer", ref) }.build()
        val data = http.newCall(req).execute().use { r ->
            val b = r.body
            if (!r.isSuccessful || b == null || b.contentLength() > MAX_BYTES) return null
            val src = b.source()
            if (src.request(MAX_BYTES + 1)) return null
            src.buffer.readByteArray()
        }
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(data, 0, data.size, o)
        if (o.outWidth <= 0 || o.outHeight <= 0) return null
        var step = 1
        while (max(o.outWidth, o.outHeight) / (step * 2) >= 900) step *= 2
        return BitmapFactory.decodeByteArray(data, 0, data.size, BitmapFactory.Options().apply { inSampleSize = step })
    }

    private val smooth get() = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)

    /** Bagian [b] yang mengisi bingkai [w]:[h] penuh; [top] 0 = ambil dari atas, .5 = tengah. */
    private fun crop(b: Bitmap, w: Int, h: Int, top: Float): Rect {
        val k = max(w / b.width.toFloat(), h / b.height.toFloat())
        val cw = (w / k).toInt().coerceIn(1, b.width); val ch = (h / k).toInt().coerceIn(1, b.height)
        val x = (b.width - cw) / 2; val y = ((b.height - ch) * top).toInt()
        return Rect(x, y, x + cw, y + ch)
    }

    /** Gambar kecil di kanan notifikasi: persegi, diambil agak ke atas karena wajah di poster umumnya di sana. */
    fun square(b: Bitmap): Bitmap = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888).also { Canvas(it).drawBitmap(b, crop(b, 256, 256, .12f), Rect(0, 0, 256, 256), smooth) }

    /**
     * Gambar besar saat notifikasi dibentangkan (2:1). Poster tegak akan terpotong tinggal sepertiganya bila dipasang apa adanya, jadi ia
     * ditampilkan utuh di tengah dengan latar dirinya sendiri yang dikaburkan.
     */
    fun wide(b: Bitmap): Bitmap {
        val w = 1024; val h = 512
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = Canvas(out); val full = Rect(0, 0, w, h)
        if (b.width >= b.height * 1.5f) { c.drawBitmap(b, crop(b, w, h, .5f), full, smooth); return out }
        // buram murah: dikecilkan jauh lalu dibesarkan lagi dengan penghalusan
        val tiny = Bitmap.createBitmap(24, 12, Bitmap.Config.ARGB_8888).also { Canvas(it).drawBitmap(b, crop(b, 24, 12, .3f), Rect(0, 0, 24, 12), smooth) }
        c.drawBitmap(Bitmap.createScaledBitmap(tiny, 192, 96, true), null, full, smooth)
        c.drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 0f, h.toFloat(), Color.argb(90, 8, 12, 20), Color.argb(150, 8, 12, 20), Shader.TileMode.CLAMP) })
        val ph = h - 40f; val pw = ph * b.width / b.height
        val box = RectF((w - pw) / 2, 20f, (w + pw) / 2, 20f + ph)
        c.save(); c.clipPath(Path().apply { addRoundRect(box, 18f, 18f, Path.Direction.CW) }); c.drawBitmap(b, null, box, smooth); c.restore()
        return out
    }
}
