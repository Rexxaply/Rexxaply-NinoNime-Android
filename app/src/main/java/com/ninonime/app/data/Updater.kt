package com.ninonime.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject

/** Info APK terbaru dari rilis GitHub (repo publik): tag apk-dev untuk NinoNime Dev, apk-terbaru untuk NinoNime. */
data class UpdateInfo(
    val version: String, val kind: String, val notes: List<String>,
    /** Halaman unduhan untuk browser (cadangan). */
    val url: String,
    /** Berkas APK untuk dipasang langsung dari aplikasi ([AppUpdate]); [sha256] kosong = rilis lama, hanya bisa lewat [url]. */
    val apk: String = "", val sha256: String = "", val size: Long = 0,
    /** Tambalan dari versi-versi sebelumnya; kuncinya SHA-256 APK yang sedang terpasang. */
    val patches: Map<String, UpdatePatch> = emptyMap(),
)

/** Tambalan kecil (lihat [BinaryPatch]) di rilis yang sama dengan APK-nya. */
data class UpdatePatch(val url: String, val sha256: String, val size: Long)

object Updater {
    private const val REPO = "Rexxaply/Rexxaply-NinoNime-Android"
    private val tag = if (BuildConfig.DEV) "apk-dev" else "apk-terbaru"
    private val file = if (BuildConfig.DEV) "ninonime-dev.apk" else "ninonime.apk"

    /** Pembaruan yang sedang ditawarkan (null = tidak ada / sudah ditutup). Dibaca layar lewat state Compose. */
    var offer by mutableStateOf<UpdateInfo?>(null)
        private set

    /** Rilis terbaru yang lebih baru dari aplikasi ini (tetap terisi walau banner ditutup); dipakai badge "Tentang aplikasi". */
    var latest by mutableStateOf<UpdateInfo?>(null)
        private set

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

    private fun kindOf(from: String, to: String): String {
        if (BuildConfig.DEV) return "Build baru"
        val x = nums(from); val y = nums(to)
        return if (y.getOrElse(0) { 0 } != x.getOrElse(0) { 0 }) "Pembaruan besar" else if (y.getOrElse(1) { 0 } != x.getOrElse(1) { 0 }) "Fitur baru" else "Perbaikan"
    }

    /** Animasi pembuka sudah selesai? Pemberitahuan (spanduk pembaruan & "Yang baru") baru boleh tampil setelah itu. Diisi dari App(). */
    var ready by mutableStateOf(false)

    /** Catatan versi yang baru saja terpasang (null = tidak ada / sudah ditutup). Tampil sekali setelah aplikasi diperbarui. */
    var whatsNew by mutableStateOf<UpdateInfo?>(null)
        private set
    private var whatsNewChecked = false

    /** Sekali per proses: bila versi terpasang berbeda dari yang terakhir dibuka, ambil catatan rilisnya untuk ditampilkan. */
    fun checkWhatsNew() {
        if (whatsNewChecked) return
        whatsNewChecked = true
        val p = Supa.prefs(); val cur = BuildConfig.VERSION_NAME
        val seen = p.getString("seen_version", null)
        if (seen == cur) return
        if (seen == null) { p.edit().putString("seen_version", cur).apply(); return }         // pemasangan pertama: tidak ada yang "baru"
        scope.launch {
            val info = runCatching { withContext(Dispatchers.IO) { fetch() } }.getOrNull() ?: run { whatsNewChecked = false; return@launch }   // gagal jaringan: coba lagi nanti
            p.edit().putString("seen_version", cur).apply()
            if (info.version == cur && info.notes.isNotEmpty()) whatsNew = info
        }
    }
    fun closeWhatsNew() { whatsNew = null }

    private var last = 0L
    private var later = ""   // versi yang ditutup dengan "Nanti" (tidak ditawarkan lagi sampai aplikasi dimulai ulang)

    private fun get(url: String): String? = Supa.http.newCall(Request.Builder().url(url).header("Accept", "application/vnd.github+json").build())
        .execute().use { r -> if (r.isSuccessful) r.body?.string() else null }

    private fun patchesOf(o: JSONObject?, base: String): Map<String, UpdatePatch> = if (o == null) emptyMap() else o.keys().asSequence().mapNotNull { key ->
        val p = o.optJSONObject(key) ?: return@mapNotNull null
        val name = p.optString("file"); val sha = UpdateFile.validSha(p.optString("sha256")); val size = p.optLong("size")
        if (UpdateFile.validSha(key).isEmpty() || !Regex("tambalan-\\d+\\.bin").matches(name) || sha.isEmpty() || size <= 0) null else key to UpdatePatch("$base/$name", sha, size)
    }.toMap()

    /** Info rilis terbaru. Utama: update.json di rilis (tautan unduhan, tanpa batas API); cadangan: API GitHub. */
    private fun fetch(): UpdateInfo? {
        // "Perbarui" memasang langsung dari aplikasi (AppUpdate). Cadangannya lewat browser: versi utama membuka halaman rapi
        // ninokuu.id/ninonime/update, versi dev langsung ke berkas APK dev di GitHub.
        val apk = "https://github.com/$REPO/releases/download/$tag/$file"
        val page = if (BuildConfig.DEV) apk else "${OwnDomain.SITE}/ninonime/update/"
        runCatching {
            val o = JSONObject(get("https://github.com/$REPO/releases/download/$tag/update.json") ?: return@runCatching)
            val ver = o.optString("version").takeIf { it.isNotEmpty() } ?: return@runCatching
            val arr = o.optJSONArray("notes")
            val notes = (0 until (arr?.length() ?: 0)).map { arr!!.getString(it).trim() }.filter { it.isNotEmpty() }.take(10)
            return UpdateInfo(ver, kindOf(BuildConfig.VERSION_NAME, ver), notes, page, apk, UpdateFile.validSha(o.optString("sha256")), o.optLong("size"), patchesOf(o.optJSONObject("patches"), apk.substringBeforeLast('/')))
        }
        val o = JSONObject(get("https://api.github.com/repos/$REPO/releases/tags/$tag") ?: return null)
        val ver = Regex("""v(\d+(?:\.\d+)+(?:-[A-Za-z]+)?)""").find(o.optString("name"))?.groupValues?.get(1) ?: return null
        // catatan rilis: "v0.2.11-dev: <pesan commit>" → baris tanpa awalan versi (sama seperti versi web)
        val notes = o.optString("body").lines().map {
            it.trim().replace(Regex("""^(Dev )?v[\d.]+(-dev)?( dari cabang dev)?:\s*""", RegexOption.IGNORE_CASE), "").replace(Regex("""^[-•*]\s*"""), "")
        }.filter { it.isNotEmpty() && !it.startsWith("Co-Authored-By", true) && !it.startsWith("Claude-Session", true) }.take(10)
        return UpdateInfo(ver, kindOf(BuildConfig.VERSION_NAME, ver), notes, page)
    }

    /**
     * Periksa rilis: otomatis (dibuka, kembali dari latar belakang, tiap 15 menit; paling sering tiap 5 menit) atau manual
     * lewat tombol di Akun (selalu memeriksa; mengembalikan pesan untuk ditampilkan). Gagal jaringan → diam saja.
     */
    suspend fun check(manual: Boolean = false): String? {
        if (!manual && (offer != null || System.currentTimeMillis() - last < 5 * 60_000L)) return null
        last = System.currentTimeMillis()
        val info = runCatching { withContext(Dispatchers.IO) { fetch() } }.getOrNull()
            ?: return if (manual) "Tidak bisa memeriksa pembaruan. Periksa koneksi internet." else null
        if (!newer(info.version, BuildConfig.VERSION_NAME)) { latest = null; return if (manual) "Kamu sudah memakai versi terbaru (${BuildConfig.VERSION_NAME})." else null }
        latest = info
        if (manual) return "Pembaruan ${info.version} tersedia."
        if (later == info.version) return null
        offer = info
        return null
    }

    /** Ambil keterangan rilis terbaru yang bisa dipasang langsung, lalu tawarkan yang itu. null = tidak ada atau tidak terjangkau. */
    internal suspend fun refetch(): UpdateInfo? {
        val i = runCatching { withContext(Dispatchers.IO) { fetch() } }.getOrNull()?.takeIf { it.sha256.isNotEmpty() && newer(it.version, BuildConfig.VERSION_NAME) } ?: return null
        latest = i
        if (offer != null) offer = i
        return i
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    /** Dipanggil saat aplikasi kembali ke depan. */
    fun onForeground() { scope.launch { check() } }

    /** Pembaruan diminta sendiri lewat ketukan notifikasi: penawarannya langsung tampil, tidak menunggu unduhan diam-diam selesai. */
    var asked by mutableStateOf(false)
        private set

    /** Dari ketukan notifikasi "versi baru tersedia". Sudah versi terbaru / tidak ada internet → cukup diberi tahu. */
    fun ask() {
        asked = true
        scope.launch {
            val msg = check(manual = true)
            val u = latest
            if (u != null) offer = u else { asked = false; if (msg != null) com.ninonime.app.ui.common.NnToast.show(msg) }
        }
    }

    /** Penawaran dari notifikasi sudah dijawab dengan memasang; bila dibatalkan, penawarannya kembali ke bilah Beranda. */
    internal fun answered() { asked = false }

    /** "Nanti": tutup sampai aplikasi dibuka lagi (seperti versi web: tiap versi diumumkan sekali per sesi). */
    fun dismiss() { later = offer?.version ?: later; offer = null; asked = false }
}
