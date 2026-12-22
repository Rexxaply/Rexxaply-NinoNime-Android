import com.ninonime.app.data.source.drama.SeriesBasePolicy
import kotlin.test.Test
import kotlin.test.assertEquals

class SeriesBasePolicyTest {
    @Test fun configuredFirstThenDefault() {
        assertEquals(
            listOf("https://tv13.lk21official.cc", "https://tv1.nontondrama.vip"),
            SeriesBasePolicy.bases("https://tv13.lk21official.cc", "https://tv1.nontondrama.vip"),
        )
    }

    @Test fun slashAndDuplicateCleaned() {
        assertEquals(
            listOf("https://tv1.nontondrama.vip"),
            SeriesBasePolicy.bases("https://tv1.nontondrama.vip/", "https://tv1.nontondrama.vip"),
        )
    }

    @Test fun blankOrNonHttpConfiguredSkipped() {
        assertEquals(listOf("https://tv1.nontondrama.vip"), SeriesBasePolicy.bases("", "https://tv1.nontondrama.vip"))
        assertEquals(listOf("https://tv1.nontondrama.vip"), SeriesBasePolicy.bases("tv13.lk21official.cc", "https://tv1.nontondrama.vip"))
    }
}
