import com.ninonime.app.data.MatureGuard
import kotlin.test.Test
import kotlin.test.assertEquals

class MatureGuardTest {
    @Test fun `anak sekolah dan di bawah umur selalu ditolak`() {
        for (t in listOf("Schoolgirl Story", "schoolgirl-story-episode-1", "Cerita Siswi", "Murid Baru", "High School Days", "Judul [SMA]")) assertEquals(true, MatureGuard.blocked(t), t)
        assertEquals(true, MatureGuard.blocked("Judul biasa", listOf("Romance", "Schoolgirl")))
        assertEquals(true, MatureGuard.blocked("Judul biasa", listOf("School Life")))
        assertEquals(true, MatureGuard.blocked("Judul biasa", text = "Tokohnya masih di bawah umur."))
    }

    @Test fun `judul dewasa biasa tetap tampil`() {
        for (t in listOf("Malam Panjang di Kota Neon", "Office Romance", "Kisah Dewasa Kafe Senja", "")) assertEquals(false, MatureGuard.blocked(t), t)
        assertEquals(false, MatureGuard.blocked("Judul", listOf("Action", "Romance", "Harem", "Vanilla"), "Dua rekan kerja kantor."))
    }
}
