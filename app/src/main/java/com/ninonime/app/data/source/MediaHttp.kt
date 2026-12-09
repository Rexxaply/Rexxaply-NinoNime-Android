package com.ninonime.app.data.source

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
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

    /** MediaSource.Factory untuk [url]: file lokal tanpa header; selain itu lewat [dataSourceFactory]. */
    fun mediaSourceFactory(ctx: Context, url: String, headers: Map<String, String>): MediaSource.Factory =
        if (ClipMath.isLocal(url)) DefaultMediaSourceFactory(ctx) else DefaultMediaSourceFactory(ctx).setDataSourceFactory(dataSourceFactory(url, headers))

    /**
     * MediaSource pemutar untuk [url] + subtitle sideload, memakai cara standar Media3: subtitle dipasang sebagai
     * [MediaItem.SubtitleConfiguration] lalu diurai [DefaultMediaSourceFactory]. Jangan merangkai [SingleSampleMediaSource] sendiri
     * di dalam MergingMediaSource — Media3 1.5 melempar `ERROR_CODE_FAILED_RUNTIME_CHECK` begitu durasi video terbaca.
     * MIME wajib tepat: `.srt` = SubRip, `.vtt` = WebVTT (`.ass`/`.ssa` = SSA), selain itu WebVTT.
     */
    @androidx.annotation.OptIn(UnstableApi::class)
    fun playerMediaSource(ctx: Context, url: String, headers: Map<String, String>, isHls: Boolean, subtitles: List<VideoSubtitle>): MediaSource {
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
        return mediaSourceFactory(ctx, url, headers).createMediaSource(builder.build())
    }

    /** MediaItem dengan MIME eksplisit (HLS walau URL tidak berakhiran `.m3u8`, mis. master Pentos). */
    fun itemBuilder(url: String, isHls: Boolean): MediaItem.Builder = MediaItem.Builder().setUri(url).apply {
        when (ClipMath.kindOf(url, isHls)) {
            ClipMath.Kind.HLS -> setMimeType(MimeTypes.APPLICATION_M3U8)
            ClipMath.Kind.DASH -> setMimeType(MimeTypes.APPLICATION_MPD)
            ClipMath.Kind.OTHER -> Unit
        }
    }
}
