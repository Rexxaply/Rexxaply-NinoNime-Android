package com.ninonime.desktop.account

import com.ninonime.app.data.Account
import com.ninonime.app.data.ApiError
import com.ninonime.app.data.BannerRules
import com.ninonime.app.data.Supa
import com.ninonime.app.data.bool
import com.ninonime.app.data.firstObj
import com.ninonime.app.data.obj
import com.ninonime.app.data.str
import java.io.File
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.jetbrains.skia.Color
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface

/** Foto, nama tampilan, dan username; aturan dan penyimpanannya sama dengan ProfilEdit di HP. */
object ProfileEdit {
    private const val MAX = 30L * 1024 * 1024
    private const val SIDE = 256

    /** Dipotong persegi dari tengah dan dikecilkan ke 256 px, sama dengan di HP. */
    internal fun square(b: ByteArray): ByteArray = runCatching {
        Image.makeFromEncoded(b).use { img ->
            val s = min(img.width, img.height).toFloat(); val to = min(SIDE, s.toInt())
            Surface.makeRasterN32Premul(to, to).use { out ->
                out.canvas.clear(Color.makeRGB(20, 27, 39))
                out.canvas.drawImageRect(img, Rect.makeXYWH((img.width - s) / 2, (img.height - s) / 2, s, s), Rect.makeWH(to.toFloat(), to.toFloat()), FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR), null, true)
                out.makeImageSnapshot().use { it.encodeToData(EncodedImageFormat.JPEG, 72)!!.bytes }
            }
        }
    }.getOrElse { throw ApiError("Fotonya tidak bisa dibaca. Coba JPG, PNG, WebP, atau GIF.") }

    suspend fun photo(f: File) {
        val uid = Supa.session?.userId ?: throw ApiError("Masuk dulu.")
        if (f.length() > MAX) throw ApiError("Fotonya terlalu besar, paling besar 30 MB.")
        val raw = withContext(Dispatchers.IO) { f.readBytes() }; val gif = Upload.isGif(raw)
        if (gif && raw.size > BannerRules.AVATAR_GIF_MAX) throw Upload.tooBig("GIF avatar", raw.size.toLong(), BannerRules.AVATAR_GIF_MAX.toLong())
        // GIF dipakai apa adanya supaya tetap bergerak; lainnya jadi JPEG persegi
        val jpg = if (gif) null else withContext(Dispatchers.IO) { square(raw) }
        val old = current(uid); val path = if (jpg == null) Upload.gif(raw, "avatar") else "$uid/${System.currentTimeMillis()}.jpg"
        if (jpg != null) Supa.storagePut("avatars", path, jpg, "image/jpeg")
        try { Supa.patch("profiles?id=eq.$uid", buildJsonObject { put("avatar_path", path) }) } catch (e: Exception) { drop(path); throw e }
        if (old != path) drop(old)
        Account.refreshProfile()
    }
    suspend fun removePhoto() {
        val uid = Supa.session?.userId ?: return
        val old = current(uid)
        Supa.patch("profiles?id=eq.$uid", buildJsonObject { put("avatar_path", JsonPrimitive(null as String?)) })
        drop(old); Account.refreshProfile()
    }
    private suspend fun current(uid: String) = Supa.rest("profiles?id=eq.$uid&select=avatar_path").firstObj()?.str("avatar_path")
    private suspend fun drop(path: String?) { if (path.isNullOrBlank()) return; if (path.startsWith("https://")) Upload.remove(path) else runCatching { Supa.storageRemove("avatars", path) } }

    suspend fun username(u: String) {
        if (!Account.USER_RE.matches(u)) throw ApiError("Format username belum sesuai.")
        val r = Supa.rpc("nn_change_username", buildJsonObject { put("p_username", u) }).obj()
        if (r?.bool("ok") != true) throw ApiError(r?.str("error") ?: "Username belum bisa diganti.")
        Account.saveUsername(r.str("username") ?: u)
    }
    suspend fun displayName(n: String) {
        if (n.length == 1) throw ApiError("Nama tampilan paling sedikit 2 karakter.")
        val r = Supa.rpc("nn_set_display_name", buildJsonObject { put("p_name", n) }).obj()
        if (r?.bool("ok") != true) throw ApiError(r?.str("error") ?: "Nama tampilan belum bisa disimpan.")
        Account.saveNnName(r.str("name"))
    }
}
