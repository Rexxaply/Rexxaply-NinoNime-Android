package com.ninonime.app.data.source

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import com.ninonime.app.data.clip.ClipMath
import com.ninonime.app.data.source.drama.StreamSessions
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Satu-satunya jalur jaringan media untuk ExoPlayer: pemutar utama, pratinjau Clip, dan ekspor Clip (Transformer).
 * - Referer/Origin & header lain dari sumber ikut ke tiap permintaan.
 * - Cookie HANYA ditempel ke host yang sama dengan URL media (varian/segmen di CDN lain tidak menerima cookie situs).
 * - Token CDN Pentos ditempel/diperbarui lewat interceptor sesi [StreamSessions] (host + jalur dicocokkan).
 */
@androidx.annotation.OptIn(UnstableApi::class)
object MediaHttp {
    fun dataSourceFactory(url: String, headers: Map<String, String>): OkHttpDataSource.Factory {
        val reqHeaders = headers.filterKeys { !it.equals("User-Agent", true) && !it.equals("Cookie", true) }
        val cookie = headers.entries.firstOrNull { it.key.equals("Cookie", true) }?.value?.takeIf { it.isNotBlank() }
        val cookieHost = cookie?.let { url.toHttpUrlOrNull()?.host }
        val tokenInterceptor = StreamSessions.interceptorFor(url)
        val client = if (tokenInterceptor == null && cookieHost == null) SourceHttp.client else SourceHttp.client.newBuilder().apply {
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

    /** MediaItem dengan MIME eksplisit (HLS walau URL tidak berakhiran `.m3u8`, mis. master Pentos). */
    fun itemBuilder(url: String, isHls: Boolean): MediaItem.Builder = MediaItem.Builder().setUri(url).apply {
        when (ClipMath.kindOf(url, isHls)) {
            ClipMath.Kind.HLS -> setMimeType(MimeTypes.APPLICATION_M3U8)
            ClipMath.Kind.DASH -> setMimeType(MimeTypes.APPLICATION_MPD)
            ClipMath.Kind.OTHER -> Unit
        }
    }
}
