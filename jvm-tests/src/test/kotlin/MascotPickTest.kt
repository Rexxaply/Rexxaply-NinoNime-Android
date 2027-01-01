import com.ninonime.app.data.Mascot
import com.ninonime.app.data.MascotPick
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MascotPickTest {
    @Test fun poseMengikutiPesannya() {
        assertEquals(Mascot.SEARCH, MascotPick.of("search", "Belum ketemu Coba judul lain"))
        assertEquals(Mascot.SEARCH, MascotPick.of("heart", "Tidak ada yang cocok dengan \"x\""))
        assertEquals(Mascot.LOVE, MascotPick.of("heart", "Belum ada yang disimpan Ketuk Simpan di halaman Info anime, nanti muncul di sini."))
        assertEquals(Mascot.EMPTY, MascotPick.of("clock", "Masih kosong Episode yang kamu tonton nanti muncul di sini."))
        assertEquals(Mascot.EMPTY, MascotPick.of("download", "Belum ada unduhan Ketuk ikon unduh di daftar episode, lalu tonton kapan saja."))
        assertEquals(Mascot.PHONE, MascotPick.of("msg", "Belum ada pesan Sapa duluan, yuk."))
        assertEquals(Mascot.TROPHY, MascotPick.of("trophy", "Belum ada peringkat"))
    }

    @Test fun gagalDibedakanPenyebabnya() {
        assertEquals(Mascot.OFFLINE, MascotPick.failed("Koleksi belum bisa dimuat Cek internetmu, lalu coba lagi."))
        assertEquals(Mascot.OFFLINE, MascotPick.failed("HTTP 503", online = false))
        assertEquals(Mascot.FIX, MascotPick.failed("HTTP 503"))
        assertEquals(Mascot.FIX, MascotPick.of("refresh", "New Update belum bisa dimuat Sumbernya tidak menjawab. Coba lagi sebentar lagi."))
    }

    @Test fun setiapJamAdaSalamnya() = (0..23).forEach { MascotPick.greet(it) }

    /** Gambar yang hilang baru ketahuan saat dibuka di PC, jadi diperiksa di sini. */
    @Test fun semuaGambarnyaAda() {
        val dir = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "app/src/main/res/drawable-nodpi") }.firstOrNull { it.isDirectory } ?: return
        for (m in Mascot.entries) assertTrue(File(dir, "${m.file}.webp").isFile, m.file)
    }
}
