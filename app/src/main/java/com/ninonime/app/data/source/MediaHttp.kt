package com.ninonime.app.data.source

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import com.ninonime.app.data.clip.ClipMath
import com.ninonime.app.data.source.drama.StreamSessions
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Satu-satunya jalur jaringan media untuk ExoPlayer: pemutar utama, pratinjau Clip, dan ekspor Clip (Transformer).
 * - Referer/Origin & header lain dari sumber ikut ke tiap permintaan.
 * - Cookie HANYA ditempel ke host yang sama dengan URL media (varian/segmen di CDN lain tidak menerima cookie situs).
 * - Token CDN Pentos ditempel/diperbarui lewat interceptor sesi [StreamSessions] (host + jalur dicocokkan).
 */
@androidx.annotation.OptIn(UnstableApi::class)
object MediaHttp {
    /**
     * Klien media: [SourceHttp.client] TANPA `callTimeout`. Batas 60 dtk milik klien sumber dihitung untuk SELURUH panggilan,
     * termasuk membaca badan balasan — unduhan MP4 lambat (Abyss 1080p ±450 KB/s) bisa terputus di tengah pemutaran dan
     * pemutar terlihat "muter terus". `readTimeout` 30 dtk tetap menjadi pengaman bila koneksi benar-benar mati.
     */
    private val mediaClient: OkHttpClient by lazy { SourceHttp.client.newBuilder().callTimeout(0, TimeUnit.SECONDS).build() }

    fun dataSourceFactory(url: String, headers: Map<String, String>): OkHttpDataSource.Factory {
        val reqHeaders = headers.filterKeys { !it.equals("User-Agent", true) && !it.equals("Cookie", true) }
        val cookie = headers.entries.firstOrNull { it.key.equals("Cookie", true) }?.value?.takeIf { it.isNotBlank() }
        val cookieHost = cookie?.let { url.toHttpUrlOrNull()?.host }
        val tokenInterceptor = StreamSessions.interceptorFor(url)
        val client = if (tokenInterceptor == null && (cookie == null || cookieHost == null)) mediaClient else mediaClient.newBuilder().apply {
            if (cookie != null && cookieHost != null) addInterceptor { chain ->
                val r = chain.request()
                if (r.url.host.equals(cookieHost, true) && r.header("Cookie") == null) chain.proceed(r.newBuilder().header("Cookie", cookie).build())
                else chain.proceed(r)
            }
            tokenInterceptor?.let { addInterceptor(it) }
        }.build()
        return OkHttpDataSource.Factory(client)
            .setUserAgent(headers.entries.firstOrNull { it.key.equals("User-Agent", true) }?.value ?: SourceHttp.UA)
            .setDefaultRequestProperties(reqHeaders)
    }

    /**
     * MediaSource.Factory untuk [url]: file lokal tanpa header; selain itu lewat [dataSourceFactory]. Dipakai pratinjau & ekspor
     * Clip, jadi perilakunya persis bawaan Media3 (jumlah retry default, tanpa penelanan galat subtitle) supaya kegagalan
     * ekspor/pratinjau cepat terlihat. Pemutar memakai pabriknya sendiri di [playerMediaSource].
     */
    fun mediaSourceFactory(ctx: Context, url: String, headers: Map<String, String>): MediaSource.Factory =
        if (ClipMath.isLocal(url)) DefaultMediaSourceFactory(ctx) else DefaultMediaSourceFactory(ctx).setDataSourceFactory(dataSourceFactory(url, headers))

    /**
     * MediaSource pemutar untuk [url] + subtitle sideload, memakai cara standar Media3: subtitle dipasang sebagai
     * [MediaItem.SubtitleConfiguration] lalu diurai [DefaultMediaSourceFactory]. Jangan merangkai [SingleSampleMediaSource] sendiri
     * di dalam MergingMediaSource — Media3 1.5 melempar `ERROR_CODE_FAILED_RUNTIME_CHECK` begitu durasi video terbaca.
     * MIME wajib tepat: `.srt` = SubRip, `.vtt` = WebVTT (`.ass`/`.ssa` = SSA), selain itu WebVTT.
     * [onAnswer] dipanggil (di utas pemuat) tiap server video membalas dengan sukses; berkas subtitle tidak dihitung.
     */
    @androidx.annotation.OptIn(UnstableApi::class)
    fun playerMediaSource(ctx: Context, url: String, headers: Map<String, String>, isHls: Boolean, subtitles: List<VideoSubtitle>, onAnswer: () -> Unit = {}): MediaSource {
        val builder = itemBuilder(url, isHls)
        val subs = subtitles.mapNotNull { sub ->
            val uri = runCatching { Uri.parse(sub.url) }.getOrNull() ?: return@mapNotNull null
            val path = sub.url.substringBefore('?').substringBefore('#')
            val mime = when {
                path.endsWith(".srt", true) -> MimeTypes.APPLICATION_SUBRIP
                path.endsWith(".ssa", true) || path.endsWith(".ass", true) -> MimeTypes.TEXT_SSA
                else -> MimeTypes.TEXT_VTT
            }
            MediaItem.SubtitleConfiguration.Builder(uri)
                .setMimeType(mime)
                .setLanguage(sub.language.ifBlank { null })
                .setLabel(sub.label)
                .setSelectionFlags(if (sub.default) C.SELECTION_FLAG_DEFAULT else 0)
                .build()
        }
        if (subs.isNotEmpty()) builder.setSubtitleConfigurations(subs)
        // Hanya pemutar: galat subtitle ditelan (URL persis dari [subtitles], bukan tebakan ekstensi) dan status transien
        // dicoba ulang. Jumlah retry tetap bawaan Media3, sehingga sumber lain tidak berubah perilakunya.
        val texts = subtitles.mapTo(HashSet()) { textKey(it.url) }
        val factory = if (ClipMath.isLocal(url)) DefaultMediaSourceFactory(ctx)
        else DefaultMediaSourceFactory(ctx)
            .setDataSourceFactory(TolerantTextDataSource.Factory(dataSourceFactory(url, headers).setTransferListener(AnswerListener(texts, onAnswer)), texts))
            .setLoadErrorHandlingPolicy(MediaLoadErrorPolicy())
        return factory.createMediaSource(builder.build())
    }

    /** OkHttpDataSource baru melapor "mulai" setelah server membalas sukses; tersambung saja atau ditolak (4xx/5xx) tidak sampai ke sini. */
    private class AnswerListener(private val texts: Set<String>, private val onAnswer: () -> Unit) : TransferListener {
        override fun onTransferInitializing(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit
        override fun onTransferStart(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) { if (textKey(dataSpec.uri.toString()) !in texts) onAnswer() }
        override fun onBytesTransferred(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean, bytesTransferred: Int) = Unit
        override fun onTransferEnd(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit
    }

    /** Kunci perbandingan URL teks: query & fragment dibuang (token CDN boleh berubah, berkasnya tetap sama). */
    private fun textKey(url: String): String = url.substringBefore('?').substringBefore('#')

    /** MediaItem dengan MIME eksplisit (HLS walau URL tidak berakhiran `.m3u8`, mis. master Pentos). */
    fun itemBuilder(url: String, isHls: Boolean): MediaItem.Builder = MediaItem.Builder().setUri(url).apply {
        when (ClipMath.kindOf(url, isHls)) {
            ClipMath.Kind.HLS -> setMimeType(MimeTypes.APPLICATION_M3U8)
            ClipMath.Kind.DASH -> setMimeType(MimeTypes.APPLICATION_MPD)
            ClipMath.Kind.OTHER -> Unit
        }
    }

    /**
     * Kebijakan galat media pemutar: hanya status yang BENAR-BENAR transien (429 = dibatasi, 5xx = CDN/tunnel Abyss yang
     * berganti-ganti) yang diberi jeda coba ulang singkat; 404/410 dan galat lain mengikuti Media3 apa adanya. Jumlah retry
     * memakai bawaan [DefaultLoadErrorHandlingPolicy] sehingga sumber non-Abyss tidak berubah perilakunya.
     */
    private class MediaLoadErrorPolicy : DefaultLoadErrorHandlingPolicy() {
        override fun getRetryDelayMsFor(info: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
            val code = (info.exception as? HttpDataSource.InvalidResponseCodeException)?.responseCode
            val transient = code != null && (code == 429 || code >= 500)
            if (transient && info.errorCount <= 3) return 500L * info.errorCount
            return super.getRetryDelayMsFor(info)
        }
    }

    /**
     * DataSource yang membuat berkas subtitle yang gagal dimuat (403/404 di CDN subtitle, host mati, atau koneksi putus)
     * menjadi trek kosong, bukan `ERROR_CODE_IO_BAD_HTTP_STATUS` yang ikut menggagalkan video utama. Media3 1.5 memasang
     * subtitle sideload lewat `SingleSampleMediaSource` TANPA `treatLoadErrorsAsEndOfStream`, jadi galatnya memang fatal.
     * Yang ditelan HANYA URL yang benar-benar diminta sebagai subtitle ([textUrls] dari daftar subtitle stream, tanpa
     * query/fragment) — bukan tebakan ekstensi, sehingga URL subtitle tanpa `.srt`/`.vtt` tetap aman dan URL video/HLS
     * tidak pernah ikut tertelan.
     */
    private class TolerantTextDataSource(private val upstream: DataSource, private val textUrls: Set<String>) : DataSource {
        private var empty = false

        override fun addTransferListener(transferListener: TransferListener) = upstream.addTransferListener(transferListener)

        override fun open(dataSpec: DataSpec): Long {
            empty = false
            if (textKey(dataSpec.uri.toString()) !in textUrls) return upstream.open(dataSpec)
            return try {
                upstream.open(dataSpec)
            } catch (e: HttpDataSource.HttpDataSourceException) {
                // Subtitle (403/404 CDN, host mati, atau koneksi putus) tidak boleh menggagalkan video: anggap berkas kosong.
                empty = true
                0L
            }
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
            if (empty) C.RESULT_END_OF_INPUT else upstream.read(buffer, offset, length)

        override fun getUri(): Uri? = upstream.uri

        override fun getResponseHeaders(): Map<String, List<String>> =
            if (upstream is HttpDataSource) upstream.responseHeaders else emptyMap()

        override fun close() { runCatching { upstream.close() } }   // open yang gagal bisa meninggalkan koneksi setengah terbuka

        class Factory(private val upstream: DataSource.Factory, private val textUrls: Set<String>) : DataSource.Factory {
            override fun createDataSource(): DataSource = TolerantTextDataSource(upstream.createDataSource(), textUrls)
        }
    }
}
