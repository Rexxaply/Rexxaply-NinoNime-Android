package com.ninonime.app.data.source

import com.ninonime.app.data.ContentCategory
import java.util.Locale
import java.util.zip.CRC32

/** Slug kanonis: lowercase, tanpa skema/domain/query/fragment, tanpa garis miring awal/akhir. */
private val SCHEME_HOST_RE = Regex("^https?://[^/]+", RegexOption.IGNORE_CASE)
private val PROTO_REL_HOST_RE = Regex("^//[^/]+")

fun canonicalSlug(raw: String): String = raw.trim()
    .substringBefore('#')
    .substringBefore('?')
    .replace(SCHEME_HOST_RE, "")
    .replace(PROTO_REL_HOST_RE, "")
    .trim('/')
    .lowercase(Locale.ROOT)

/** ID integer stabil berbasis CRC32 atas slug kanonis: `offset + ((crc32 % span).toInt())` (span bawaan 200 juta). */
fun stableId(offset: Int, slug: String, span: Int = 200_000_000): Int {
    val clean = canonicalSlug(slug)
    val crc = CRC32()
    crc.update(clean.toByteArray(Charsets.UTF_8))
    return offset + ((crc.value % span.toLong()).toInt())
}

/**
 * Rentang id per sumber (logika murni, diuji di jvm-tests). Id judul sumber nyata = `stableId(offset, slug)` = offset + (CRC32 % 200 juta),
 * jadi tiap sumber punya rentang sendiri dan sumber sebuah id bisa ditebak dari angkanya. Id di bawah [DRAMA] = MyAnimeList / demo.
 * Offset di tiap `*Source` merujuk ke konstanta di sini supaya tidak pernah berbeda.
 */
object SourceRanges {
    const val SPAN = 200_000_000
    /** Sumber Drama & Film tambahan: tiap sumber punya rentang sendiri, semuanya di bawah [BLURAYUFR]. */
    const val KISSKH = 200_000_000
    const val VIP = 400_000_000
    /** Sumber Drama & Film kedua (BlurayUFR): rentang tepat di bawah [DRAMA]. */
    const val BLURAYUFR = 600_000_000
    const val DRAMA = 800_000_000
    const val KURONIME = 1_000_000_000
    const val ANICHIN = 1_200_000_000
    const val NEKOPOI = 1_400_000_000
    const val ANIMASU = 1_600_000_000
    const val SAMEHADAKU = 1_800_000_000
    /** Rentang sempit untuk sumber Anime cadangan NinoNime 3 (AnimeIndo) & NinoNime 4 (MyNimeku). */
    const val NINO_SPAN = 50_000_000
    const val NINO3 = 2_000_000_000
    const val NINO4 = 2_050_000_000
    /** Rentang sumber Anime cadangan NinoNime 5 (Alqanime). */
    const val ALQANIME = 2_100_000_000
    const val ALQANIME_SPAN = 40_000_000
    /** Rentang sumber utama Drama & Film baru (Tap2Play), tepat di atas Alqanime. */
    const val TAP2PLAY = 2_140_000_000
    const val TAP2PLAY_SPAN = 7_000_000

    class Hit(val sourceId: String, val category: ContentCategory) {
        override fun equals(other: Any?) = other is Hit && other.sourceId == sourceId && other.category == category
        override fun hashCode() = sourceId.hashCode() * 31 + category.hashCode()
        override fun toString() = "$sourceId/$category"
    }

    /** Sumber dari id; null = bukan id sumber nyata (MyAnimeList / demo, atau di luar semua rentang). */
    fun of(id: Int): Hit? = when {
        id < KISSKH -> null
        id < KISSKH + SPAN -> Hit("kisskh", ContentCategory.DRAMA)
        id < VIP -> null
        id < VIP + SPAN -> Hit("vip", ContentCategory.DRAMA)
        id < BLURAYUFR -> null
        id < BLURAYUFR + SPAN -> Hit("blurayufr", ContentCategory.DRAMA)
        id < DRAMA -> null
        id < DRAMA + SPAN -> Hit("drama", ContentCategory.DRAMA)
        id < KURONIME + SPAN -> if (id >= KURONIME) Hit("kuronime", ContentCategory.ANIME) else null
        id < ANICHIN + SPAN -> if (id >= ANICHIN) Hit("anichin", ContentCategory.DONGHUA) else null
        id < NEKOPOI + SPAN -> if (id >= NEKOPOI) Hit("nekopoi", ContentCategory.MATURE) else null
        id < ANIMASU + SPAN -> if (id >= ANIMASU) Hit("animasu", ContentCategory.ANIME) else null
        id < SAMEHADAKU + SPAN -> if (id >= SAMEHADAKU) Hit("samehadaku", ContentCategory.ANIME) else null
        id < NINO3 + NINO_SPAN -> if (id >= NINO3) Hit("nino3", ContentCategory.ANIME) else null
        id < NINO4 + NINO_SPAN -> if (id >= NINO4) Hit("nino4", ContentCategory.ANIME) else null
        id < ALQANIME -> null
        id < ALQANIME + ALQANIME_SPAN -> Hit("alqanime", ContentCategory.ANIME)
        id < TAP2PLAY -> null
        id < TAP2PLAY + TAP2PLAY_SPAN -> Hit("tap2play", ContentCategory.DRAMA)
        else -> null
    }

    /**
     * Pasangan (kategori, sumber) yang dibaca dari server untuk judul [id] harus cocok persis dengan rentang id-nya dan bukan 18+;
     * selain itu data diabaikan (pagar terhadap baris yang salah/diracuni).
     */
    fun consistent(id: Int, category: ContentCategory, sourceId: String): Boolean =
        category != ContentCategory.MATURE && of(id) == Hit(sourceId, category)

    /** Awal rentang id sumber [sourceId] (offset `stableId`), atau null bila tidak dikenal. */
    fun startOf(sourceId: String): Int? = when (sourceId) {
        "kisskh" -> KISSKH; "vip" -> VIP; "blurayufr" -> BLURAYUFR; "drama" -> DRAMA; "kuronime" -> KURONIME; "anichin" -> ANICHIN; "nekopoi" -> NEKOPOI; "animasu" -> ANIMASU; "samehadaku" -> SAMEHADAKU
        "nino3" -> NINO3; "nino4" -> NINO4; "alqanime" -> ALQANIME; "tap2play" -> TAP2PLAY
        else -> null
    }

    /** Lebar rentang id sumber [sourceId] (sumber NinoNime memakai span sempitnya sendiri). */
    fun spanOf(sourceId: String): Int = when (sourceId) {
        "nino3", "nino4" -> NINO_SPAN
        "alqanime" -> ALQANIME_SPAN
        "tap2play" -> TAP2PLAY_SPAN
        else -> SPAN
    }

    private val BRACKET_RE = Regex("""\s*[\[(][^\])]*[\])]\s*""")

    /** Kata kunci pencarian untuk menemukan judul [title] di sumbernya: judul utuh, tanpa tanda kurung/tahun, lalu tiga kata pertama. */
    fun searchQueries(title: String): List<String> {
        val t = title.trim().replace(Regex("""\s+"""), " ")
        if (t.isEmpty()) return emptyList()
        val noBracket = t.replace(BRACKET_RE, " ").trim()
        val head = noBracket.split(' ').take(3).joinToString(" ")
        return listOf(t, noBracket, head).filter { it.length >= 2 }.distinct()
    }
}
