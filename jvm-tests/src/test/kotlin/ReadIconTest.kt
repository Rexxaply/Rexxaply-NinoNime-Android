import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Aturan ikon Baca (PRD.md bagian 7.1). */
class ReadIconTest {
    private fun repo(rel: String): File = listOf(File("..", rel), File(rel)).firstOrNull { it.exists() } ?: error("tidak ditemukan: $rel")
    private val ui = repo("app/src/main/java/com/ninonime/app/ui")
    private fun lines() = ui.walkTopDown().filter { it.extension == "kt" && it.name != "NnIcons.kt" }.flatMap { f -> f.readLines().mapIndexed { i, l -> "${f.name}:${i + 1}" to l } }

    @Test fun ikonBukuLamaTidakDipakaiLagi() {
        assertTrue(lines().count() > 1_000)
        assertEquals(emptyList<String>(), lines().filter { (_, l) -> "\"book\"" in l }.map { it.first }.toList())
    }

    @Test fun tombolMembacaTidakMemakaiSegitigaPutar() {
        val read = Regex("\"[^\"]*(Lanjut baca|Mulai baca|Lanjut ke Chapter|Lanjut Ch\\.)[^\"]*\"")
        val bad = ui.walkTopDown().filter { it.extension == "kt" }.flatMap { f ->
            val l = f.readLines()
            l.indices.filter { i -> read.containsMatchIn(l[i]) && (i - 1..i).any { j -> j >= 0 && "get(\"play\"" in l[j] } }.map { "${f.name}:${it + 1}" }
        }.toList()
        assertEquals(emptyList<String>(), bad)
    }
}
