package com.ninonime.app.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Crop
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import java.io.File

/** Info video sumber: [w]×[h] sudah memperhitungkan rotasi. */
class BannerInfo(val durMs: Long, val w: Int, val h: Int, val bytes: Long)

/**
 * Pangkas + kompres video banner (Media3 Transformer): potong rentang (maks 8 dtk), potong tengah ke rasio banner 5:4 (bagian yang memang
 * tampil), tanpa audio, lebar maks 1080, bitrate disesuaikan agar hasil ≤ 15 MB tanpa menurunkan ketajaman yang terlihat di banner.
 * Fungsi ekspor dipanggil dari utas utama. Hasil sementara di `cacheDir/banner/`.
 */
@UnstableApi
object BannerExporter {
    const val ASPECT = 1.25f
    const val MAX_MS = 8_000L
    const val MIN_MS = 1_000L
    private const val OUT_MAX_W = 1080

    fun dir(ctx: Context): File = File(ctx.cacheDir, "banner").also { it.mkdirs() }

    fun probe(ctx: Context, uri: Uri): BannerInfo {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(ctx, uri)
            val dur = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            var w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            var h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rot = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            if (rot == 90 || rot == 270) { val t = w; w = h; h = t }
            if (dur <= 0L || w <= 0 || h <= 0) throw ApiError("Video tidak bisa dibaca.")
            return BannerInfo(dur, w, h, Media.sizeOf(ctx, uri).coerceAtLeast(0L))
        } catch (e: ApiError) { throw e }
        catch (e: Exception) { throw ApiError("Video tidak bisa dibaca.") }
        finally { runCatching { r.release() } }
    }

    /** Ukuran bingkai hasil potong (px sumber) dan keluaran (px, genap). */
    private fun geometry(info: BannerInfo): IntArray {
        val w = info.w.toFloat(); val h = info.h.toFloat()
        val cw = minOf(w, h * ASPECT); val ch = cw / ASPECT
        val ow = (minOf(cw, OUT_MAX_W.toFloat()).toInt() / 2 * 2).coerceAtLeast(2)
        val oh = ((ow / ASPECT).toInt() / 2 * 2).coerceAtLeast(2)
        return intArrayOf(cw.toInt(), ch.toInt(), ow, oh)
    }

    /**
     * Bitrate video target (bps). Dikodekan ulang, jadi harus lebih tinggi dari sumber supaya tidak pecah (blok/pita warna):
     * ≥ 1,7× bitrate sumber untuk piksel yang tetap tampil, dan minimal ~0,17 bit per piksel per frame (30 fps).
     * Batas atas: anggaran 15 MB (×0,85 untuk selisih encoder) dan 14 Mbps.
     */
    fun targetBps(info: BannerInfo, durMs: Long, scale: Float = 1f): Int {
        val sec = (durMs / 1000f).coerceAtLeast(0.5f)
        val budget = ProfileMusic.BANNER_MAX_BYTES * 8f * 0.85f / sec
        val g = geometry(info)
        val px = (g[2] * g[3]).toFloat()
        val frac = (px / (info.w.toFloat() * info.h)).coerceAtMost(1f)
        val srcBps = if (info.bytes > 0) info.bytes * 8f / (info.durMs / 1000f) else 6_000_000f
        val want = maxOf(srcBps * frac * 1.7f, px * 30f * 0.17f)
        return (minOf(budget, want, 14_000_000f) * scale).toInt().coerceAtLeast(900_000)
    }

    /** Perkiraan ukuran hasil (byte). */
    fun estimateBytes(info: BannerInfo, durMs: Long): Long = (targetBps(info, durMs).toLong() * durMs / 8000L * 1.03).toLong()

    class Handle internal constructor(private val t: Transformer) {
        private val holder = ProgressHolder()
        @Volatile internal var finished = false
        fun progress(): Float = if (finished) 1f else if (t.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) holder.progress / 100f else -1f
        fun cancel() { if (!finished) runCatching { t.cancel() } }
    }

    fun start(ctx: Context, uri: Uri, info: BannerInfo, startMs: Long, endMs: Long, bps: Int, panX: Float = .5f, panY: Float = .5f, onDone: (File) -> Unit, onError: (String) -> Unit): Handle {
        val app = ctx.applicationContext
        val now = System.currentTimeMillis()
        dir(app).listFiles()?.forEach { if (now - it.lastModified() > 60 * 60 * 1000L) it.delete() }
        val out = File(dir(app), "banner_$now.mp4")
        val clip = MediaItem.ClippingConfiguration.Builder().setStartPositionMs(startMs).setEndPositionMs(endMs).build()
        val item = MediaItem.Builder().setUri(uri).setClippingConfiguration(clip).build()
        val fx = ArrayList<Effect>()
        val g = geometry(info)
        val w = info.w.toFloat(); val h = info.h.toFloat()
        val cw = g[0].toFloat(); val ch = g[1].toFloat()
        if (Math.abs(cw - w) >= 1f || Math.abs(ch - h) >= 1f) {
            val x0 = (w - cw) * panX.coerceIn(0f, 1f); val y0 = (h - ch) * panY.coerceIn(0f, 1f)        // posisi kotak potongan (default tengah)
            fx += Crop(x0 / w * 2 - 1, (x0 + cw) / w * 2 - 1, 1 - (y0 + ch) / h * 2, 1 - y0 / h * 2)
        }
        fx += Presentation.createForWidthAndHeight(g[2], g[3], Presentation.LAYOUT_SCALE_TO_FIT)
        val edited = EditedMediaItem.Builder(item).setRemoveAudio(true).setEffects(Effects(emptyList(), fx)).build()
        val enc = DefaultEncoderFactory.Builder(app)
            .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(bps).build()).build()
        lateinit var handle: Handle
        val t = Transformer.Builder(app)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setEncoderFactory(enc)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) { handle.finished = true; onDone(out) }
                override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                    handle.finished = true; out.delete(); onError(exportException.message ?: "Gagal memproses video.")
                }
            })
            .build()
        handle = Handle(t)
        t.start(edited, out.absolutePath)
        return handle
    }
}
