package com.ninonime.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Dns
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max
import kotlin.math.min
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

    /** DNS dengan batas waktu 10 dtk: pencarian DNS bawaan Android tidak punya batas, di jaringan tertentu bisa menggantung lama. */
    private val boundedDns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val f = FutureTask { Dns.SYSTEM.lookup(hostname) }
            Thread(f, "dns-$hostname").apply { isDaemon = true; start() }
            try { return f.get(10, TimeUnit.SECONDS) }
            catch (e: TimeoutException) { f.cancel(true); throw UnknownHostException("DNS timeout: $hostname") }
            catch (e: ExecutionException) { throw (e.cause as? UnknownHostException) ?: UnknownHostException(hostname) }
        }
    }

    /** Klien unggah: DNS bertenggat + batas total satu panggilan 40 dtk, supaya spinner tidak berputar tanpa ujung. */
    internal val uploadHttp by lazy { Supa.http.newBuilder().dns(boundedDns).callTimeout(40, TimeUnit.SECONDS).build() }

    /** Panggil OkHttp tanpa memblokir thread; dibatalkan seketika bila coroutine dibatalkan. */
    internal suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { runCatching { cancel() } }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) { if (cont.isActive) cont.resumeWithException(e) }
            override fun onResponse(call: Call, response: Response) { if (cont.isActive) cont.resume(response) else response.close() }
        })
    }

    /** Unggah WebP; [kind] = "sticker" | "chat" | "comment". Mengembalikan nama berkas di R2, atau melempar [ApiError]. */
    suspend fun put(webp: ByteArray, kind: String, mime: okhttp3.MediaType = WEBP): String {
        val token = Supa.accessToken() ?: throw ApiError("Masuk dulu untuk mengunggah.")
        val req = Request.Builder().url("${StickerConfig.API}/upload?kind=$kind").put(webp.toRequestBody(mime))
            .header("Authorization", "Bearer $token").build()
        val (code, text) = try {
            uploadHttp.newCall(req).await().use { r -> r.code to withContext(Dispatchers.IO) { r.body?.string().orEmpty() } }
        } catch (e: IOException) { throw ApiError("Server stiker tidak terjangkau dari jaringan ini. Coba ganti Wi-Fi atau data seluler, lalu ulangi. [${e.javaClass.simpleName}: ${e.message.orEmpty().take(80)}]") }
        val j = runCatching { Supa.json.parseToJsonElement(text) as? JsonObject }.getOrNull()
        if (code !in 200..299) throw ApiError(j?.str("error") ?: "Gagal mengunggah (HTTP $code).")
        return j?.str("key") ?: throw ApiError("Gagal mengunggah.")
    }

    /** Unggah GIF (avatar/banner) ke R2; [kind] = "avatar" | "banner". Mengembalikan alamat publik penuh. */
    suspend fun putGif(gif: ByteArray, kind: String): String =
        StickerConfig.url(put(gif, kind, "image/gif".toMediaType()))

    /** Foto single lagu: dipotong persegi dari tengah, 480 px, WebP (≤ batas Worker 150 KB). Null bila gambar tidak bisa dibuka. */
    suspend fun prepareCover(ctx: Context, uri: Uri): ByteArray? = withContext(Dispatchers.Default) {
        checkSize(ctx, uri)
        val bmp = loadBitmap(ctx, uri, 1200) ?: return@withContext null
        val side = min(bmp.width, bmp.height)
        var sq = Bitmap.createBitmap(bmp, (bmp.width - side) / 2, (bmp.height - side) / 2, side, side)
        for (px in intArrayOf(480, 360, 280)) {
            if (sq.width > px) sq = Bitmap.createScaledBitmap(sq, px, px, true)
            for (q in intArrayOf(82, 70, 58, 46)) { val out = webp(sq, q); if (out.size <= 140_000) return@withContext out }
        }
        null
    }

    /** Unggah sampul single ke R2; mengembalikan alamat publik penuh. */
    suspend fun putCover(webp: ByteArray): String = StickerConfig.url(put(webp, "cover"))

    /** Hapus berkas R2 berdasarkan alamat publiknya; alamat selain milik R2 stiker diabaikan. */
    suspend fun removeUrl(url: String?) {
        val base = StickerConfig.url("")
        if (!url.isNullOrBlank() && url.startsWith(base)) remove(url.removePrefix(base))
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
