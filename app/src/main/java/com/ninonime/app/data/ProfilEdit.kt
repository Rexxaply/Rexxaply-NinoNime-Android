package com.ninonime.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream

/** Ubah foto profil (bucket "avatars", sama dengan Ninokuu) dan username login. */
object ProfilEdit {
    private const val MAX_BYTES = 10 * 1024 * 1024

    /** Potong persegi dari tengah, kecilkan maks 256 px (hemat egress server), simpan JPEG. */
    private suspend fun squareJpeg(ctx: Context, uri: Uri): ByteArray = withContext(Dispatchers.IO) {
        val size = ctx.contentResolver.openInputStream(uri)?.use { it.available() } ?: 0
        if (size > MAX_BYTES) throw ApiError("Foto terlalu besar (maks 10 MB).")
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1600) sample *= 2
        val bmp = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
            ?: throw ApiError("Foto tidak bisa dibaca.")
        val side = minOf(bmp.width, bmp.height)
        val crop = Bitmap.createBitmap(bmp, (bmp.width - side) / 2, (bmp.height - side) / 2, side, side)
        val out = if (side > 256) Bitmap.createScaledBitmap(crop, 256, 256, true) else crop
        ByteArrayOutputStream().also { out.compress(Bitmap.CompressFormat.JPEG, 72, it) }.toByteArray()
    }

    const val AVATAR_GIF_MAX = BannerRules.AVATAR_GIF_MAX

    /** Pilih foto → unggah → simpan jalurnya di profil → hapus foto lama. */
    suspend fun setAvatar(ctx: Context, uri: Uri) {
        val uid = Supa.session?.userId ?: throw ApiError("Masuk dulu.")
        val old = (Supa.rest("profiles?id=eq.$uid&select=avatar_path") as? kotlinx.serialization.json.JsonArray)?.firstOrNull()
            ?.let { (it as? JsonObject)?.get("avatar_path") as? JsonPrimitive }?.contentOrNull
        val gif = ctx.contentResolver.getType(uri) == "image/gif"
        // GIF dipakai apa adanya supaya avatar tetap bergerak (maks 3 MB karena avatar dimuat di banyak tempat); lainnya jadi JPEG persegi
        val bytes = if (gif) kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val raw = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: throw ApiError("GIF tidak bisa dibaca.")
            if (raw.size > AVATAR_GIF_MAX) throw ApiError("GIF avatar terlalu besar (${"%.1f".format(raw.size / 1_000_000f)} MB). Maksimal ${AVATAR_GIF_MAX / 1_000_000} MB.")
            raw
        } else squareJpeg(ctx, uri)
        // GIF → R2 (alamat penuh disimpan di avatar_path, tanpa egress Supabase); JPEG tetap di Supabase
        val path = if (gif) Media.putGif(bytes, "avatar") else "$uid/${System.currentTimeMillis()}.jpg"
        if (!gif) Supa.storagePut("avatars", path, bytes, "image/jpeg")
        try { Supa.patch("profiles?id=eq.$uid", buildJsonObject { put("avatar_path", path) }) }
        catch (e: Exception) { if (gif) Media.removeUrl(path) else Supa.storageRemove("avatars", path); throw e }
        dropAvatar(old, path)
        Account.refreshProfile()
    }

    suspend fun removeAvatar() {
        val uid = Supa.session?.userId ?: return
        val old = (Supa.rest("profiles?id=eq.$uid&select=avatar_path") as? kotlinx.serialization.json.JsonArray)?.firstOrNull()
            ?.let { (it as? JsonObject)?.get("avatar_path") as? JsonPrimitive }?.contentOrNull
        Supa.patch("profiles?id=eq.$uid", buildJsonObject { put("avatar_path", JsonPrimitive(null as String?)) })
        dropAvatar(old, null)
        Account.refreshProfile()
    }

    private suspend fun dropAvatar(old: String?, keep: String?) {
        if (old.isNullOrBlank() || old == keep) return
        if (old.startsWith("https://")) Media.removeUrl(old) else Supa.storageRemove("avatars", old)
    }

    /** Ganti username login. Melempar ApiError dengan pesan server bila ditolak. */
    suspend fun changeUsername(u: String) {
        val r = Supa.rpc("nn_change_username", buildJsonObject { put("p_username", u.trim().lowercase()) }) as? JsonObject
        if ((r?.get("ok") as? JsonPrimitive)?.contentOrNull != "true") throw ApiError((r?.get("error") as? JsonPrimitive)?.contentOrNull ?: "Gagal mengganti username.")
        Account.saveUsername((r["username"] as? JsonPrimitive)?.contentOrNull ?: u.trim().lowercase())
    }

    /** Ganti nama tampilan NinoNime (kosong = hapus, kembali ke nama Ninokuu/username). Melempar ApiError dengan pesan server bila ditolak. */
    suspend fun changeDisplayName(n: String) {
        val r = Supa.rpc("nn_set_display_name", buildJsonObject { put("p_name", n.trim()) }) as? JsonObject
        if ((r?.get("ok") as? JsonPrimitive)?.contentOrNull != "true") throw ApiError((r?.get("error") as? JsonPrimitive)?.contentOrNull ?: "Gagal mengganti nama tampilan.")
        Account.saveNnName((r["name"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull)
    }
}
