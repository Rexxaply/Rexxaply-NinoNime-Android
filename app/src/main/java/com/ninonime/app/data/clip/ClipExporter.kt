package com.ninonime.app.data.clip

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.Clock
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Crop
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.OverlaySettings
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultAssetLoaderFactory
import androidx.media3.transformer.DefaultDecoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.google.common.collect.ImmutableList
import com.ninonime.app.R
import com.ninonime.app.data.source.MediaHttp
import java.io.File

/** Sumber video untuk Clip: stream Direct (dengan header aslinya) atau file lokal (`file://`). */
class ClipSource(
    val url: String,
    val headers: Map<String, String>,
    val title: String,
    val episode: Int,
    val durMs: Long,
    /** Nama kategori (untuk label episode DRAMA bersesi). */
    val category: String = "",
    /** HLS walau URL tidak berakhiran `.m3u8` (mis. master Pentos `config-<n>.json?t=`): MIME M3U8 dipasang eksplisit. */
    val isHls: Boolean = false,
    /** Subtitle terpisah yang aktif di pemutar (null = tanpa subtitle, atau subtitle tanam yang tak punya URL sendiri). */
    val subtitle: ClipSubtitle? = null,
)

/**
 * Tata letak keluaran: rasio [aspect] (lebar/tinggi), perbesaran [zoom] (>= 1) dan titik tengah bingkai [cx],[cy]
 * (0..1 dari lebar/tinggi video sumber, sehingga bingkai bisa digeser). [srcW]x[srcH] = ukuran video sumber.
 */
class ClipLayout(val aspect: Float, val zoom: Float, val cx: Float, val cy: Float, val srcW: Int, val srcH: Int)

/**
 * Mesin ekspor Clip (Media3 Transformer): potong rentang, crop rasio bebas + geser/zoom, watermark logo (opsional).
 * Semua fungsi harus dipanggil dari utas utama. Hasil sementara di `cacheDir/clips/`.
 */
@UnstableApi
object ClipExporter {
    const val MIN_MS = 3_000L
    const val MAX_MS = 90_000L
    private const val KEEP_MS = 2 * 60 * 60 * 1000L

    fun dir(ctx: Context): File = File(ctx.cacheDir, "clips").also { it.mkdirs() }

    /** Hapus hasil lama (> 2 jam) supaya cache tidak menumpuk; [keep] tidak ikut dihapus. */
    fun cleanOld(ctx: Context, keep: File? = null) {
        val now = System.currentTimeMillis()
        dir(ctx).listFiles()?.forEach { f -> if (f != keep && now - f.lastModified() > KEEP_MS) f.delete() }
    }

    class Handle internal constructor(private val t: Transformer) {
        private val holder = ProgressHolder()
        @Volatile internal var finished = false
        /** 0f..1f; -1f bila belum diketahui. */
        fun progress(): Float {
            if (finished) return 1f
            return if (t.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) holder.progress / 100f else -1f
        }
        fun cancel() { if (!finished) runCatching { t.cancel() } }
    }

    fun start(
        ctx: Context, src: ClipSource, startMs: Long, endMs: Long, layout: ClipLayout, watermark: Boolean,
        subtitleCues: List<SubtitleCues.Cue> = emptyList(),
        onDone: (File) -> Unit, onError: (String) -> Unit,
    ): Handle {
        val app = ctx.applicationContext
        val out = File(dir(app), "clip_${System.currentTimeMillis()}.mp4")
        cleanOld(app, out)

        val clip = MediaItem.ClippingConfiguration.Builder().setStartPositionMs(startMs).setEndPositionMs(endMs).build()
        val item = MediaHttp.itemBuilder(src.url, src.isHls).setClippingConfiguration(clip).build()

        val fx = ArrayList<Effect>()
        val w = layout.srcW.coerceAtLeast(2).toFloat(); val h = layout.srcH.coerceAtLeast(2).toFloat()
        val ar = layout.aspect.coerceIn(0.3f, 3.5f); val z = layout.zoom.coerceIn(1f, 5f)
        // bingkai potong (px sumber): selebar mungkin pada rasio ar, dibagi zoom; posisi mengikuti cx/cy
        val cw = minOf(w, h * ar) / z; val ch = cw / ar
        val x0 = (layout.cx * w - cw / 2).coerceIn(0f, w - cw); val y0 = (layout.cy * h - ch / 2).coerceIn(0f, h - ch)
        var outW = w; var outH = h
        if (!(z <= 1.001f && Math.abs(cw - w) < 1f && Math.abs(ch - h) < 1f)) {
            fx += Crop(x0 / w * 2 - 1, (x0 + cw) / w * 2 - 1, 1 - (y0 + ch) / h * 2, 1 - y0 / h * 2)
            val long = maxOf(cw, ch).coerceIn(640f, 1280f)
            outW = if (ar >= 1f) long else long * ar; outH = if (ar >= 1f) long / ar else long
            val ow = (outW.toInt() / 2 * 2).coerceAtLeast(2); val oh = (outH.toInt() / 2 * 2).coerceAtLeast(2)
            fx += Presentation.createForWidthAndHeight(ow, oh, Presentation.LAYOUT_SCALE_TO_FIT)
            outW = ow.toFloat(); outH = oh.toFloat()
        }
        val overlays = ArrayList<androidx.media3.effect.TextureOverlay>()
        // subtitle (hardsub): cue digeser ke awal klip; tanpa cue di rentang ini overlay dilewati
        val burn = SubtitleCues.window(subtitleCues, startMs, endMs)
        if (burn.isNotEmpty()) overlays += SubtitleOverlay(burn, outW.toInt().coerceAtLeast(2), outH.toInt().coerceAtLeast(2))
        if (watermark) {
            // logo + tulisan NinoNime (drawable `logo`), transparan 50%, pojok kanan bawah; lebar ~14% bingkai keluaran, jarak 4-5% dari tepi
            val raw = BitmapFactory.decodeResource(app.resources, R.drawable.logo)
            if (raw != null) {
                val bw = (outW * 0.14f).toInt().coerceAtLeast(72)
                val bmp = Bitmap.createScaledBitmap(raw, bw, (bw * raw.height / raw.width.toFloat()).toInt().coerceAtLeast(1), true)
                    .let { if (it.config == Bitmap.Config.ARGB_8888) it else it.copy(Bitmap.Config.ARGB_8888, false) }   // latar tetap transparan
                val st = OverlaySettings.Builder().setAlphaScale(0.5f).setBackgroundFrameAnchor(0.92f, -0.90f).setOverlayFrameAnchor(1f, -1f).build()
                overlays += BitmapOverlay.createStaticBitmapOverlay(bmp, st)
            }
        }
        if (overlays.isNotEmpty()) fx += OverlayEffect(ImmutableList.copyOf(overlays))
        val edited = EditedMediaItem.Builder(item).setEffects(Effects(emptyList(), fx)).build()

        // jaringan sama persis dengan pemutar: Referer/Origin, Cookie hanya ke host master, token sesi Pentos (HLS bertoken)
        val msf = MediaHttp.mediaSourceFactory(app, src.url, src.headers)
        val loader = DefaultAssetLoaderFactory(app, DefaultDecoderFactory.Builder(app).build(), Clock.DEFAULT, msf, DataSourceBitmapLoader(app))

        lateinit var handle: Handle
        val t = Transformer.Builder(app)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .setAssetLoaderFactory(loader)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    handle.finished = true; onDone(out)
                }
                override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                    handle.finished = true; out.delete()
                    onError(exportException.message ?: "Ekspor gagal.")
                }
            })
            .build()
        handle = Handle(t)
        t.start(edited, out.absolutePath)
        return handle
    }

    /** Salin ke Galeri: `Movies/NinoNime` lewat MediaStore (tanpa izin storage). Mengembalikan Uri hasil, atau null bila gagal. */
    fun saveToGallery(ctx: Context, file: File, name: String): Uri? = runCatching {
        val r = ctx.contentResolver
        val cv = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "$name.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/NinoNime")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val uri = r.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, cv) ?: return@runCatching null
        try {
            r.openOutputStream(uri)?.use { o -> file.inputStream().use { it.copyTo(o) } } ?: error("stream null")
            r.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
            uri
        } catch (e: Exception) { r.delete(uri, null, null); throw e }
    }.getOrNull()

    /** Android Share Sheet untuk file hasil (FileProvider `${applicationId}.files`, folder `cacheDir/clips/`). */
    fun share(ctx: Context, file: File) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, "Bagikan clip").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(chooser)
    }
}
