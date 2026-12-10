package com.ninonime.app.ui.screens

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.provider.MediaStore
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Ambil gambar kartu dari layer (salinan ARGB biasa supaya aman dikompres). */
internal suspend fun captureCard(layer: GraphicsLayer): Bitmap {
    val src = layer.toImageBitmap().asAndroidBitmap()
    return withContext(Dispatchers.Default) { src.copy(Bitmap.Config.ARGB_8888, false) ?: error("Gambar kosong.") }
}

/** Simpan PNG ke Pictures/NinoNime (Android 10+ tanpa izin tambahan). false bila perangkat lebih lama. */
internal suspend fun saveToGallery(ctx: Context, bmp: Bitmap, name: String): Boolean = withContext(Dispatchers.IO) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@withContext false
    val cv = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "$name.png")
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/NinoNime")
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }
    val res = ctx.contentResolver
    val uri = res.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv) ?: error("Galeri menolak menyimpan.")
    res.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } ?: error("Tidak bisa menulis gambar.")
    cv.clear(); cv.put(MediaStore.Images.Media.IS_PENDING, 0); res.update(uri, cv, null, null)
    true
}

/** Bagikan PNG lewat lembar bagikan Android (file sementara di cache, dibuka lewat FileProvider). */
internal suspend fun shareImage(ctx: Context, bmp: Bitmap, text: String, fileName: String = "rekap-ninonime.png", title: String = "Bagikan rekap") {
    val f = withContext(Dispatchers.IO) {
        File(ctx.cacheDir, "share").apply { mkdirs() }.let { File(it, fileName) }.also { out -> out.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"; putExtra(Intent.EXTRA_STREAM, uri); putExtra(Intent.EXTRA_TEXT, text); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    ctx.startActivity(Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** Tempel kartu di kanvas 1080x1920 (9:16) bertema merek NinoNime supaya pas untuk story. */
internal suspend fun storyBitmap(card: Bitmap): Bitmap = withContext(Dispatchers.Default) {
    val w = 1080; val h = 1920
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(out)
    c.drawColor(0xFF0B1018.toInt())
    val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    p.shader = android.graphics.RadialGradient(0f, 0f, w * 1.1f, intArrayOf(0x66E0242B, 0x00E0242B), null, android.graphics.Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
    p.shader = android.graphics.RadialGradient(w.toFloat(), h.toFloat(), w * 1.1f, intArrayOf(0x44F2B33D, 0x00F2B33D), null, android.graphics.Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
    var tw = (w - 80).toFloat()
    var th = card.height * tw / card.width
    val maxH = (h - 160).toFloat()
    if (th > maxH) { tw *= maxH / th; th = maxH }
    val left = (w - tw) / 2f; val top = (h - th) / 2f
    c.drawBitmap(card, null, android.graphics.RectF(left, top, left + tw, top + th), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
    out
}
