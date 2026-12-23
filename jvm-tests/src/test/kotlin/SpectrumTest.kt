import com.ninonime.app.data.Spectrum
import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SpectrumTest {
    private fun tone(hz: Double, loud: Double = .5, rate: Int = 44100) = Spectrum(rate).of { (loud * sin(2 * PI * hz * it / rate)).toFloat() }
    private fun top(b: FloatArray) = b.indices.maxByOrNull { b[it] }!!

    @Test fun nadaRendahDiPitaAwalNadaTinggiDiPitaAkhir() {
        val low = top(tone(110.0)); val mid = top(tone(1_000.0)); val high = top(tone(9_000.0))
        assertTrue(low < mid && mid < high, "$low $mid $high"); assertTrue(low < 8 && high > 20)
    }
    @Test fun heningBernilaiNol() { val b = Spectrum().of { 0f }; assertEquals(Spectrum.BANDS, b.size); assertTrue(b.all { it == 0f }) }
    @Test fun lebihKerasLebihTinggi() { assertTrue(tone(1_000.0, .5).max() > tone(1_000.0, .02).max()); assertTrue(tone(1_000.0, 1.0).all { it in 0f..1f }) }
}
