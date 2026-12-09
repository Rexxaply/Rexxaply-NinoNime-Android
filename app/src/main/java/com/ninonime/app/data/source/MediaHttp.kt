@file:Suppress("DEPRECATION")   // SingleSampleMediaSource (subtitle sideload) deprecated di Media3 1.5 tetapi masih dipakai internal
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
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.SingleSampleMediaSource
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
     * MediaSource pemutar dengan subtitle sideload yang TIDAK mematikan video bila berkas subtitle gagal (mis. cdn.iamcdn.net
     * membalas 403/404): subtitle memakai [dataSourceFactory] yang sama (User-Agent/Referer/Origin ikut) dan galat muatnya
     * diperlakukan sebagai akhir stream ([SingleSampleMediaSource.Factory.setTreatLoadErrorsAsEndOfStream]).
     * Tanpa subtitle / file lokal tanpa subtitle = jalur biasa [mediaSourceFactory].
     */
    @androidx.annotation.OptIn(UnstableApi::class)
    @Suppress("DEPRECATION")   // SingleSampleMediaSource deprecated di Media3 1.5, tetapi satu-satunya API publik yang mengekspos
    // setTreatLoadErrorsAsEndOfStream (subtitle gagal = akhir stream). DefaultMediaSourceFactory sendiri masih memakainya.
    fun playerMediaSource(ctx: Context, url: String, headers: Map<String, String>, isHls: Boolean, subtitles: List<VideoSubtitle>): MediaSource {
        val main = mediaSourceFactory(ctx, url, headers).createMediaSource(itemBuilder(url, isHls).build())
        if (subtitles.isEmpty()) return main
        val subFactory = SingleSampleMediaSource.Factory(dataSourceFactory(url, headers)).setTreatLoadErrorsAsEndOfStream(true)
        val subSources = subtitles.mapNotNull { sub ->
            val uri = runCatching { Uri.parse(sub.url) }.getOrNull() ?: return@mapNotNull null
            val srt = sub.url.substringBefore('?').endsWith(".srt", ignoreCase = true)
            val cfg = MediaItem.SubtitleConfiguration.Builder(uri)
                .setMimeType(if (srt) MimeTypes.APPLICATION_SUBRIP else MimeTypes.TEXT_VTT)
                .setLanguage(sub.language.ifBlank { null })
                .setLabel(sub.label)
                .setSelectionFlags(if (sub.default) C.SELECTION_FLAG_DEFAULT else 0)
                .build()
            subFactory.createMediaSource(cfg, C.TIME_UNSET)
        }
        return if (subSources.isEmpty()) main else MergingMediaSource(main, *subSources.toTypedArray())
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
