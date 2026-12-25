import com.ninonime.app.data.source.SourceBlock
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SourceBlockTest {
    @Test fun statusCodes() {
        for (c in listOf(403, 429, 451, 503)) assertTrue(SourceBlock.isBlocked(c), "$c")
        for (c in listOf(0, 200, 404, 500)) assertFalse(SourceBlock.isBlocked(c), "$c")
    }

    @Test fun challengePageIsRecognisedByTitleOnly() {
        assertTrue(SourceBlock.isChallenge("<!DOCTYPE html><html lang=\"en-US\"><head><title>Just a moment...</title>"))
        assertTrue(SourceBlock.isChallenge("<html><head><title>Attention Required! | Cloudflare</title>"))
        // situs sehat di belakang Cloudflare juga memuat skrip ini
        assertFalse(SourceBlock.isChallenge("<title>Full List - MyNimeku</title><script src=\"/cdn-cgi/challenge-platform/scripts/jsd/main.js\"></script>"))
        assertFalse(SourceBlock.isChallenge("{\"title\":\"Just a moment\"}"))
    }
}
