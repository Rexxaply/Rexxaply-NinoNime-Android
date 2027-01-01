package com.ninonime.app.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import com.ninonime.app.data.Media
import com.ninonime.app.ui.common.ChatWalls
import com.ninonime.app.ui.common.NnToast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Foto latar chat di HP ini. Disimpan di folder aplikasi, tidak pernah dikirim ke server dan tidak ikut backup pengaturan. */
internal object WallPhoto {
    /** Sisi terpanjangnya; cukup tajam untuk layar HP tanpa memakan banyak memori. */
    private const val SIDE = 1_920
    private fun file(ctx: Context) = File(ctx.filesDir, "latar-chat.jpg")
    fun exists(ctx: Context) = file(ctx).length() > 0L

    /** Muat foto yang tersimpan bila belum ada di memori. */
    suspend fun load(ctx: Context) {
        if (ChatWalls.photo != null || !exists(ctx)) return
        ChatWalls.photo = withContext(Dispatchers.IO) { runCatching { BitmapFactory.decodeFile(file(ctx).path) }.getOrNull() }?.asImageBitmap()
    }

    suspend fun save(ctx: Context, uri: Uri): Boolean {
        val b = withContext(Dispatchers.IO) {
            val b = Media.loadBitmap(ctx, uri, SIDE) ?: return@withContext null
            val tmp = File(ctx.filesDir, "latar-chat.tmp")
            if (!tmp.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 88, it) } || !tmp.renameTo(file(ctx))) return@withContext null
            b
        } ?: return false
        ChatWalls.usePhoto(b.asImageBitmap()); return true
    }

    fun drop(ctx: Context) { file(ctx).delete(); ChatWalls.dropPhoto() }
}

/** Membuka galeri untuk memilih foto latar. */
@Composable
internal fun rememberWallPicker(): () -> Unit {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val open = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            val ok = try { WallPhoto.save(ctx, uri) } catch (e: CancellationException) { throw e } catch (e: Exception) { false }
            NnToast.show(if (ok) "Foto dipasang sebagai latar chat" else "Fotonya tidak bisa dibuka. Coba foto lain.")
        }
    }
    return remember { { open.launch("image/*") } }
}
