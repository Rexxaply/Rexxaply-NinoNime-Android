package com.ninonime.desktop.images

import com.ninonime.app.data.ApiError
import com.ninonime.app.data.BannerRules
import java.io.File

/** Membuat banner video siap unggah dari video pilihan, dengan aturan yang sama dengan HP. */
internal object BannerCut {
    /** Hasil di atas 15 MB diulang dengan mutu lebih rendah, paling banyak tiga kali. */
    suspend fun make(f: File, v: VideoFacts, startMs: Long, endMs: Long, panX: Float, panY: Float, to: File): File {
        var bps = BannerRules.targetBps(v.info, endMs - startMs)
        repeat(4) {
            to.delete()
            if (!VideoTool.banner(f, v, startMs, endMs, panX, panY, bps, to)) throw ApiError("Video belum berhasil diproses. Coba video lain.")
            if (to.length() <= BannerRules.MAX_BYTES) return to
            bps = BannerRules.lower(bps, to.length())
        }
        to.delete(); throw ApiError("Hasil masih di atas 15 MB. Pilih bagian yang lebih pendek.")
    }
}
