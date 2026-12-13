package com.ninonime.app.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.ninonime.app.data.ProfileSong
import com.ninonime.app.data.SpectrumTap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Video "Bagikan profil" (.mp4, 9:16, 720x1280): kartu profil yang sama dengan gambar, tetapi banner videonya bergerak, equalizer
 * Musik Profil bergerak mengikuti lagunya (spektrum dihitung dari PCM hasil decode), dan potongan lagunya jadi suara video (AAC).
 * Bingkai kartu direkam lewat [capture] (Compose), disusun di kanvas, lalu dienkode H.264 lewat ByteBuffer (stempel waktu pasti,
 * tidak bergantung kecepatan perekaman). Bila lagu tidak bisa di-decode, video dibuat tanpa suara dengan equalizer tiruan.
 */
private class Sample(val bytes: ByteArray, val pts: Long, val flags: Int)
private class Pcm(val data: ShortArray, val rate: Int, val ch: Int)

private const val VW = 720
private const val VH = 1280

/** Decode [seconds] detik lagu mulai [startMs] jadi PCM 16-bit (interleaved). Null bila format tidak didukung / terlalu pendek. */
private fun decodePcm(ctx: Context, url: String, startMs: Int, seconds: Int): Pcm? {
    val ex = MediaExtractor()
    var dec: MediaCodec? = null
    try {
        ex.setDataSource(ctx, Uri.parse(url), null)
        var track = -1; var fmt: MediaFormat? = null
        for (i in 0 until ex.trackCount) {
            val f = ex.getTrackFormat(i)
            if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) { track = i; fmt = f; break }
        }
        if (track < 0 || fmt == null) return null
        ex.selectTrack(track)
        if (startMs > 0) ex.seekTo(startMs * 1000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
        dec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME) ?: return null)
        dec.configure(fmt, null, null, 0); dec.start()
        var rate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var ch = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
        val buf = ShortArray(96_000 * 2 * seconds)
        var n = 0
        var skip = -1L
        val info = MediaCodec.BufferInfo()
        var inDone = false; var outDone = false; var guard = 0
        while (!outDone && n < min(buf.size, rate * ch * seconds) && guard++ < 200_000) {
            if (!inDone) {
                val i = dec.dequeueInputBuffer(10_000)
                if (i >= 0) {
                    val b = dec.getInputBuffer(i) ?: return null
                    val sz = ex.readSampleData(b, 0)
                    if (sz < 0) { dec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inDone = true }
                    else { dec.queueInputBuffer(i, 0, sz, ex.sampleTime, 0); ex.advance() }
                }
            }
            val o = dec.dequeueOutputBuffer(info, 10_000)
            if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                val f = dec.outputFormat
                rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE); ch = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
            } else if (o >= 0) {
                val ob = dec.getOutputBuffer(o)
                if (ob != null && info.size > 0) {
                    ob.position(info.offset); ob.limit(info.offset + info.size)
                    val sb = ob.order(ByteOrder.nativeOrder()).asShortBuffer()
                    var cnt = sb.remaining()
                    if (skip < 0) skip = if (startMs > 0) max(0L, (startMs * 1000L - info.presentationTimeUs) * rate / 1_000_000L) * ch else 0L
                    val drop = min(skip, cnt.toLong()).toInt()
                    sb.position(sb.position() + drop); skip -= drop; cnt -= drop
                    val take = min(cnt, min(buf.size, rate * ch * seconds) - n)
                    if (take > 0) { sb.get(buf, n, take); n += take }
                }
                dec.releaseOutputBuffer(o, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outDone = true
            }
        }
        if (n < rate * ch) return null
        return Pcm(buf.copyOf(n), rate, ch)
    } catch (e: Exception) {
        return null
    } finally {
        runCatching { dec?.stop() }; runCatching { dec?.release() }; runCatching { ex.release() }
    }
}

/** PCM → AAC-LC 128 kbps. Mengembalikan format keluaran (untuk muxer) dan seluruh sampel terenkode. */
private fun encodeAac(p: Pcm): Pair<MediaFormat, List<Sample>>? {
    val fmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, p.rate, p.ch).apply {
        setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
        setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
        setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
    }
    val enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
    try {
        enc.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE); enc.start()
        val out = ArrayList<Sample>()
        var outFmt: MediaFormat? = null
        val info = MediaCodec.BufferInfo()
        var pos = 0; var inDone = false; var outDone = false; var guard = 0
        fun drain() {
            while (true) {
                val o = enc.dequeueOutputBuffer(info, 0)
                if (o == MediaCodec.INFO_TRY_AGAIN_LATER) return
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { outFmt = enc.outputFormat; continue }
                if (o < 0) continue
                val ob = enc.getOutputBuffer(o)
                if (ob != null && info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                    ob.position(info.offset); ob.limit(info.offset + info.size)
                    val bytes = ByteArray(info.size); ob.get(bytes)
                    out.add(Sample(bytes, info.presentationTimeUs, info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME))
                }
                enc.releaseOutputBuffer(o, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) { outDone = true; return }
            }
        }
        while (!outDone && guard++ < 200_000) {
            if (!inDone) {
                val i = enc.dequeueInputBuffer(10_000)
                if (i >= 0) {
                    val b = enc.getInputBuffer(i) ?: return null
                    b.clear()
                    val len = min(min(b.capacity() / 2, 4096 * p.ch), p.data.size - pos)
                    val pts = pos / p.ch * 1_000_000L / p.rate
                    if (len <= 0) { enc.queueInputBuffer(i, 0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inDone = true }
                    else {
                        b.order(ByteOrder.nativeOrder()).asShortBuffer().put(p.data, pos, len)
                        enc.queueInputBuffer(i, 0, len * 2, pts, 0); pos += len
                    }
                }
            }
            drain()
        }
        val f = outFmt ?: return null
        return f to out
    } catch (e: Exception) {
        return null
    } finally {
        runCatching { enc.stop() }; runCatching { enc.release() }
    }
}

/** Latar kanvas story (sama dengan storyBitmap di RecapShare, ukuran video). */
private fun storyBg(): Bitmap {
    val bmp = Bitmap.createBitmap(VW, VH, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawColor(0xFF0B1018.toInt())
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.shader = RadialGradient(0f, 0f, VW * 1.1f, intArrayOf(0x66E0242B, 0x00E0242B), null, Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, VW.toFloat(), VH.toFloat(), p)
    p.shader = RadialGradient(VW.toFloat(), VH.toFloat(), VW * 1.1f, intArrayOf(0x44F2B33D, 0x00F2B33D), null, Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, VW.toFloat(), VH.toFloat(), p)
    return bmp
}

/** ARGB → YUV420 ke Image milik encoder (mendukung semi-planar maupun planar lewat stride tiap bidang). */
private fun fillYuv(img: android.media.Image, px: IntArray) {
    val yp = img.planes[0]; val up = img.planes[1]; val vp = img.planes[2]
    val yb = yp.buffer; val ub = up.buffer; val vb = vp.buffer
    for (y in 0 until VH) {
        val yRow = y * yp.rowStride
        val chroma = y and 1 == 0
        val cRowU = (y shr 1) * up.rowStride; val cRowV = (y shr 1) * vp.rowStride
        for (x in 0 until VW) {
            val c = px[y * VW + x]
            val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
            yb.put(yRow + x * yp.pixelStride, (((66 * r + 129 * g + 25 * b + 128) shr 8) + 16).toByte())
            if (chroma && x and 1 == 0) {
                val cx = x shr 1
                ub.put(cRowU + cx * up.pixelStride, (((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128).toByte())
                vb.put(cRowV + cx * vp.pixelStride, (((112 * r - 94 * g - 18 * b + 128) shr 8) + 128).toByte())
            }
        }
    }
}

/**
 * Membuat video profil. [capture] dipanggil di thread pemanggil (Main) untuk tiap bingkai: ia menaruh [banner] (bingkai video banner,
 * null = tidak berubah) dan [bands] (spektrum equalizer) ke kartu lalu mengembalikan gambar kartunya. [onProgress] 0..100.
 * Hasil: berkas .mp4 di cache/share.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal suspend fun renderProfileVideo(
    ctx: Context, song: ProfileSong?, bannerVideoUrl: String?, seconds: Int = 10, fps: Int = 15,
    onProgress: (Int) -> Unit,
    capture: suspend (banner: ImageBitmap?, bands: FloatArray) -> Bitmap,
): File {
    val outFile = File(ctx.cacheDir, "share").apply { mkdirs() }.let { File(it, "profil-ninonime.mp4") }
    if (outFile.exists()) outFile.delete()

    // 1. lagu: decode → spektrum per bingkai + AAC untuk suara
    val pcm = song?.takeIf { it.url.isNotBlank() }?.let { s -> withContext(Dispatchers.IO) { decodePcm(ctx, s.url, s.startMs, seconds) } }
    val audio = pcm?.let { p -> withContext(Dispatchers.Default) { encodeAac(p) } }
    val mono: FloatArray? = pcm?.let { p ->
        val frames = p.data.size / p.ch
        FloatArray(frames) { i -> var s = 0f; for (c in 0 until p.ch) s += p.data[i * p.ch + c]; s / p.ch / 32768f }
    }
    val analyzer = SpectrumTap()
    val nb = SpectrumTap.BANDS

    // 2. banner video (bila ada)
    val ret = if (!bannerVideoUrl.isNullOrBlank()) withContext(Dispatchers.IO) {
        runCatching { MediaMetadataRetriever().also { it.setDataSource(bannerVideoUrl, HashMap<String, String>()) } }.getOrNull()
    } else null
    val bannerDurMs = ret?.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.takeIf { it > 0 } ?: 1000L

    // 3. encoder video H.264
    val vfmt = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, VW, VH).apply {
        setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
        setInteger(MediaFormat.KEY_BIT_RATE, 3_500_000)
        setInteger(MediaFormat.KEY_FRAME_RATE, fps)
        setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
    }
    val venc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
    val video = ArrayList<Sample>()
    var vOutFmt: MediaFormat? = null
    val info = MediaCodec.BufferInfo()
    var vDone = false
    fun drain(wait: Boolean) {
        var spins = 0
        while (true) {
            val o = venc.dequeueOutputBuffer(info, if (wait) 10_000 else 0)
            if (o == MediaCodec.INFO_TRY_AGAIN_LATER) { if (!wait || spins++ > 500) return else continue }
            if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { vOutFmt = venc.outputFormat; continue }
            if (o < 0) continue
            val ob = venc.getOutputBuffer(o)
            if (ob != null && info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                ob.position(info.offset); ob.limit(info.offset + info.size)
                val bytes = ByteArray(info.size); ob.get(bytes)
                video.add(Sample(bytes, info.presentationTimeUs, info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME))
            }
            venc.releaseOutputBuffer(o, false)
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) { vDone = true; return }
        }
    }

    try {
        venc.configure(vfmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE); venc.start()
        val bg = storyBg()
        val frameBmp = Bitmap.createBitmap(VW, VH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(frameBmp)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        val px = IntArray(VW * VH)
        val total = seconds * fps
        val disp = FloatArray(nb)
        for (i in 0 until total) {
            val t = i / fps.toFloat()
            // banner: bingkai video pada waktu t (berulang bila video lebih pendek)
            val banner: ImageBitmap? = ret?.let { r ->
                withContext(Dispatchers.IO) {
                    runCatching { r.getFrameAtTime(((t * 1000f).toLong() % bannerDurMs) * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)?.asImageBitmap() }.getOrNull()
                }
            }
            // equalizer: spektrum lagu pada t, dihaluskan antar bingkai (naik cepat, turun pelan); tanpa lagu → gerak tiruan
            val raw: FloatArray = if (mono != null && pcm != null) analyzer.offline(mono, (t * pcm.rate).toInt() + 512, pcm.rate)
            else FloatArray(nb) { b -> (0.25f + 0.6f * abs(sin(t * 3.1f + b * 0.55f))) * (1f - b / (nb * 1.6f)) }
            for (b in 0 until nb) disp[b] += (raw[b] - disp[b]) * (if (raw[b] > disp[b]) 0.85f else 0.40f)
            val card = capture(banner, disp.copyOf())
            withContext(Dispatchers.Default) {
                canvas.drawBitmap(bg, 0f, 0f, null)
                var tw = (VW - 54).toFloat(); var th = card.height * tw / card.width
                val maxH = (VH - 110).toFloat()
                if (th > maxH) { tw *= maxH / th; th = maxH }
                val left = (VW - tw) / 2f; val top = (VH - th) / 2f
                canvas.drawBitmap(card, null, RectF(left, top, left + tw, top + th), paint)
                frameBmp.getPixels(px, 0, VW, 0, 0, VW, VH)
                var idx = venc.dequeueInputBuffer(10_000)
                var tries = 0
                while (idx < 0 && tries++ < 500) { drain(false); idx = venc.dequeueInputBuffer(10_000) }
                if (idx < 0) error("Encoder video tidak menerima bingkai.")
                val img = venc.getInputImage(idx) ?: error("Encoder video tidak mendukung format bingkai.")
                fillYuv(img, px)
                venc.queueInputBuffer(idx, 0, VW * VH * 3 / 2, i * 1_000_000L / fps, 0)
                drain(false)
            }
            card.recycle()
            onProgress((i + 1) * 95 / total)
        }
        withContext(Dispatchers.Default) {
            var idx = venc.dequeueInputBuffer(10_000); var tries = 0
            while (idx < 0 && tries++ < 500) { drain(false); idx = venc.dequeueInputBuffer(10_000) }
            if (idx >= 0) venc.queueInputBuffer(idx, 0, 0, total * 1_000_000L / fps, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            var guard = 0
            while (!vDone && guard++ < 50) drain(true)
        }
    } finally {
        runCatching { venc.stop() }; runCatching { venc.release() }; runCatching { ret?.release() }
    }

    // 4. gabung gambar + suara jadi .mp4
    withContext(Dispatchers.IO) {
        val vf = vOutFmt ?: error("Video kosong.")
        val muxer = MediaMuxer(outFile.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        try {
            val vt = muxer.addTrack(vf)
            val at = audio?.let { muxer.addTrack(it.first) }
            muxer.start()
            val all = ArrayList<Pair<Int, Sample>>(video.size + (audio?.second?.size ?: 0))
            video.forEach { all.add(vt to it) }
            if (at != null) audio?.second?.forEach { all.add(at to it) }
            all.sortBy { it.second.pts }
            val bi = MediaCodec.BufferInfo()
            for ((tr, s) in all) { bi.set(0, s.bytes.size, s.pts, s.flags); muxer.writeSampleData(tr, ByteBuffer.wrap(s.bytes), bi) }
            muxer.stop()
        } finally { runCatching { muxer.release() } }
    }
    onProgress(100)
    return outFile
}

/** Bagikan .mp4 lewat lembar bagikan Android (FileProvider, sama dengan shareImage). */
internal fun shareVideo(ctx: Context, file: File, text: String, title: String = "Bagikan profil") {
    val uri = androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        type = "video/mp4"; putExtra(android.content.Intent.EXTRA_STREAM, uri); putExtra(android.content.Intent.EXTRA_TEXT, text)
        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    ctx.startActivity(android.content.Intent.createChooser(send, title).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
}
