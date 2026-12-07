import com.ninonime.app.data.source.drama.DramaCountries
import com.ninonime.app.data.source.drama.DramaShelf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DramaCountryTest {
    @Test fun countryKindIsAQueryAndDramaKind() {
        assertEquals("drama-country", DramaShelf.COUNTRY)
        assertTrue(DramaShelf.isQueryKind(DramaShelf.COUNTRY))
        assertTrue(DramaShelf.isDramaKind(DramaShelf.COUNTRY))
        assertNull(DramaShelf.fromKind(DramaShelf.COUNTRY))
    }

    @Test fun flagsComeFromIsoCodes() {
        assertEquals("🇮🇩", DramaCountries.flagOf("ID"))
        assertEquals("🇰🇷", DramaCountries.flagOf("kr"))
        assertEquals("", DramaCountries.flagOf("K"))
        assertEquals("", DramaCountries.flagOf("K1"))
    }

    @Test fun listHasExpectedCountriesInOrder() {
        assertEquals(listOf("ID", "KR", "JP", "US", "IN", "CN", "TH"), DramaCountries.ALL.map { it.code })
        assertEquals("Barat", DramaCountries.byCode("us")?.name)
        assertNull(DramaCountries.byCode("ZZ"))
        assertTrue(DramaCountries.ALL.all { it.flag.isNotEmpty() })
    }

    @Test fun cleanOnlyAcceptsTwoLetters() {
        assertEquals("KR", DramaCountries.clean(" kr "))
        for (bad in listOf("", "K", "KOR", "K1", "K&", "../")) assertNull(DramaCountries.clean(bad), bad)
        assertFalse(DramaCountries.clean("KR&sort=x") != null)
    }

    @Test fun movieBoxNameOnlyForKnownCountries() {
        assertEquals("Indonesia", DramaCountries.movieBoxName("ID"))
        assertEquals("Korea", DramaCountries.movieBoxName(" kr "))
        assertEquals("United States", DramaCountries.movieBoxName("US"))
        assertEquals("Thailand", DramaCountries.movieBoxName("th"))
        assertNull(DramaCountries.movieBoxName("ZZ"))
        assertNull(DramaCountries.movieBoxName("K1"))
        assertTrue(DramaCountries.ALL.all { DramaCountries.movieBoxName(it.code) != null })
    }
}
