package com.ninonime.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject

/** Info APK terbaru dari rilis GitHub (repo publik): tag apk-dev untuk NinoNime Dev, apk-terbaru untuk NinoNime. */
data class UpdateInfo(val version: String, val note: String, val url: String)

object Updater {
    private const val REPO = "Rexxaply/Rexxaply-NinoNime-Android"
    private val tag = if (BuildConfig.DEV) "apk-dev" else "apk-terbaru"
    private val file = if (BuildConfig.DEV) "ninonime-dev.apk" else "ninonime.apk"
    private const val KEY_SKIP = "update_skip"

    /** Pembaruan yang sedang ditawarkan (null = tidak ada / sudah ditutup). Dibaca layar lewat state Compose. */
    var offer by mutableStateOf<UpdateInfo?>(null)
        private set
    private var checked = false

    private fun nums(v: String) = Regex("""\d+""").findAll(v.substringBefore('-')).map { it.value.toInt() }.toList()
    /** true bila a lebih baru dari b (bandingkan angka versi; akhiran -dev diabaikan). */
    fun newer(a: String, b: String): Boolean {
        val x = nums(a); val y = nums(b)
        for (i in 0 until maxOf(x.size, y.size)) {
            val p = x.getOrElse(i) { 0 }; val q = y.getOrElse(i) { 0 }
            if (p != q) return p > q
        }
        return false
    }

    /** Cek sekali tiap aplikasi dibuka. Gagal jaringan / belum ada rilis → diam saja. */
    suspend fun check(manual: Boolean = false): String? {
        if (checked && !manual) return null
        checked = true
        val info = runCatching {
            withContext(Dispatchers.IO) {
                val req = Request.Builder().url("https://api.github.com/repos/$REPO/releases/tags/$tag")
                    .header("Accept", "application/vnd.github+json").build()
                Supa.http.newCall(req).execute().use { r ->
                    if (!r.isSuccessful) return@withContext null
                    val o = JSONObject(r.body?.string() ?: return@withContext null)
                    val name = o.optString("name")
                    val ver = Regex("""v(\d+(?:\.\d+)+(?:-[A-Za-z]+)?)""").find(name)?.groupValues?.get(1) ?: return@withContext null
                    val note = o.optString("body").substringAfter(": ", "").trim().take(160)
                    UpdateInfo(ver, note, "https://github.com/$REPO/releases/download/$tag/$file")
                }
            }
        }.getOrNull() ?: return if (manual) "Tidak bisa memeriksa pembaruan. Coba lagi nanti." else null
        if (!newer(info.version, BuildConfig.VERSION_NAME)) return if (manual) "Kamu sudah memakai versi terbaru (${BuildConfig.VERSION_NAME})." else null
        // pemeriksaan manual tetap menawarkan versi yang pernah dilewati
        if (!manual && Supa.prefs().getString(KEY_SKIP, null) == info.version) return null
        offer = info
        return null
    }

    fun dismiss(skipThisVersion: Boolean) {
        val o = offer ?: return
        if (skipThisVersion) Supa.prefs().edit().putString(KEY_SKIP, o.version).apply()
        offer = null
    }
}
