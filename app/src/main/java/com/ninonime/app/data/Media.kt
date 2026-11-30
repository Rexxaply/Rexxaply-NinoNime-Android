package com.ninonime.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt

/** Foto di chat/komentar: nama berkas di R2 + ukuran asli (supaya tempatnya disiapkan sebelum gambar termuat). */
data class Photo(val key: String, val w: Int, val h: Int) {
    val url: String get() = StickerConfig.url(key)
    /** Lebar/tinggi; 1 bila ukuran tidak diketahui. */
    val ratio: Float get() = if (w > 0 && h > 0) (w.toFloat() / h).coerceIn(0.4f, 2.5f) else 1f
}

/** Foto yang sudah dikompres di HP, belum diunggah (pratinjau di kolom tulis). */
class PendingPhoto(val bitmap: Bitmap, val webp: ByteArray) {
    val w: Int get() = bitmap.width
    val h: Int get() = bitmap.height
}

/**
 * Unggah ke Cloudflare R2 lewat Worker (lihat [StickerConfig]) + pengolahan gambar di HP.
 * Folder di R2: u/ stiker, c/ foto chat (dihapus otomatis 30 hari), k/ foto komentar.
 */
object Media {
    private val WEBP = "image/webp".toMediaType()

    /** Unggah WebP; [kind] = "sticker" | "chat" | "comment". Mengembalikan nama berkas di R2, atau melempar [ApiError]. */
    suspend fun put(webp: ByteArray, kind: String): String {
        val token = Supa.accessToken() ?: throw ApiError("Masuk dulu untuk mengunggah.")
        return withContext(Dispatchers.IO) {
            val req = Request.Builder().url("${StickerConfig.API}/upload?kind=$kind").put(webp.toRequestBody(WEBP))
                .header("Authorization", "Bearer $token").build()
            val (code, text) = try {
                Supa.http.newCall(req).execute().use { it.code to it.body?.string().orEmpty() }
            } catch (e: IOException) { throw ApiError("Tidak ada koneksi, coba lagi.") }
            val j = runCatching { Supa.json.parseToJsonElement(text) as? JsonObject }.getOrNull()
            if (code !in 200..299) throw ApiError(j?.str("error") ?: "Gagal mengunggah (HTTP $code).")
            j?.str("key") ?: throw ApiError("Gagal mengunggah.")
        }
    }

    /** Hapus berkas milik sendiri di R2. Galat diabaikan (berkas yatim tidak berbahaya). */
    suspend fun remove(key: String) {
        val token = Supa.accessToken() ?: return
        withContext(Dispatchers.IO) {
            runCatching {
                Supa.http.newCall(Request.Builder().url("${StickerConfig.API}/object/$key").delete().header("Authorization", "Bearer $token").build())
                    .execute().close()
            }
        }
    }

    /** Batas ukuran berkas asli yang boleh dipilih dari galeri (sebelum dikompres di HP). */
    const val MAX_SOURCE_BYTES = 30L * 1024 * 1024

    /** Ukuran berkas di galeri (byte), atau -1 bila tidak diketahui. */
    fun sizeOf(ctx: Context, uri: Uri): Long = runCatching {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null
        } ?: ctx.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
    }.getOrNull() ?: -1L

    /** Lempar [ApiError] bila berkas asli lebih dari 30 MB. */
    fun checkSize(ctx: Context, uri: Uri) {
        if (sizeOf(ctx, uri) > MAX_SOURCE_BYTES) throw ApiError("Foto terlalu besar, maksimal 30 MB.")
    }

    /** Buka gambar dari galeri sebagai bitmap biasa (bisa digambar ulang), sisi terpanjang maks [maxSide] px. */
    fun loadBitmap(ctx: Context, uri: Uri, maxSide: Int): Bitmap? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { d, info, _ ->
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val m = max(info.size.width, info.size.height)
                if (m > maxSide) {
                    val f = maxSide.toFloat() / m
                    d.setTargetSize((info.size.width * f).roundToInt().coerceAtLeast(1), (info.size.height * f).roundToInt().coerceAtLeast(1))
                }
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var ss = 1
            while (max(bounds.outWidth, bounds.outHeight) / (ss * 2) >= maxSide) ss *= 2
            val b = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = ss }) }
            b?.let { scaleDown(it, maxSide) }
        }
    }.getOrNull()

    private fun scaleDown(b: Bitmap, maxSide: Int): Bitmap {
        val m = max(b.width, b.height)
        if (m <= maxSide) return b
        val f = maxSide.toFloat() / m
        return Bitmap.createScaledBitmap(b, (b.width * f).roundToInt().coerceAtLeast(1), (b.height * f).roundToInt().coerceAtLeast(1), true)
    }

    fun webp(b: Bitmap, quality: Int): ByteArray {
        val o = ByteArrayOutputStream()
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSY else legacyWebp()
        b.compress(format, quality, o)
        return o.toByteArray()
    }

    // Android 8–10 hanya punya CompressFormat.WEBP (usang sejak Android 11, tapi satu-satunya pilihan di versi itu)
    @Suppress("DEPRECATION")
    private fun legacyWebp() = Bitmap.CompressFormat.WEBP

    /**
     * Siapkan foto untuk chat/komentar. Berkas asli maks 30 MB; dikompres di HP ke sisi terpanjang 1600 px,
     * WebP ±300 KB (maks 550 KB; batas Worker 600 KB): kualitas diturunkan dulu, lalu ukuran.
     * Melempar [ApiError] (terlalu besar) atau mengembalikan null bila gambar tidak bisa dibuka.
     */
    suspend fun preparePhoto(ctx: Context, uri: Uri): PendingPhoto? = withContext(Dispatchers.Default) {
        checkSize(ctx, uri)
        var b = loadBitmap(ctx, uri, 1600) ?: return@withContext null
        for (side in intArrayOf(1600, 1280, 1024, 800)) {
            b = scaleDown(b, side)
            for (q in intArrayOf(82, 74, 64, 54)) {
                val bytes = webp(b, q)
                if (bytes.size <= 320_000 || (q == 54 && bytes.size <= 550_000)) return@withContext PendingPhoto(b, bytes)
            }
        }
        null
    }

    /** Unggah foto yang sudah disiapkan → [Photo]. [kind] "chat" atau "comment". */
    suspend fun upload(p: PendingPhoto, kind: String): Photo = Photo(put(p.webp, kind), p.w, p.h)
}
