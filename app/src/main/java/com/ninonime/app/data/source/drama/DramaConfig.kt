package com.ninonime.app.data.source.drama

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Konfigurasi terpusat kategori DRAMA (seri non-anime & film). Untuk memasang sumber nyata cukup mengubah file di folder ini:
 *  1. isi [BASE_URL] (mis. "https://contoh.tld", tanpa garis miring di akhir; ganti di sini bila domain berubah),
 *  2. isi fungsi TODO di [DramaFetch] dan [DramaParse].
 * Selama [BASE_URL] kosong, [DramaSource] memakai data contoh ([DramaMock]) sehingga seluruh UI bisa dicoba tanpa jaringan.
 *
 * PENTING sebelum merge ke `main` (build global): gerbang "Coming Soon" di bawah ([RELEASED] = false) SENGAJA dipasang. Di `main`,
 * Drama & Film hanya tampil sebagai teaser (Beranda, Cari) dan semua rute/Detail/Pemutar Drama diblokir, walau [BASE_URL] sudah terisi.
 * Ubah [RELEASED] menjadi true hanya setelah sumber nyata siap dirilis ke pengguna global. Build `dev` selalu terbuka penuh.
 */
object DramaConfig {
    /** Alamat dasar sumber drama, tanpa garis miring akhir. Kosong = mode contoh (mock). */
    const val DEFAULT_BASE_URL = "https://z3.idlixku.com"

    /** Alamat dasar yang berlaku: kunci `idlix_base_url` dari Remote Config bila valid, selain itu [DEFAULT_BASE_URL]. */
    val BASE_URL: String get() = com.ninonime.app.data.config.RemoteConfig.getUrl("idlix_base_url", DEFAULT_BASE_URL)

    /**
     * Domain cadangan yang tetap dan menjawab 301 ke mirror yang sedang aktif (`idlixian.com` / `idlix.com`).
     * [currentBase] mengikuti hasil redirect-nya paling banyak sekali per 30 menit, jadi tautan lama (slug) tetap jalan
     * walau situs berpindah domain. Bila tak satu pun menjawab, alamat terakhir tetap dipakai.
     */
    private val BACKUP_HOSTS = listOf("idlixian.com", "idlix.com")
    private const val BASE_CHECK_MS = 30 * 60 * 1000L
    private val probeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val probing = AtomicBoolean(false)
    @Volatile private var baseCheckedAt = 0L

    @Volatile private var lastConfigured = DEFAULT_BASE_URL
    @Volatile private var current = DEFAULT_BASE_URL

    /**
     * Alamat dasar yang sedang dipakai (hasil [ensureBase]); sama dengan [BASE_URL] sebelum pemeriksaan pertama.
     * Bila Remote Config mengganti alamatnya, nilai ini langsung ikut dan deteksi alihan diulang.
     */
    val currentBase: String
        get() {
            val cfg = BASE_URL
            if (cfg != lastConfigured) { lastConfigured = cfg; current = cfg; baseCheckedAt = 0L }
            return current
        }

    /** true bila `idlix_base_url` diisi eksplisit di Remote Config: domain itu dipakai apa adanya tanpa deteksi alihan. */
    private val pinnedByConfig: Boolean get() = com.ninonime.app.data.config.RemoteConfig.hasUrl("idlix_base_url")

    /**
     * Alamat yang dipakai SEKARANG. Pemeriksaan redirect [BACKUP_HOSTS] (cache 30 menit) berjalan di latar belakang dan tidak pernah
     * menahan pemanggil: permintaan memakai [currentBase] yang ada, dan begitu probe selesai [currentBase] langsung ikut. Sebelumnya
     * probe (maks. 5 detik) memblokir SEMUA permintaan pertama setelah aplikasi dibuka. Domain yang dipaku Remote Config tak diprobe.
     */
    suspend fun ensureBase(): String {
        if (BASE_URL.isBlank()) return BASE_URL
        currentBase    // sinkronkan dengan Remote Config lebih dulu
        if (pinnedByConfig) return currentBase
        if (System.currentTimeMillis() - baseCheckedAt < BASE_CHECK_MS) return currentBase
        if (probing.compareAndSet(false, true)) {
            baseCheckedAt = System.currentTimeMillis()
            probeScope.launch {
                try {
                    withTimeoutOrNull(5_000) {
                        for (host in BACKUP_HOSTS) {
                            val target = redirectTarget(host) ?: continue
                            current = target
                            break
                        }
                    }
                } finally {
                    probing.set(false)
                }
            }
        }
        return currentBase
    }

    /**
     * `https://host` tujuan redirect [host] (lolos [com.ninonime.app.data.config.RemoteUrl.normalize]), atau null bila tidak menjawab 301 ke mirror (bukan ke domain cadangan itu sendiri).
     * Dibatasi 5 detik: probe domain cadangan pernah menggantung sampai batas 60 detik klien bersama dan menahan pemutar.
     */
    private suspend fun redirectTarget(host: String): String? = withTimeoutOrNull(5_000) {
        val location = com.ninonime.app.data.source.SourceHttp.location("https://$host/") ?: return@withTimeoutOrNull null
        val uri = runCatching { java.net.URI(location) }.getOrNull() ?: return@withTimeoutOrNull null
        val target = uri.host?.lowercase() ?: return@withTimeoutOrNull null
        if (BACKUP_HOSTS.any { target == it || target.endsWith(".$it") }) return@withTimeoutOrNull null
        // validasi sama dengan Remote Config: wajib https, host nama domain (bukan IP), tanpa port lain
        if (!uri.scheme.equals("https", true)) return@withTimeoutOrNull null
        com.ninonime.app.data.config.RemoteUrl.normalize("https://$target")
    }

    /** Awal rentang id judul: `stableId(ID_OFFSET, slug)` jatuh di [800_000_000, 1_000_000_000) dan tidak bertabrakan dengan sumber lain. */
    const val ID_OFFSET = com.ninonime.app.data.source.SourceRanges.DRAMA

    /** Jumlah judul per halaman pada data contoh. */
    const val MOCK_PAGE = 6

    /** Gerbang rilis global. false = di build selain DEV, Drama & Film hanya "Coming Soon". true sejak v1.3.0. */
    const val RELEASED = true

    /** Drama terbuka penuh (Hub, Detail, Pemutar, Cari): build DEV atau sudah [RELEASED]. */
    val open: Boolean get() = DramaGate.open(com.ninonime.app.BuildConfig.DEV, RELEASED)

    /** Drama hanya tampil sebagai teaser "Coming Soon" (kebalikan [open]). */
    val teaser: Boolean get() = !open

    /** true bila sumber nyata sudah dipasang (otomatis mengikuti [BASE_URL]). */
    val live: Boolean get() = BASE_URL.isNotBlank()
}
