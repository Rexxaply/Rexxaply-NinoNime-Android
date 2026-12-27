import com.ninonime.app.data.PixelBlur
import kotlin.math.abs
import kotlin.math.exp
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Blur kartu episode untuk Android 11 ke bawah: harus blur sungguhan, bukan kotak-kotak dari gambar yang dikecilkan. */
class PixelBlurTest {
    private fun gray(v: Int) = (255 shl 24) or (v shl 16) or (v shl 8) or v
    private fun lum(p: Int) = p and 255

    @Test fun flatImageStaysTheSame() {
        val px = IntArray(40 * 30) { 0xFF336699.toInt() }; val want = px.copyOf()
        PixelBlur.blur(px, 40, 30, 8f); assertContentEquals(want, px)      // juga tepinya: tidak menggelap dan tidak tembus
    }

    @Test fun matchesARealGaussian() {
        val w = 120; val h = 9; val sigma = 6f
        val px = IntArray(w * h) { gray(if (it % w < w / 2) 20 else 230) }; PixelBlur.blur(px, w, h, sigma)
        for (x in 0 until w) {
            var sum = 0.0; var k = 0.0
            for (d in -40..40) { val g = exp(-d * d / (2.0 * sigma * sigma)); k += g; sum += g * if ((x + d).coerceIn(0, w - 1) < w / 2) 20 else 230 }
            assertTrue(abs(lum(px[4 * w + x]) - sum / k) <= 5, "kolom $x: ${lum(px[4 * w + x])} seharusnya ${sum / k}")
        }
    }

    @Test fun noBlocksRemain() {
        // papan catur 8 piksel: sesudah blur tidak ada lompatan besar antara piksel bersebelahan
        val w = 160; val h = 90; val px = IntArray(w * h) { gray(if ((it % w / 8 + it / w / 8) % 2 == 0) 0 else 255) }
        PixelBlur.blur(px, w, h, 12f)
        for (y in 0 until h) for (x in 1 until w) assertTrue(abs(lum(px[y * w + x]) - lum(px[y * w + x - 1])) <= 4)
        for (y in 1 until h) for (x in 0 until w) assertTrue(abs(lum(px[y * w + x]) - lum(px[(y - 1) * w + x])) <= 4)
    }

    @Test fun smallAndOddSizesAreFine() {
        for ((w, h) in listOf(1 to 1, 1 to 7, 3 to 2, 5 to 200)) { val px = IntArray(w * h) { gray(it % 256) }; PixelBlur.blur(px, w, h, 20f); assertTrue(px.all { it ushr 24 == 255 }) }
        val one = intArrayOf(gray(9), gray(200)); PixelBlur.blur(one, 2, 1, .2f); assertEquals(listOf(9, 200), one.map(::lum)); PixelBlur.blur(IntArray(0), 0, 0, 5f)
    }
}
