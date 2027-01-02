import com.ninonime.app.data.BotTitles
import kotlin.test.Test
import kotlin.test.assertEquals

/** Judul bertanda kutip di jawaban NinoBot menjadi #Judul. */
class BotTitlesTest {
    @Test fun judulMenjadiTag() {
        assertEquals("Coba #Horimiya (manis), lalu #Naruto Shippuuden. atau #Naruto!" to listOf("Naruto Shippuuden", "Horimiya", "Naruto"), BotTitles.split("Coba \"Horimiya\" (manis), lalu \"Naruto Shippuuden.\" atau \"Naruto\"!"))
        for (s in listOf("Tanpa judul apa pun", "Satu \" saja", "Kosong \"\" dan \"!!\"", "")) assertEquals(s to emptyList(), BotTitles.split(s))
    }
    @Test fun namaUntukDicari() {
        assertEquals(listOf("Signal"), BotTitles.names("Signal (2016)")); assertEquals(listOf("Stranger/Secret Forest", "Stranger", "Secret Forest"), BotTitles.names("Stranger/Secret Forest")); assertEquals(listOf("Sousou no Frieren"), BotTitles.names(" Sousou no Frieren "))
    }
}
