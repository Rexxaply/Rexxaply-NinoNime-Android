package com.ninonime.app.data.komik

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import java.net.URI
import java.util.Locale

/**
 * Pembaca Kiryuu, `v8.kiryuu.to` (WordPress; murni, diuji di jvm-tests `KiryuuParserTest`). Info komik dari REST `/wp-json/wp/v2/manga`, urutan
 * katalog dan daftar chapter dari potongan HTML `/wp-admin/admin-ajax.php`, gambar dari halaman bacanya.
 *
 * Id komik = slug, atau nomor WordPress untuk koleksi lama. Id chapter SENGAJA tetap `https://kiryuu.net/manga/<slug>/chapter/<nomor>`
 * ([canon]) apa pun domainnya: alamat aslinya memuat nomor kiriman dan domain yang berganti-ganti, jadi tanda baca dan unduhan akan putus.
 */
object KiryuuParser {
    const val SITE = "https://v8.kiryuu.to"
    private const val ID = "https://kiryuu.net/manga/"
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val SLUG = Regex("^[\\p{L}\\p{N}_%][\\p{L}\\p{N}_%.-]{0,299}$")
    private const val NUM = "\\d{1,6}(?:\\.\\d{1,3})?"
    private val CH_ID = Regex("^manga/([^/]+)/chapter/($NUM)$")
    private val CH_SITE = Regex("^manga/([^/]+)/(([^/]+)\\.\\d+)$")          // chapter-5.1.854991 = chapter 5.1, kiriman 854991
    private val CH_NUM = Regex("^chapter-($NUM)$", RegexOption.IGNORE_CASE)
    private val STATUS = mapOf("ongoing" to "ongoing", "completed" to "completed", "on hiatus" to "hiatus", "hiatus" to "hiatus")

    /** Situs yang dibuka. `kiryuu.io` hanya halaman portal dan `kiryuu.net` sudah tutup; keduanya mungkin masih tersimpan di Panel developer. */
    fun site(configured: String): String {
        val h = runCatching { URI(configured.trim()).host }.getOrNull()?.lowercase()?.removePrefix("www.").orEmpty()
        return if (h.isEmpty() || h == "kiryuu.io" || h == "kiryuu.net") SITE else configured.trim().trimEnd('/')
    }

    private fun path(id: String) = if (id.startsWith("http", true)) runCatching { URI(id.trim()).rawPath }.getOrNull().orEmpty().trim('/') else id.trim('/')

    /** Slug (atau nomor WordPress) dari id komik. Situs sebelumnya kadang menulis slug dua kali ("goblin-slayergoblin-slayer"). */
    fun slug(id: String): String {
        val s = path(id).removePrefix("manga/").substringBefore('/')
        if (!SLUG.matches(s) || ".." in s) throw KomikError("ID Kiryuu tidak valid")
        val half = s.length / 2
        return if (s.length > 7 && s.length % 2 == 0 && !s.all(Char::isDigit) && s.substring(0, half) == s.substring(half)) s.substring(0, half) else s
    }

    /** Id chapter yang tetap, dari bentuk id mana pun yang pernah tersimpan. Yang bukan alamat chapter Kiryuu dikembalikan apa adanya. */
    fun canon(id: String): String {
        val p = path(id); val m = CH_ID.find(p) ?: CH_SITE.find(p)?.takeUnless { id.startsWith(ID) } ?: return id          // yang terakhir: id unggahan kedua dari [chapters]
        val n = if (CH_ID.matches(p)) m.groupValues[2] else CH_NUM.find(m.groupValues[3])?.groupValues?.get(1)
        val s = runCatching { slug(m.groupValues[1]) }.getOrNull() ?: return id
        return ID + s + if (n != null) "/chapter/$n" else "/${m.groupValues[2]}"
    }

    /** Nomor kiriman di akhir alamat halaman baca. */
    fun post(url: String): String = path(url).substringAfterLast('.')

    /** Slug komik dari id chapter. */
    fun chapterSlug(id: String): String = path(id).let { CH_ID.find(it) ?: CH_SITE.find(it) }?.let { slug(it.groupValues[1]) }
        ?: throw KomikError("Alamat chapter Kiryuu tidak valid")

    /** Jalur halaman bacanya bila id-nya sudah memuat nomor kiriman; null = harus dicari di daftar chapter. */
    fun chapterPath(id: String): String? = path(id).takeIf { !CH_ID.matches(it) && CH_SITE.matches(it) }?.let { "/$it/" }

    /** Balasan REST berupa daftar; galat (blocked) bila yang datang bukan JSON (situs berubah, portal, atau halaman tantangan). */
    fun array(text: String): JsonArray = runCatching { json.parseToJsonElement(text) as JsonArray }.getOrNull()
        ?: throw KomikError("Halaman Kiryuu tidak dikenali. Mungkin situsnya berubah.", blocked = true)

    fun nonce(html: String): String = Jsoup.parseBodyFragment(html).selectFirst("input[name=search_nonce]")?.attr("value").orEmpty()
        .ifEmpty { throw KomikError("Katalog Kiryuu tidak bisa dibuka. Mungkin situsnya berubah.", blocked = true) }

    /** Slug di hasil katalog menurut urutannya, dan apakah ada halaman berikutnya. */
    fun cards(html: String): Pair<List<String>, Boolean> {
        val d = Jsoup.parseBodyFragment(html)
        val l = d.select("a[href*=/manga/]").mapNotNull { a -> path(a.attr("href")).split('/').takeIf { it.size == 2 && it[0] == "manga" }?.get(1) }.distinct()
        return l to (d.selectFirst("button:has(svg)") != null)
    }

    private val CARD_CH = Regex("\\bchapter\\s+(\\d+(?:\\.\\d+)?)", RegexOption.IGNORE_CASE)

    /** Nomor chapter terbaru di kartu katalog, menurut slug. Kartu = pembungkus terluar yang hanya memuat satu komik. */
    fun latest(html: String): Map<String, String> {
        fun slugs(e: Element) = e.select("a[href*=/manga/]").mapNotNull { a -> path(a.attr("href")).split('/').takeIf { it.size >= 2 && it[0] == "manga" }?.get(1) }.distinct()
        val out = LinkedHashMap<String, String>()
        for (a in Jsoup.parseBodyFragment(html).select("a[href*=/manga/]")) {
            val slug = slugs(a).singleOrNull() ?: continue
            if (slug in out) continue
            // judulnya sendiri bisa memuat "Chapter 2", jadi tulisan di dalam tautan tidak dihitung
            val card = a.parents().takeWhile { it.normalName() != "body" && slugs(it).size == 1 }.lastOrNull() ?: continue
            card.select("*").firstNotNullOfOrNull { e -> if (e.closest("a[href]")?.let { path(it.attr("href")).count { c -> c == '/' } == 1 } == true) null else CARD_CH.find(e.ownText())?.groupValues?.get(1) }?.let { out[slug] = it }
        }
        return out
    }

    private fun text(s: String) = Parser.unescapeEntities(s, false).trim()
    private fun meta(o: JsonObject, k: String) = o["metadata"].obj()?.get("meta").obj()?.get(k).str().trim()
    private fun tax(o: JsonObject, k: String) = o["metadata"].obj()?.get("tax").arr().mapNotNull { it.obj() }.filter { it["taxonomy"].str() == k }.map { text(it["name"].str()) }.filter { it.isNotEmpty() }.distinct()
    private fun type(o: JsonObject) = tax(o, "type").firstOrNull().orEmpty().lowercase(Locale.ROOT)
    private fun score(o: JsonObject) = meta(o, "score").toDoubleOrNull()?.takeIf { it > 0 && it <= 10 }?.let { String.format(Locale.ROOT, "%.1f", it).removeSuffix(".0") }.orEmpty()
    private fun title(o: JsonObject) = text(o["title"].obj()?.get("rendered").str()).ifEmpty { o["slug"].str() }

    /** Sampul: ukuran sedang bila ada. Aslinya sering 1–2 MB; di daftar ([small]) yang sebesar itu diganti ukuran kecilnya. */
    private fun cover(o: JsonObject, small: Boolean): String {
        val m = o["_embedded"].obj()?.get("wp:featuredmedia").arr().firstOrNull().obj()
        val d = m?.get("media_details").obj(); val sizes = d?.get("sizes").obj()
        fun of(k: String) = sizes?.get(k).obj()?.get("source_url").str()
        val heavy = (d?.get("filesize").str().toLongOrNull() ?: 0L) > 700_000
        return of("large").ifEmpty { of("medium_large") }.ifEmpty { if (small && heavy) of("medium") else "" }
            .ifEmpty { m?.get("source_url").str() }.ifEmpty { meta(o, "thumbnail") }
    }

    /** Info [slugs] dari REST (urutannya acak), dikembalikan menurut urutan katalog. Novel dibuang. [latest] = nomor chapter terbaru per slug. */
    fun list(a: JsonArray, slugs: List<String>, hasNext: Boolean, latest: Map<String, String> = emptyMap()): KomikPageList {
        val by = a.mapNotNull { it.obj() }.associateBy { it["slug"].str() }
        return KomikPageList(slugs.mapNotNull { by[it] }.filter { type(it) != "novel" }.map { o ->
            KomikItem("kiryuu", o["slug"].str(), title(o), cover(o, small = true), type(o), score(o), text(meta(o, "alternative_title")), latest[o["slug"].str()].orEmpty(), tax(o, "genre"))
        }, hasNext)
    }

    private fun norm(s: String) = s.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }.removePrefix("the")

    /** Komik yang slug-nya berganti ("the-x" menjadi "x"): dicocokkan persis lewat slug, judul, atau judul lainnya. */
    fun match(slug: String, found: JsonArray): JsonObject? {
        val want = norm(slug)
        return found.mapNotNull { it.obj() }.firstOrNull { o -> norm(o["slug"].str()) == want || norm(title(o)) == want || text(meta(o, "alternative_title")).split(',').any { norm(it) == want } }
    }

    // "Chapter 639" hanya mengulang nomornya; judul sungguhan ("Chapter 12 - Pertemuan") tetap dipakai
    private val PLAIN = Regex("^(?:.*\\s)?(?:chapter|ch\\.?)\\s*[\\d.]+$", RegexOption.IGNORE_CASE)
    private val ANY_NUM = Regex(NUM)
    private fun label(a: Element) = a.select("span").firstNotNullOfOrNull { s -> s.ownText().trim().takeIf { it.isNotEmpty() } } ?: a.ownText().trim()

    /**
     * Daftar chapter, terbaru di atas. Daftar lengkap situsnya sekitar 4,5 KB per chapter (belasan MB untuk ribuan chapter), jadi [html] boleh
     * hanya bagian atasnya dan sisanya dari [rest]: daftar pilihan chapter yang jauh lebih ringan, tetapi tanpa tanggal.
     */
    fun chapters(html: String, slug: String, site: String, rest: String = ""): List<KomikChapter> {
        val seen = HashSet<String>()
        val all = Jsoup.parseBodyFragment(html).select("a[href*=/manga/]:has(time)") + if (rest.isEmpty()) emptyList() else Jsoup.parseBodyFragment(rest).select("a[href*=/manga/]")
        return all.distinctBy { path(it.attr("href")) }.mapNotNull { a ->
            val p = path(a.attr("href")); val m = CH_SITE.find(p) ?: return@mapNotNull null
            val n = CH_NUM.find(m.groupValues[3])?.groupValues?.get(1)
            // nomor yang sama bisa diunggah dua kali: yang kedua memakai jalur aslinya supaya id-nya tidak kembar
            val id = (if (n != null) "$ID$slug/chapter/$n" else "$ID$slug/${m.groupValues[2]}").takeIf(seen::add) ?: "$ID$slug/${m.groupValues[2]}".takeIf(seen::add) ?: return@mapNotNull null
            KomikChapter(id, n ?: ANY_NUM.find(m.groupValues[3])?.value ?: m.groupValues[3], label(a).takeUnless { PLAIN.matches(it) }.orEmpty(),
                a.selectFirst("time")?.attr("datetime").orEmpty(), "$site/$p/")
        }
    }

    /** [id] = id yang diminta aplikasi (slug atau nomor lama), dipertahankan supaya cocok dengan koleksi dan riwayat. */
    fun detail(id: String, o: JsonObject, chapters: List<KomikChapter>, site: String): KomikDetail {
        val slug = o["slug"].str().ifEmpty { throw KomikError("Seri Kiryuu tidak ditemukan") }
        return KomikDetail(
            "kiryuu", id, title(o), cover(o, small = false), Jsoup.parse(o["content"].obj()?.get("rendered").str()).wholeText().trim(),
            STATUS[tax(o, "status").firstOrNull().orEmpty().lowercase(Locale.ROOT)].orEmpty(), tax(o, "genre").take(8),
            (tax(o, "series-author") + tax(o, "artist")).filter { it != "-" }.distinct().joinToString(", "),
            score(o), "", "$site/manga/$slug/", chapters, null, type = type(o),
        )
    }

    /** Gambar chapter menurut urutan di halaman bacanya (iklan dan logo tidak ikut). */
    fun pages(html: String): List<String> {
        val d = Jsoup.parse(html)
        val l = d.select("section[data-image-data] img").ifEmpty { d.select("img[alt~=(?i)\\bpage \\d+$]") }
            .map { it.attr("data-src").ifBlank { it.attr("src") }.trim() }.filter { it.startsWith("https://") }.map(KomikImg::direct).distinct()
        if (l.isEmpty()) throw KomikError("Chapter ini tidak berisi gambar.")
        return l
    }

    fun filters(a: JsonArray) = KomikFilterData(
        a.mapNotNull { it.obj() }.filter { it["slug"].str().isNotEmpty() && (it["count"].str().toIntOrNull() ?: 0) > 0 }.map { KomikGenre(it["slug"].str(), text(it["name"].str())) }.sortedBy { it.name.lowercase(Locale.ROOT) },
        listOf("ongoing", "completed", "hiatus"), 10,
    )
}
