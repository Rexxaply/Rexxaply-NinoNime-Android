package com.ninonime.desktop.account

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.ninonime.app.data.ApiError
import com.ninonime.app.data.ProfileThemeMath
import com.ninonime.app.data.Supa
import com.ninonime.app.data.bool
import com.ninonime.app.data.obj
import com.ninonime.app.data.str
import java.io.File
import java.net.URLDecoder
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface

/** Tontonan terakhir yang tampil di profil. */
data class LastWatch(val title: String, val cover: String, val episode: Int)

/** Bagian profil yang dilihat orang lain, di luar nama, foto, dan level. */
data class ProfileInfo(
    val bio: String = "", val banner: String = "", val primary: String? = null, val accent: String? = null, val historyPublic: Boolean = true,
    val verified: Boolean = false, val joined: String = "", val streak: Int? = null, val last: LastWatch? = null,
)

/** Warna kartu profil dari dua warna pilihan, dihitung dengan aturan yang sama seperti di HP supaya tulisannya selalu terbaca. */
class ProfileColors private constructor(val top: Color, val bottom: Color, val accent: Color) {
    val brush get() = Brush.verticalGradient(listOf(top, bottom))
    companion object {
        val PRESETS = listOf("#E0242B", "#F2B33D", "#FF8A3D", "#34D399", "#06B6D4", "#38BDF8", "#6366F1", "#A78BFA", "#EC4899", "#94A3B8")
        private fun color(rgb: Int) = Color(0xFF000000.toInt() or rgb)
        fun parse(hex: String): Color? = ProfileThemeMath.parse(hex)?.let(::color)
        fun of(primary: String?, accent: String?): ProfileColors? {
            val p = ProfileThemeMath.parse(primary); val a = ProfileThemeMath.parse(accent)
            if (p == null && a == null) return null
            val main = p ?: 0x7E1D22; val tint = ProfileThemeMath.visibleOnDark(a ?: 0xF2B33D)
            return ProfileColors(color(ProfileThemeMath.surface(main, .70)), color(ProfileThemeMath.surface(ProfileThemeMath.mix(main, tint, .45), .55)), color(tint))
        }
    }
}

/** Halaman profil milik akun ini; tabel dan aturannya sama dengan Edit Profil di HP. */
object Profiles {
    const val BIO_MAX = 160
    private const val BANNER_W = 960
    private const val MAX = 15L * 1024 * 1024
    var me by mutableStateOf<ProfileInfo?>(null); internal set
    private var user: String? = null

    suspend fun load() {
        val uid = Supa.session?.userId ?: return
        if (user != uid) { me = null; user = uid }
        val o = call("nn_public_profile", "Profil belum bisa dimuat.") {}
        val last = (o["last"] as? JsonObject)?.let { LastWatch(it.str("title").orEmpty(), it.str("cover").orEmpty(), (it["episode"] as? JsonPrimitive)?.intOrNull ?: 0) }
        me = ProfileInfo(
            o.str("bio").orEmpty(), o.str("banner")?.takeIf { it.isNotBlank() }?.let { Supa.publicUrl("avatars", it) }.orEmpty(), o.str("primary_color"), o.str("accent_color"),
            (o["history_public"] as? JsonPrimitive)?.content != "false", o.bool("verified"), o.str("joined").orEmpty().take(10), (o["streak"] as? JsonPrimitive)?.intOrNull, last?.takeIf { it.title.isNotBlank() },
        )
    }

    private suspend fun call(fn: String, fail: String, args: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit): JsonObject {
        val r = Supa.rpc(fn, buildJsonObject(args)).obj()
        if (r == null || !r.bool("ok")) throw ApiError(r?.str("error") ?: fail)
        return r
    }

    suspend fun bio(text: String) { call("nn_set_bio", "Bio belum tersimpan.") { put("p_bio", text.trim()) }; me = me?.copy(bio = text.trim()) }
    suspend fun history(public: Boolean) { call("nn_set_history_public", "Pengaturan riwayat belum tersimpan.") { put("p_public", public) }; me = me?.copy(historyPublic = public) }
    /** Keduanya null = warna bawaan. */
    suspend fun colors(primary: String?, accent: String?) {
        call("nn_profile_theme_set", "Warna profil belum tersimpan.") { if (primary != null) put("p_primary", primary); if (accent != null) put("p_accent", accent) }
        me = me?.copy(primary = primary, accent = accent)
    }

    /** Dipotong 16:9 dari tengah, lebar paling besar 960 px, sama dengan di HP. */
    internal fun wide(b: ByteArray): ByteArray = runCatching {
        Image.makeFromEncoded(b).use { img ->
            val h = min(img.height.toFloat(), img.width * 9f / 16f); val w = min(img.width.toFloat(), h * 16f / 9f)
            val toW = min(BANNER_W, w.toInt()).coerceAtLeast(1); val toH = (toW * h / w).toInt().coerceAtLeast(1)
            Surface.makeRasterN32Premul(toW, toH).use { out ->
                out.canvas.clear(0xFF141B27.toInt())
                out.canvas.drawImageRect(img, Rect.makeXYWH((img.width - w) / 2, (img.height - h) / 2, w, h), Rect.makeWH(toW.toFloat(), toH.toFloat()), FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR), null, true)
                out.makeImageSnapshot().use { it.encodeToData(EncodedImageFormat.JPEG, 78)!!.bytes }
            }
        }
    }.getOrElse { throw ApiError("Gambarnya tidak bisa dibaca. Coba JPG, PNG, atau WebP.") }

    suspend fun banner(f: File) {
        val uid = Supa.session?.userId ?: throw ApiError("Masuk dulu.")
        if (f.length() > MAX) throw ApiError("Gambarnya terlalu besar, paling besar 15 MB.")
        val jpg = withContext(Dispatchers.IO) { wide(f.readBytes()) }
        val old = me?.banner.orEmpty(); val path = "$uid/banner_${System.currentTimeMillis()}.jpg"
        Supa.storagePut("avatars", path, jpg, "image/jpeg")
        try { call("nn_set_banner", "Banner belum tersimpan.") { put("p_path", path) } } catch (e: Exception) { runCatching { Supa.storageRemove("avatars", path) }; throw e }
        me = me?.copy(banner = Supa.publicUrl("avatars", path)); drop(uid, old)
    }
    suspend fun removeBanner() {
        val uid = Supa.session?.userId ?: return; val old = me?.banner.orEmpty()
        call("nn_set_banner", "Banner belum terhapus.") { put("p_path", JsonPrimitive(null as String?)) }
        me = me?.copy(banner = ""); drop(uid, old)
    }
    /** Banner GIF dari HP tersimpan di tempat lain dan dibiarkan. */
    private suspend fun drop(uid: String, url: String) {
        val path = url.substringAfter("/object/public/avatars/", "").takeIf { it.startsWith("$uid/banner_") } ?: return
        runCatching { Supa.storageRemove("avatars", URLDecoder.decode(path, "UTF-8")) }
    }
}
