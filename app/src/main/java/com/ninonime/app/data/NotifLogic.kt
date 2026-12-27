package com.ninonime.app.data

import com.ninonime.app.data.komik.KomikBackup
import com.ninonime.app.data.komik.KomikLibItem
import com.ninonime.app.data.source.SourceRanges
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/**
 * Satu notifikasi di kotak lonceng. [kind]: "chat" = sebutan/balasan di chat publik ([refId] = id pesannya); "topup" = kabar koin;
 * "ninokuu" = notifikasi dari aplikasi manga Ninokuu (chapter baru, balasan, pengumuman; lihat [comicId], [chapter], [link]);
 * kosong = episode baru / balasan komentar NinoNime. Jenis tak dikenal tetap ditampilkan apa adanya (tidak pernah dibuang).
 */
data class Notif(
    val id: Long, val title: String, val body: String, val animeId: Int?, val episode: Int?, val cover: String, val read: Boolean, val at: Long?,
    val kind: String = "", val refId: Long? = null,
    /** Asal notifikasi ("ninokuu" / "" = NinoNime) + rujukan khusus Ninokuu. */
    val source: String = "", val comicId: String = "", val chapter: String = "", val link: String = "",
) {
    /** Berasal dari Ninokuu (kolom `kind`/`source` dari server, atau baris bertanda komik). */
    val fromNinokuu: Boolean get() = NotifLogic.isNinokuu(this)
}

/** Yang diketahui tentang komik di sebuah notifikasi. Server tidak selalu menyebut sumbernya ([src]), dan push tidak membawa [id]. */
data class ComicAsk(val src: String = "", val id: String = "", val link: String = "", val title: String = "", val body: String = "")

/** Halaman yang dituju sebuah notifikasi. */
sealed interface NotifLink {
    /** Anime, Donghua, atau Drama. [title] kosong bila notifikasinya tidak menyebut judul (mis. balasan komentar). */
    data class Title(val id: Int, val title: String, val cover: String = "") : NotifLink
    data class Comic(val ask: ComicAsk) : NotifLink
}

/** Yang terjadi saat notifikasi diketuk. */
enum class NotifTap { CHAT, ANIME, NINOKUU, NONE }

/** Penguraian & aturan ketuk notifikasi; murni (diuji di jvm-tests). Tidak pernah melempar galat untuk data yang janggal. */
object NotifLogic {
    private fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull
    private fun JsonObject.lng(k: String): Long? = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.let { it.longOrNull ?: it.contentOrNull?.trim()?.toLongOrNull() }
    private fun JsonObject.int(k: String): Int? = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.let { it.intOrNull ?: it.contentOrNull?.trim()?.toIntOrNull() }
    private fun JsonObject.bool(k: String): Boolean = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.let { it.booleanOrNull ?: (it.contentOrNull?.lowercase() == "true") } ?: false

    private fun iso(s: String?): Long? = s?.takeIf { it.isNotBlank() }?.let { t ->
        runCatching { java.time.OffsetDateTime.parse(t).toInstant().toEpochMilli() }.getOrNull()
            ?: runCatching { java.time.LocalDate.parse(t.take(10)).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrNull()
    }

    /** Alamat gambar hanya https (gambar lain dibuang supaya tidak memuat sumber tak aman). */
    private fun https(u: String?) = u?.trim()?.takeIf { it.startsWith("https://") }.orEmpty()

    /** Satu baris `items` dari nn_notifs; null hanya bila bukan objek. Field kosong/tak dikenal diberi nilai aman. */
    fun parse(o: JsonObject?): Notif? {
        o ?: return null
        val source = o.str("source").orEmpty().trim().lowercase()
        val kind = o.str("kind").orEmpty().trim().lowercase().ifEmpty { if (source == "ninokuu") "ninokuu" else "" }
        val title = o.str("title").orEmpty().trim().take(200)
        val body = o.str("body").orEmpty().trim().take(500)
        return Notif(
            id = o.lng("id") ?: 0L, title = title.ifEmpty { if (kind == "ninokuu" || source == "ninokuu") "Ninokuu" else "Notifikasi" }, body = body,
            animeId = o.int("anime_id"), episode = o.int("episode"), cover = https(o.str("cover")), read = o.bool("read"),
            at = iso(o.str("created_at")), kind = kind, refId = o.lng("ref_id"),
            source = source, comicId = o.str("comic_id").orEmpty(), chapter = o.str("chapter").orEmpty().take(40), link = o.str("link").orEmpty().take(600),
        )
    }

    fun isNinokuu(n: Notif) = n.kind == "ninokuu" || n.source == "ninokuu"

    /** Ninokuu dan chat tidak pernah membuka halaman Info anime (id-nya bukan anime NinoNime); hanya notifikasi anime asli yang membukanya. */
    fun tap(n: Notif): NotifTap = when {
        isNinokuu(n) -> NotifTap.NINOKUU
        n.kind == "chat" -> NotifTap.CHAT
        n.animeId != null && n.animeId > 0 -> NotifTap.ANIME
        else -> NotifTap.NONE
    }

    /** Kategori judul [id] menurut rentangnya; null = tidak boleh dibuka dari notifikasi (bukan id judul, atau 18+). */
    fun titleCategory(id: Int): ContentCategory? {
        if (id <= 0) return null
        val hit = SourceRanges.of(id) ?: return if (id < SourceRanges.KISSKH) ContentCategory.ANIME else null
        return hit.category.takeIf { it != ContentCategory.MATURE }
    }

    /** Halaman yang dituju notifikasi di kotak lonceng; null = tidak ada (chat, koin, pengumuman). */
    fun link(n: Notif): NotifLink? = when (tap(n)) {
        // hanya kabar episode yang judulnya nama anime; "Rani membalas komentarmu" bukan
        NotifTap.ANIME -> n.animeId?.takeIf { titleCategory(it) != null }?.let { NotifLink.Title(it, if (n.episode != null) n.title else "", n.cover) }
        NotifTap.NINOKUU -> ComicAsk(n.source, n.comicId, n.link, n.title, n.body).takeIf { it.id.isNotBlank() || fromLink(it.link) != null }?.let { NotifLink.Comic(it) }
        else -> null
    }

    /**
     * Halaman yang dituju notifikasi sistem, dari isi intent-nya ([get] = nilai sebagai teks): buatan aplikasi ("push_...") atau isi mentah FCM
     * bila sistem yang menampilkannya. Aplikasi lain bisa mengirim intent apa pun, jadi yang janggal menjadi null.
     */
    fun link(get: (String) -> String?): NotifLink? {
        fun s(own: String, raw: String, max: Int) = (get(own) ?: get(raw)).orEmpty().trim().take(max)
        val kind = s("push_kind", "kind", 40).lowercase()
        val title = s("push_title", "title", 200)
        if (kind == "ninokuu") return NotifLink.Comic(ComicAsk(s("push_source", "source", 40), s("push_comic", "comic_id", 600), s("push_link", "link", 600), title, s("push_body", "body", 500)))
        val id = s("push_anime", "anime_id", 20).toLongOrNull()?.takeIf { it in 1..Int.MAX_VALUE }?.toInt() ?: return null
        return if (titleCategory(id) == null) null else NotifLink.Title(id, if (kind == "info") "" else title)
    }

    private val LINK = Regex("""#/(?:detail|komik|comic)/([a-z]+)/([^?#]+)""")
    /** Tautan Ninokuu "#/detail/komiku/one-piece" → sumber dan id komiknya. */
    private fun fromLink(link: String): Pair<String, String>? = LINK.find(link)?.let { m ->
        runCatching { java.net.URLDecoder.decode(m.groupValues[2].replace("+", "%2B"), "UTF-8") }.getOrNull()?.trim('/', ' ')?.takeIf { it.isNotEmpty() }?.let { m.groupValues[1] to it }
    }
    private val UUID_ID = Regex("""[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}""", RegexOption.IGNORE_CASE)

    /**
     * Sumber dan id komik di notifikasi. Berurutan: yang disebut jelas ([sources] = sumber yang ada di aplikasi), bentuk idnya, lalu Koleksi
     * [lib] (notifikasi hanya untuk komik di Koleksi). null = belum pasti, mis. judul yang sama disimpan dari dua sumber.
     */
    fun comicOf(ask: ComicAsk, sources: Set<String>, lib: List<KomikLibItem>): Pair<String, String>? {
        fromLink(ask.link)?.takeIf { it.first in sources }?.let { return it }
        val src = ask.src.lowercase(); val id = ask.id.trim()
        if (id.isEmpty()) {
            val t = KomikBackup.normQ(ask.title.removePrefix("Ninokuu · ")); if (t.isEmpty()) return null
            val same = lib.filter { it.src in sources && KomikBackup.normQ(it.title) == t }
            return (same.filter { it.notify }.ifEmpty { same }).singleOrNull()?.let { it.src to it.id }
        }
        if (id.any { it.isISOControl() }) return null
        if (src in sources) return src to id
        if (UUID_ID.matches(id) && "shinigami" in sources) return "shinigami" to id
        if (id.startsWith("https://")) return if (id.startsWith("https://komiku.org/") && "komiku" in sources) "komiku" to id else null
        return lib.filter { it.id == id && it.src in sources }.let { l -> l.firstOrNull { it.notify } ?: l.firstOrNull() }?.let { it.src to it.id }
    }

    /** Teks singkat saat notifikasi Ninokuu diketuk (Mode Baca belum dirilis → hanya info; sudah dibuka → arahkan ke Mode Baca). */
    fun ninokuuHint(n: Notif, readModeOpen: Boolean): String {
        val what = n.chapter.takeIf { it.isNotBlank() }?.let { "chapter $it" } ?: "kabar"
        return if (readModeOpen) "Buka Mode Baca (Ninokuu) untuk melihat $what." else "Ini $what dari Ninokuu. Buka aplikasi Ninokuu untuk melihatnya."
    }

    /** Id notifikasi sistem untuk notifikasi Ninokuu (id server NEGATIF): rentang 0x4E4B0000.. supaya tidak bentrok dengan notifikasi anime/pembaruan. */
    fun systemId(serverId: Long): Int = 0x4E4B0000 + (Math.abs(serverId) % 0xFFFF).toInt()

    /** Batas pop-up sekali periksa (sisanya tetap ada di kotak lonceng) dan ukuran ingatan id yang sudah pernah dimunculkan. */
    const val POPUP_MAX = 3
    const val SEEN_MAX = 300

    /**
     * Notifikasi Ninokuu yang perlu dimunculkan sebagai pop-up sistem: `kind = ninokuu`, BELUM dibaca, dan id-nya belum ada di [seen]
     * (himpunan id, BUKAN "id terbesar", karena id Ninokuu negatif). Terbaru dulu, paling banyak [POPUP_MAX]. [firstRun] (belum pernah ada
     * ingatan) → tidak ada pop-up sama sekali (hanya mencatat), supaya notifikasi lama tidak membanjir saat pertama kali.
     * Notifikasi anime NinoNime tidak ikut: itu sudah dikirim lewat push FCM.
     */
    fun popupCandidates(items: List<Notif>, seen: Set<Long>, firstRun: Boolean): List<Notif> =
        if (firstRun) emptyList()
        else items.filter { isNinokuu(it) && !it.read && it.id !in seen }.sortedByDescending { it.at ?: 0L }.take(POPUP_MAX)

    /** Ingatan baru: id yang sudah ada + SEMUA notifikasi Ninokuu di daftar saat ini (yang tak dimunculkan karena batas pun dianggap terlihat), dipangkas ke [SEEN_MAX] terbaru. */
    fun nextSeen(items: List<Notif>, seen: Set<Long>): Set<Long> {
        val fresh = items.filter { isNinokuu(it) }.sortedByDescending { it.at ?: 0L }.map { it.id }
        return (fresh + seen.toList()).distinct().take(SEEN_MAX).toSet()
    }

    fun encodeSeen(s: Set<Long>): String = s.joinToString(",")
    fun decodeSeen(raw: String?): Set<Long> = raw.orEmpty().split(',').mapNotNull { it.trim().toLongOrNull() }.toSet()

    /** Judul pop-up Ninokuu: awalan "Ninokuu · " (tanpa dobel bila judul sudah memuatnya). */
    fun popupTitle(n: Notif): String = if (n.title.startsWith("Ninokuu", ignoreCase = true)) n.title else "Ninokuu · ${n.title}"
}
