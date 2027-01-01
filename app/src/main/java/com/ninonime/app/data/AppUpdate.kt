package com.ninonime.app.data

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.pm.PackageInfoCompat
import com.ninonime.app.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Pembaruan langsung dari dalam aplikasi: APK diunduh diam-diam lewat WiFi, lalu sekali ketuk terpasang. Android 12+ tidak menanyakan
 * apa-apa lagi (aplikasi memperbarui dirinya sendiri); Android lama atau sebagian merek menampilkan satu konfirmasi sistem.
 * APK dengan tanda tangan lain selalu ditolak Android. Yang diunduh cukup tambalannya bila rilisnya punya tambalan untuk versi yang terpasang;
 * selain itu APK penuh.
 */
object AppUpdate {
    enum class Stage { DOWNLOAD, PERMISSION, INSTALL, CONFIRM, ERROR }
    private class Problem(message: String) : Exception(message)

    /** Layar pembaruan sedang tampil untuk versi ini (null = tertutup). */
    var target by mutableStateOf<UpdateInfo?>(null); private set
    var stage by mutableStateOf(Stage.DOWNLOAD); private set
    var bytes by mutableLongStateOf(0L); private set
    var message by mutableStateOf(""); private set

    /** Versi yang berkasnya sudah siap / yang harus ditanyakan dulu (data seluler, atau unduhan diam-diam gagal). */
    private var readyFor by mutableStateOf("")
    private var askFor by mutableStateOf("")
    /** Unduhannya dibatalkan sendiri: tidak diulang diam-diam, menunggu "Pasang" ditekan lagi. */
    private var stopped = ""

    /** Tambalan untuk APK yang terpasang ini, per versi tujuan; null = harus mengunduh penuh. */
    private var small by mutableStateOf<Pair<String, UpdatePatch?>?>(null)
    /** Banyaknya yang harus diunduh untuk [u]. */
    fun load(u: UpdateInfo): Long = small?.takeIf { it.first == u.version }?.second?.size ?: u.size
    /** SHA-256 APK yang sedang terpasang; dihitung sekali. */
    private var mine = ""

    private lateinit var app: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val lock = Mutex()
    private var prep: Job? = null
    private var run: Job? = null
    /** Sesi pemasangan yang sedang berjalan; jawaban sesi lama yang dibatalkan harus diabaikan. */
    @Volatile private var session = -1
    private val http by lazy { Supa.http.newBuilder().readTimeout(60, TimeUnit.SECONDS).build() }

    fun attach(ctx: Context) { if (!::app.isInitialized) app = ctx.applicationContext }
    /** Aplikasi sudah dibuka: pemberitahuan "berhasil diperbarui" dan "versi baru tersedia" tidak perlu tertinggal. */
    fun opened(ctx: Context) { attach(ctx); runCatching { NotificationManagerCompat.from(app).run { cancel(DONE_ID); cancel(Push.UPDATE_ID) } } }
    /** Setelah terpasang akan muncul pemberitahuan yang tinggal diketuk? (butuh izin notifikasi) */
    fun willNotify(): Boolean = Push.canPost(app) && NotificationManagerCompat.from(app).areNotificationsEnabled()
    private fun dir() = File(app.cacheDir, "update")
    private fun metered() = (app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager)?.isActiveNetworkMetered != false

    fun ready(u: UpdateInfo) = readyFor == u.version
    /** Sudah waktunya menawarkan versi ini? Di WiFi menunggu unduhan diam-diam selesai dulu. */
    fun canOffer(u: UpdateInfo) = ready(u) || askFor == u.version || u.sha256.isEmpty()

    /** Unduh diam-diam lewat WiFi. Aman dipanggil berulang. */
    fun prepare(u: UpdateInfo) {
        if (u.sha256.isEmpty() || ready(u) || prep?.isActive == true || target != null || stopped == u.version || askFor == u.version && metered()) return
        prep = scope.launch {
            if (metered()) { runCatching { pick(u) }; askFor = u.version; return@launch }
            try { ensure(u) } catch (e: CancellationException) { throw e } catch (e: Exception) { askFor = u.version }
        }
    }

    /** Tombol "Pasang" atau "Perbarui". */
    fun start(u: UpdateInfo) {
        if (stage == Stage.INSTALL && target != null) return
        target = u; stage = Stage.DOWNLOAD; message = ""; bytes = 0
        run?.cancel()
        run = scope.launch {
            try {
                if (u.sha256.isEmpty()) throw Problem("Versi ini hanya bisa diunduh lewat browser.")
                // penawarannya bisa sudah lama tampil sementara rilis baru menyusul: pastikan yang terbaru dulu, supaya tidak mengunduh dua kali
                val now = if (ready(u) || prep?.isActive == true) u else Updater.refetch() ?: u
                ensureActive()
                target = now
                val (info, file) = ensure(now)
                target = info
                delay(900)      // logo sempat terisi penuh walau berkasnya sudah siap
                install(file)
            } catch (e: CancellationException) { throw e } catch (e: Problem) { fail(e.message.orEmpty()) } catch (e: StaleUpdate) {
                fail("Versi yang lebih baru sedang diterbitkan. Coba lagi beberapa menit lagi.")
            } catch (e: IOException) {
                fail(if (dir().usableSpace < 200_000_000L) "Penyimpanan HP hampir penuh. Kosongkan sedikit, lalu coba lagi." else "Unduhan terputus. Periksa internet, lalu coba lagi.")
            } catch (e: Exception) { fail("Pembaruan gagal dipasang. Coba lagi, atau unduh lewat browser.") }
        }
    }

    fun retry() { target?.let(::start) }
    /** Batal: penawarannya tetap ada di Beranda sampai "Nanti" atau terpasang. */
    fun close() {
        if (stage == Stage.INSTALL) return
        run?.cancel()
        target?.version?.let { stopped = it; askFor = it }
        target = null; Updater.answered()
    }
    private fun fail(m: String) { stage = Stage.ERROR; message = m }

    private suspend fun ensure(first: UpdateInfo): Pair<UpdateInfo, File> = lock.withLock {
        var u = first
        var file = runCatching { download(u, false) }
        if (file.exceptionOrNull() is StaleUpdate) {      // rilis baru sudah menggantikan berkasnya: ambil keterangan terbaru sekali lagi
            u = Updater.refetch() ?: u
            file = runCatching { download(u, true) }
        }
        val f = file.getOrThrow()
        readyFor = u.version
        u to f
    }

    private suspend fun pick(u: UpdateInfo): UpdatePatch? = withContext(Dispatchers.IO) {
        if (u.patches.isEmpty()) return@withContext null
        if (mine.isEmpty()) mine = UpdateFile.hash(File(app.applicationInfo.sourceDir)) { ensureActive() }
        u.patches[mine]
    }.also { small = u.version to it }

    /** Tambalan dulu, lalu APK penuh. [again] = keterangan rilisnya baru saja diambil ulang, jadi tambalan yang tetap gagal dilewati. */
    private suspend fun download(u: UpdateInfo, again: Boolean): File {
        val p = runCatching { pick(u) }.onFailure { if (it is CancellationException) throw it }.getOrNull() ?: return whole(u)
        withContext(Dispatchers.IO) { UpdateFile.have(dir(), u.version, u.sha256) { ensureActive() } }?.let { bytes = it.length(); return it }
        return try { patched(u, p) } catch (e: BinaryPatch.Broken) { whole(u) } catch (e: StaleUpdate) { if (again) whole(u) else throw e }
    }

    private suspend fun patched(u: UpdateInfo, p: UpdatePatch): File = withContext(Dispatchers.IO) {
        val room = File(dir(), "tambalan")
        val f = UpdateFile.save(room, u.version, p.sha256, p.size, alive = { ensureActive() }, progress = { bytes = it }) { get(p.url, it) }
        // pemindaian penuh atas hasilnya ada di build: APK yang tidak persis sama tidak pernah dipasang
        try { UpdateFile.build(dir(), u.version, u.sha256, { ensureActive() }) { BinaryPatch.apply(File(app.applicationInfo.sourceDir), f, it, { ensureActive() }) } } finally { room.deleteRecursively() }
    }

    private suspend fun whole(u: UpdateInfo): File {
        small = u.version to null; bytes = 0
        return withContext(Dispatchers.IO) { UpdateFile.save(dir(), u.version, u.sha256, u.size, alive = { ensureActive() }, progress = { bytes = it }) { get(u.apk, it) } }
    }

    private fun get(url: String, from: Long): UpdateFile.Body {
        val r = http.newCall(Request.Builder().url(url).apply { if (from > 0) header("Range", "bytes=$from-") }.build()).execute()
        if (r.code == 404) { r.close(); throw StaleUpdate() }        // rilisnya sudah digantikan yang lebih baru
        return UpdateFile.Body(r.code, r.body?.byteStream() ?: throw IOException("kosong"), r.body?.contentLength() ?: -1L)
    }

    fun canInstall(): Boolean = app.packageManager.canRequestPackageInstalls()
    fun permissionIntent(): Intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private suspend fun install(file: File) {
        if (!canInstall()) { stage = Stage.PERMISSION; return }
        stage = Stage.INSTALL
        withContext(Dispatchers.IO) {
            val pm = app.packageManager
            val info = pm.getPackageArchiveInfo(file.path, 0)
            val mine = PackageInfoCompat.getLongVersionCode(pm.getPackageInfo(app.packageName, 0))
            if (info == null || info.packageName != app.packageName || PackageInfoCompat.getLongVersionCode(info) <= mine) throw Problem("Berkas pembaruan ini bukan untuk aplikasi ini.")
            val pi = pm.packageInstaller
            pi.mySessions.forEach { s -> runCatching { pi.abandonSession(s.sessionId) } }
            val id = pi.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(app.packageName); setSize(file.length())
                if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            })
            session = id
            try {
                pi.openSession(id).use { s ->
                    s.openWrite("base.apk", 0, file.length()).use { out -> file.inputStream().use { it.copyTo(out, 256 * 1024) }; s.fsync(out) }
                    Supa.prefs().edit().putBoolean(PENDING, true).commit()      // commit: proses ini segera dimatikan Android
                    // harus MUTABLE: Android menambahkan hasil pemasangan ke intent ini (tujuannya eksplisit, penerimanya tidak diekspor)
                    val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                    s.commit(PendingIntent.getBroadcast(app, id, Intent(app, UpdateReceiver::class.java), flags).intentSender)
                }
            } catch (e: Exception) { runCatching { pi.abandonSession(id) }; throw e }
        }
        delay(90_000)
        if (stage == Stage.INSTALL) fail("Pemasangan terlalu lama. Coba lagi.")
    }

    internal const val PENDING = "update_pending"
    private const val DONE_ID = 7_310_001

    /** Jawaban Android atas pemasangan. Berhasil = proses ini sudah dimatikan, jadi yang sampai ke sini hanya konfirmasi atau galat. */
    internal fun result(ctx: Context, i: Intent) {
        if (target == null || i.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1) != session) return
        when (val status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_SUCCESS -> Unit
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val ask: Intent? = if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java) else i.getParcelableExtra(Intent.EXTRA_INTENT)
                run?.cancel()
                stage = Stage.CONFIRM
                if (ask == null || runCatching { ctx.startActivity(ask.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isFailure) fail("Layar pemasangan Android tidak bisa dibuka.")
            }
            else -> {
                run?.cancel()
                Supa.prefs().edit().remove(PENDING).apply()
                fail(when (status) {
                    PackageInstaller.STATUS_FAILURE_ABORTED -> "Pemasangan dibatalkan."
                    PackageInstaller.STATUS_FAILURE_STORAGE -> "Penyimpanan HP penuh. Kosongkan sedikit, lalu coba lagi."
                    PackageInstaller.STATUS_FAILURE_BLOCKED -> "HP ini memblokir pemasangan. Coba unduh lewat browser."
                    PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "Versi ini tidak bisa menimpa aplikasi yang terpasang."
                    else -> "Android menolak pembaruan ini. Coba lagi, atau unduh lewat browser."
                })
            }
        }
    }

    /** Dipanggil oleh versi BARU tepat setelah terpasang. Android melarang aplikasi membuka dirinya sendiri, jadi diberi notifikasi. */
    internal fun replaced(ctx: Context) {
        runCatching { File(ctx.cacheDir, "update").deleteRecursively() }
        val p = Supa.prefs()
        if (!p.getBoolean(PENDING, false)) return
        p.edit().remove(PENDING).commit()
        Push.show(ctx, "Aplikasi berhasil diperbarui", "Ketuk untuk memuat ulang NinoNime · versi ${BuildConfig.VERSION_NAME}", 0, "", notifyId = DONE_ID)
    }
}

/** Hasil pemasangan dari Android, dan tanda bahwa aplikasi ini baru saja diganti versinya. */
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        val app = ctx.applicationContext
        Supa.init(app)
        if (i.action == Intent.ACTION_MY_PACKAGE_REPLACED) { AppUpdate.replaced(app); AppIcons.load(); AppMood.load(); AppMood.check(app) } else { AppUpdate.attach(app); AppUpdate.result(app, i) }
    }
}
