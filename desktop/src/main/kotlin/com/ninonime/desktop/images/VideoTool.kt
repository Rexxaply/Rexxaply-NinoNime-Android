package com.ninonime.desktop.images

import com.ninonime.app.data.ApiError
import com.ninonime.app.data.BannerInfo
import com.ninonime.app.data.BannerRules
import com.ninonime.desktop.player.PlayerFiles
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

/** Hasil memeriksa video: [info] ukuran tampilnya, [turn] putaran yang tertulis di berkasnya (0, 90, 180, 270 searah jarum jam). */
class VideoFacts(val info: BannerInfo, val turn: Int)

/**
 * Mengolah berkas MP4 dengan mpv yang sudah ikut terpasang untuk pemutar: memeriksa, mengurai jadi gambar, serta memotong dan mengompres banner.
 * Berkasnya selalu dibaca sebagai MP4 lokal; isi lain (daftar putar, alamat internet) ditolak.
 */
internal object VideoTool {
    private val SAFE = listOf(
        "--no-config", "--load-scripts=no", "--ytdl=no", "--really-quiet", "--no-audio", "--sid=no", "--hwdec=no", "--video-rotate=no",
        "--demuxer=lavf", "--demuxer-lavf-format=mov", "--demuxer-lavf-o=protocol_whitelist=[file]",
    )
    val ready: Boolean get() = PlayerFiles.mpv != null

    suspend fun probe(f: File): VideoFacts {
        val log = File.createTempFile("periksa", ".txt", PlayerFiles.work)
        try {
            run(20, listOf("--vo=null", "--frames=1", "--log-file=${log.path}", "--term-playing-msg=NN|\${=duration}|\${=video-params/dw}|\${=video-params/dh}|\${=video-dec-params/rotate}"), f)
            val m = withContext(Dispatchers.IO) { FACTS.findAll(log.readText()).lastOrNull() }?.groupValues ?: throw ApiError("Video tidak bisa dibaca.")
            val turn = m[4].toIntOrNull() ?: 0; val side = turn == 90 || turn == 270
            val w = m[2].toInt(); val h = m[3].toInt(); val ms = (m[1].toDouble() * 1000).toLong()
            if (ms <= 0 || w <= 0 || h <= 0) throw ApiError("Video tidak bisa dibaca.")
            return VideoFacts(BannerInfo(ms, if (side) h else w, if (side) w else h, f.length()), turn)
        } finally { log.delete() }
    }

    /** Mengurai [f] jadi JPEG berurutan di [dir], [fps] gambar per detik dan selebar [width]. false = gagal. */
    suspend fun frames(f: File, dir: File, fps: Int, width: Int, turn: Int, maxSeconds: Double, limit: Int = 60): Boolean {
        dir.mkdirs()
        return run(limit, listOf("--untimed", "--vo=image", "--vo-image-format=jpg", "--vo-image-jpeg-quality=84", "--vo-image-outdir=${dir.path}", "--length=${num(maxSeconds)}", "--vf=lavfi=[${turned(turn)}fps=$fps,scale=$width:-2]"), f) && dir.list().orEmpty().isNotEmpty()
    }

    /** Memotong [startMs]..[endMs] dan kotak 5:4 di posisi [panX],[panY] (0..1), tanpa suara, H.264 [bps]. */
    suspend fun banner(f: File, v: VideoFacts, startMs: Long, endMs: Long, panX: Float, panY: Float, bps: Int, to: File): Boolean {
        val g = BannerRules.geometry(v.info)
        val x = ((v.info.w - g[0]) * panX.coerceIn(0f, 1f)).toInt(); val y = ((v.info.h - g[1]) * panY.coerceIn(0f, 1f)).toInt()
        return run(180, listOf(
            "--start=${num(startMs / 1000.0)}", "--length=${num((endMs - startMs) / 1000.0)}", "--hr-seek=yes",
            "--vf=lavfi=[${turned(v.turn)}crop=${g[0]}:${g[1]}:$x:$y,scale=${g[2]}:${g[3]},setsar=1,format=yuv420p]",
            "--o=${to.path}", "--of=mp4", "--ofopts=movflags=+faststart", "--ovc=libx264", "--ovcopts=b=$bps,maxrate=${bps / 5 * 6},bufsize=$bps,preset=medium",
        ), f) && to.length() > 0
    }

    private fun num(v: Double) = "%.3f".format(java.util.Locale.ROOT, v)
    /** Putarannya ikut dijadikan bagian gambar, sebelum dipotong. */
    private fun turned(turn: Int) = when (turn) { 90 -> "transpose=1,"; 180 -> "hflip,vflip,"; 270 -> "transpose=2,"; else -> "" }

    /** true bila mpv selesai dengan baik dalam [seconds]; dibatalkan = prosesnya ikut dihentikan. */
    private suspend fun run(seconds: Int, args: List<String>, f: File): Boolean = withContext(Dispatchers.IO) {
        val bin = PlayerFiles.mpv ?: throw ApiError("Pengolah video tidak ditemukan. Pasang ulang NinoNime.")
        val p = ProcessBuilder(listOf(bin.path) + SAFE + args + listOf("--", f.absolutePath)).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
        try {
            val end = System.nanoTime() + seconds * 1_000_000_000L
            while (p.isAlive) { coroutineContext.ensureActive(); if (System.nanoTime() > end) return@withContext false; delay(40) }
            p.exitValue() == 0
        } finally { p.destroyForcibly() }
    }

    private val FACTS = Regex("NN\\|([0-9.]+)\\|(\\d+)\\|(\\d+)\\|(\\d*)")
}
