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
internal suspend fun shareImage(ctx: Context, bmp: Bitmap, text: String) {
    val f = withContext(Dispatchers.IO) {
        File(ctx.cacheDir, "share").apply { mkdirs() }.let { File(it, "rekap-ninonime.png") }.also { out -> out.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"; putExtra(Intent.EXTRA_STREAM, uri); putExtra(Intent.EXTRA_TEXT, text); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    ctx.startActivity(Intent.createChooser(send, "Bagikan rekap").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
