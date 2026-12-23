package com.ninonime.app.ui.screens

import android.content.Context
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.RectF
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import com.ninonime.app.R

/**
 * Bingkai "Sovereign": semua gambar adalah WebP animasi transparan di res/raw (dibuat lewat tools/sovereign), berjalan penuh di HP, nol egress.
 * Avatar: kanvas 256, lubang foto r=60. Bubble chat: 3 lapis (frame 9-slice, orn tetap, fx diisi menutup). Label rank: 3-slice.
 * Semua digambar dengan batas drawable tetap (0,0,w,h) lalu diatur lewat matriks kanvas, supaya satu instance aman dipakai berkali-kali.
 * Hanya Android 9+ (ImageDecoder); di bawahnya aplikasi memakai cincin polos.
 */
internal object Sov {
    val supported get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P

    private val AV_RANK = intArrayOf(R.raw.sov_av_r1, R.raw.sov_av_r2, R.raw.sov_av_r3, R.raw.sov_av_r4, R.raw.sov_av_r5, R.raw.sov_av_r6, R.raw.sov_av_r7, R.raw.sov_av_r8)
    private val AV_SHOP = mapOf(
        "sov_01" to R.raw.sov_av_s01,
        "sov_02" to R.raw.sov_av_s02,
        "sov_03" to R.raw.sov_av_s03,
        "sov_04" to R.raw.sov_av_s04,
        "sov_05" to R.raw.sov_av_s05,
        "sov_06" to R.raw.sov_av_s06,
        "sov_07" to R.raw.sov_av_s07,
        "sov_08" to R.raw.sov_av_s08,
        "sov_09" to R.raw.sov_av_s09,
        "sov_10" to R.raw.sov_av_s10,
        "sov_11" to R.raw.sov_av_s11,
        "sov_12" to R.raw.sov_av_s12,
        "sov_13" to R.raw.sov_av_s13,
        "sov_14" to R.raw.sov_av_s14,
        "sov_15" to R.raw.sov_av_s15,
        "sov_16" to R.raw.sov_av_s16,
        "sov_17" to R.raw.sov_av_s17,
        "sov_18" to R.raw.sov_av_s18,
        "sov_19" to R.raw.sov_av_s19,
        "sov_20" to R.raw.sov_av_s20,
    )
    private val LABEL = intArrayOf(
        R.raw.sov_lb_r1, R.raw.sov_lb_r2, R.raw.sov_lb_r3, R.raw.sov_lb_r4,
        R.raw.sov_lb_r5, R.raw.sov_lb_r6, R.raw.sov_lb_r7, R.raw.sov_lb_r8,
        R.raw.sov_lb_s01, R.raw.sov_lb_s02, R.raw.sov_lb_s03, R.raw.sov_lb_s04,
        R.raw.sov_lb_s05, R.raw.sov_lb_s06, R.raw.sov_lb_s07, R.raw.sov_lb_s08,
        R.raw.sov_lb_s09, R.raw.sov_lb_s10, R.raw.sov_lb_s11, R.raw.sov_lb_s12,
        R.raw.sov_lb_s13, R.raw.sov_lb_s14, R.raw.sov_lb_s15, R.raw.sov_lb_s16,
        R.raw.sov_lb_s17, R.raw.sov_lb_s18, R.raw.sov_lb_s19, R.raw.sov_lb_s20,
    )
    private val CHAT_FRAME = intArrayOf(
        R.raw.sov_cf_r1, R.raw.sov_cf_r2, R.raw.sov_cf_r3, R.raw.sov_cf_r4,
        R.raw.sov_cf_r5, R.raw.sov_cf_r6, R.raw.sov_cf_r7, R.raw.sov_cf_r8,
        R.raw.sov_cf_s01, R.raw.sov_cf_s02, R.raw.sov_cf_s03, R.raw.sov_cf_s04,
        R.raw.sov_cf_s05, R.raw.sov_cf_s06, R.raw.sov_cf_s07, R.raw.sov_cf_s08,
        R.raw.sov_cf_s09, R.raw.sov_cf_s10, R.raw.sov_cf_s11, R.raw.sov_cf_s12,
        R.raw.sov_cf_s13, R.raw.sov_cf_s14, R.raw.sov_cf_s15, R.raw.sov_cf_s16,
        R.raw.sov_cf_s17, R.raw.sov_cf_s18, R.raw.sov_cf_s19, R.raw.sov_cf_s20,
    )
    private val CHAT_ORN = intArrayOf(
        0, 0, 0, R.raw.sov_co_r4,
        R.raw.sov_co_r5, R.raw.sov_co_r6, R.raw.sov_co_r7, R.raw.sov_co_r8,
        R.raw.sov_co_s01, R.raw.sov_co_s02, R.raw.sov_co_s03, R.raw.sov_co_s04,
        R.raw.sov_co_s05, R.raw.sov_co_s06, R.raw.sov_co_s07, R.raw.sov_co_s08,
        R.raw.sov_co_s09, R.raw.sov_co_s10, R.raw.sov_co_s11, R.raw.sov_co_s12,
        R.raw.sov_co_s13, R.raw.sov_co_s14, R.raw.sov_co_s15, R.raw.sov_co_s16,
        R.raw.sov_co_s17, R.raw.sov_co_s18, R.raw.sov_co_s19, R.raw.sov_co_s20,
    )
    private val CHAT_FX = intArrayOf(
        0, 0, 0, R.raw.sov_cx_r4,
        R.raw.sov_cx_r5, R.raw.sov_cx_r6, R.raw.sov_cx_r7, R.raw.sov_cx_r8,
        R.raw.sov_cx_s01, R.raw.sov_cx_s02, R.raw.sov_cx_s03, R.raw.sov_cx_s04,
        R.raw.sov_cx_s05, R.raw.sov_cx_s06, R.raw.sov_cx_s07, R.raw.sov_cx_s08,
        R.raw.sov_cx_s09, R.raw.sov_cx_s10, R.raw.sov_cx_s11, R.raw.sov_cx_s12,
        R.raw.sov_cx_s13, R.raw.sov_cx_s14, R.raw.sov_cx_s15, R.raw.sov_cx_s16,
        R.raw.sov_cx_s17, R.raw.sov_cx_s18, R.raw.sov_cx_s19, R.raw.sov_cx_s20,
    )
    val theme = SovTheme.all

    /** 0..7 = tema rank, 8..27 = tema bingkai toko sov_01..sov_20. */
    const val COUNT = SovTheme.COUNT
    fun shopId(i: Int) = "sov_%02d".format(i - 7)
    fun themeOf(frame: String): Int = if (frame.startsWith("sov_")) 7 + (frame.drop(4).toIntOrNull() ?: 0) else -1

    const val AV = 256f
    const val AV_HOLE = 60f
    fun avScale() = AV / (2f * AV_HOLE)

    /** Id bingkai toko (kolom id di nn_frame_shop). */
    val shopIds: Set<String> get() = AV_SHOP.keys
    fun avatarRes(frame: String, tier: Int): Int = AV_SHOP[frame] ?: AV_RANK[tier.coerceIn(0, 7)]
    fun labelRes(tier: Int) = LABEL[tier.coerceIn(0, COUNT - 1)]
    fun chatFrameRes(tier: Int) = CHAT_FRAME[tier.coerceIn(0, COUNT - 1)]
    fun chatOrnRes(tier: Int) = CHAT_ORN[tier.coerceIn(0, COUNT - 1)]
    fun chatFxRes(tier: Int) = CHAT_FX[tier.coerceIn(0, COUNT - 1)]

    private val cache = HashMap<Int, Drawable?>()
    /** [w]x[h] = ukuran piksel asli gambar; dipakai sebagai batas tetap supaya tidak terpengaruh kerapatan layar. */
    fun load(ctx: Context, res: Int, w: Int, h: Int): Drawable? {
        if (res == 0 || !supported) return null
        // Hasil gagal (berkas raw kosong/rusak) juga disimpan, supaya tidak dicoba decode ulang tiap frame; pemanggil tinggal memakai cincin polos.
        if (cache.containsKey(res)) return cache[res]
        val d = runCatching {
            // WebP animasi → AnimatedImageDrawable; WebP satu frame (mis. permata/ornamen tetap) → BitmapDrawable. Keduanya dipakai sama.
            ImageDecoder.decodeDrawable(ImageDecoder.createSource(ctx.applicationContext.resources, res)).also {
                it.setBounds(0, 0, w, h)
                if (it is AnimatedImageDrawable) { it.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE; it.start() }
            }
        }.getOrNull()
        cache[res] = d
        return d
    }

    /** Gambar potongan [sx0,sy0,sx1,sy1] dari drawable ke [dst], diregangkan memenuhi dst. */
    fun patch(cv: Canvas, d: Drawable, sx0: Float, sy0: Float, sx1: Float, sy1: Float, dst: RectF) {
        if (dst.width() <= 0f || dst.height() <= 0f) return
        val sx = dst.width() / (sx1 - sx0); val sy = dst.height() / (sy1 - sy0)
        cv.save(); cv.clipRect(dst.left - .5f, dst.top - .5f, dst.right + .5f, dst.bottom + .5f)   // tumpang tindih 0,5 px agar tidak ada garis tipis antar potongan
        cv.translate(dst.left - sx0 * sx, dst.top - sy0 * sy); cv.scale(sx, sy)
        d.draw(cv); cv.restore()
    }

    /** Avatar: bingkai di atas foto; [holeR] = jari-jari foto (px), pusat = tengah area. */
    fun drawAvatar(s: DrawScope, ctx: Context, res: Int, holeR: Float): Boolean {
        val d = load(ctx, res, 256, 256) ?: return false
        val half = holeR * avScale(); val c = s.center
        s.drawIntoCanvas { cv -> patch(cv.nativeCanvas, d, 0f, 0f, AV, AV, RectF(c.x - half, c.y - half, c.x + half, c.y + half)) }
        return true
    }

    /** Tiga potongan mendatar: ujung kiri/kanan tetap (cap px sumber, skala k), tengah diregangkan. [canvasW]x[canvasH] = ukuran gambar sumber. */
    fun threeSlice(cv: Canvas, d: Drawable, canvasW: Float, canvasH: Float, cap: Float, dst: RectF, k: Float) {
        val cw = cap * k
        patch(cv, d, 0f, 0f, cap, canvasH, RectF(dst.left, dst.top, dst.left + cw, dst.bottom))
        patch(cv, d, cap, 0f, canvasW - cap, canvasH, RectF(dst.left + cw, dst.top, dst.right - cw, dst.bottom))
        patch(cv, d, canvasW - cap, 0f, canvasW, canvasH, RectF(dst.right - cw, dst.top, dst.right, dst.bottom))
    }

    /** Sembilan potongan untuk bingkai bubble (kanvas 560x210, plat di x56 y42 448x147). */
    fun nineSlice(cv: Canvas, d: Drawable, dst: RectF, k: Float) {
        val xs = floatArrayOf(0f, CL, CH_W - CL, CH_W); val ys = floatArrayOf(0f, CT, CH_H - CB, CH_H)
        val dx = floatArrayOf(dst.left, dst.left + CL * k, dst.right - CL * k, dst.right)
        val dy = floatArrayOf(dst.top, dst.top + CT * k, dst.bottom - CB * k, dst.bottom)
        for (j in 0..2) for (i in 0..2) patch(cv, d, xs[i], ys[j], xs[i + 1], ys[j + 1], RectF(dx[i], dy[j], dx[i + 1], dy[j + 1]))
    }
    const val CH_W = SovTheme.CH_W; const val CH_H = SovTheme.CH_H; const val CL = SovTheme.CL; const val CT = SovTheme.CT; const val CB = SovTheme.CB
    const val PX = SovTheme.PX; const val PY = SovTheme.PY; const val PW = SovTheme.PW; const val PH = SovTheme.PH

    /** Gambar tetap (tidak diregangkan): potongan sumber [sx0..sy1] ditaruh sehingga titik sumber (ax,ay) jatuh di (px,py), skala k. */
    fun crop(cv: Canvas, d: Drawable, sx0: Float, sy0: Float, sx1: Float, sy1: Float, ax: Float, ay: Float, px: Float, py: Float, k: Float) {
        val l = px + (sx0 - ax) * k; val t = py + (sy0 - ay) * k
        patch(cv, d, sx0, sy0, sx1, sy1, RectF(l, t, l + (sx1 - sx0) * k, t + (sy1 - sy0) * k))
    }

    /** Lapisan isi menutup (cover) seluruh [dst], memakai area plat sumber. */
    fun cover(cv: Canvas, d: Drawable, dst: RectF) {
        val s = maxOf(dst.width() / PW, dst.height() / PH)
        val w = PW * s; val h = PH * s; val cx = dst.centerX(); val cy = dst.centerY()
        cv.save(); cv.clipRect(dst)
        patch(cv, d, PX, PY, PX + PW, PY + PH, RectF(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2))
        cv.restore()
    }
}
