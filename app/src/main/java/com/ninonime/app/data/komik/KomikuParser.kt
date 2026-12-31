package com.ninonime.app.data.komik

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.net.URI
import java.util.Locale

/**
 * Pembaca API JSON `komiku.to` (murni, diuji di jvm-tests `KomikuParserTest`). Situs lama `komiku.org` (WordPress, daftar chapter di HTML) sudah
 * dialihkan ke sini; halaman HTML barunya hanya memuat 60 chapter, jadi semuanya dibaca dari `/api/...`.
 *
 * Id komik dan chapter TETAP berbentuk alamat lama (`https://komiku.org/manga/<slug>/`, `https://komiku.org/<slug>-chapter-<n>/`) supaya favorit,
 * riwayat, unduhan, dan web Ninokuu yang sudah menyimpannya tidak terputus. Yang dibuka di jaringan selalu alamat baru.
 */
object KomikuParser {
    const val SITE = "https://komiku.to"
    private const val ID_ROOT = "https://komiku.org"
    private val HOST = Regex("(^|\\.)komiku\\.(org|to|id)$", RegexOption.IGNORE_CASE)
    private val SLUG = Regex("^[\\p{L}\\p{N}_%.-]{1,300}$")
    // "…-chapter-393", "…-chapter-01-1" (lama, 1.1), "…-chapter-92.2" (baru), "…-chapter-12-bahasa-indonesia"
    private val CHAPTER = Regex("^(.+)-chapter-0*(\\d+)(?:[.-](\\d+))?(?:-\\D.*)?$", RegexOption.IGNORE_CASE)
    private val TYPES = setOf("manga", "manhwa", "manhua")

    /** Situs yang dibuka. Alamat lama yang masih tersimpan di Panel developer dialihkan ke [SITE] (komiku.org hanya pengalih). */
    fun site(configured: String): String = if (configured.isBlank() || configured.trimEnd('/').endsWith("komiku.org", true)) SITE else configured.trimEnd('/')

    /** Bagian alamat sesudah domain; null bila [id] alamat dari situs lain. Slug telanjang juga diterima. */
    private fun path(id: String): String? {
        if (!id.startsWith("http", true)) return id.trim('/')
        val u = runCatching { URI(id.trim()) }.getOrNull() ?: return null
        return if (HOST.containsMatchIn(u.host.orEmpty())) u.rawPath.orEmpty().trim('/') else null
    }

    fun slug(id: String): String? = path(id)?.removePrefix("manga/")?.takeIf { SLUG.matches(it) && ".." !in it }
    fun id(slug: String) = "$ID_ROOT/manga/$slug/"

    /** (slug, nomor) dari id chapter bentuk lama maupun baru: "92-2" dan "92.2" sama-sama 92.2. */
    fun chapterRef(id: String): Pair<String, String>? {
        val m = path(id)?.let { CHAPTER.find(it) } ?: return null
        val s = m.groupValues[1].takeIf { SLUG.matches(it) && ".." !in it } ?: return null
        return s to m.groupValues[2] + m.groupValues[3].let { if (it.isEmpty()) "" else ".$it" }
    }
    fun chapterId(slug: String, number: String) = "$ID_ROOT/$slug-chapter-${number.replace('.', '-')}/"

    // ---- slug lama → slug situs baru (aturan yang sama dipakai server `ninokuu-api` ≥ 1.9.6)
    private const val SLUG_MAX = 100
    private fun cut(s: String) = s.take(SLUG_MAX).trimEnd('-')
    private fun norm(s: String) = s.lowercase(Locale.ROOT).replace(Regex("%[0-9a-f]{2}"), "").replace(Regex("-{2,}"), "-").trim('-')

    /**
     * Slug yang mungkin dipakai situs baru untuk slug lama, paling mungkin di depan. Situs baru membuang huruf ber-%XX, memotong slug di 100 huruf,
     * dan membuang tambahan: "komik-one-piece-indo" → "one-piece", "manga-one-punch-man" → "one-punch-man".
     */
    fun guesses(slug: String): List<String> {
        val n = norm(slug)
        val a = n.replaceFirst(Regex("^(komik|manga|manhwa|manhua)-"), "")
        val b = a.replaceFirst(Regex("-(bahasa-indonesia|sub-indo|indonesia|indo|id)$"), "")
        return listOf(n, b, a).map(::cut).filter { it.isNotEmpty() }.distinct()
    }

    // kata yang penulisannya mungkin berubah di situs baru: "cant" → "can-t", "demons" → "demon-s", "10000" → "10-000"
    private val SHAKY = Regex("^(im|ive|youre|dont|cant|wont|ill|id)$|\\d|^.{2,}s$")

    /** Kata kunci untuk mencari judul yang slugnya tidak bisa ditebak: tiga kata berurutan terpanjang, lalu satu kata terpanjang. */
    fun words(slug: String): List<String> {
        val runs = mutableListOf(mutableListOf<String>())
        for (w in cut(norm(slug)).split('-')) if (SHAKY.containsMatchIn(w)) runs += mutableListOf<String>() else runs.last() += w
        val three = runs.flatMap { if (it.size <= 3) listOf(it) else it.windowed(3) }.maxByOrNull { r -> r.sumOf { it.length } }.orEmpty()
        val one = runs.flatten().maxByOrNull { it.length }.orEmpty()
        return listOf(three.joinToString(" "), one).filter { it.length >= 3 }.distinct()
    }

    private fun flat(s: String) = s.lowercase(Locale.ROOT).filter { it in 'a'..'z' || it in '0'..'9' }

    /** Slug di hasil cari [o] yang benar-benar komik [slug]: sama persis tanpa tanda hubung (slug sangat panjang boleh terpotong di salah satu sisi). */
    fun match(slug: String, o: JsonObject): String? {
        val want = flat(cut(norm(slug)))
        fun same(x: String) = x.isNotEmpty() && (x == want || minOf(x.length, want.length) >= 70 && (x.startsWith(want) || want.startsWith(x)))
        return o["items"].arr().firstNotNullOfOrNull { e ->
            val c = e.obj() ?: return@firstNotNullOfOrNull null
            c["slug"].str().takeIf { it.isNotEmpty() && (same(flat(it)) || same(flat(c["title"].str()))) }
        }
    }

    private fun num(e: JsonElement?): String = e.str().removeSuffix(".0")
    private fun type(o: JsonObject): String = o["type"].obj()?.get("slug").str().lowercase(Locale.ROOT).takeIf { it in TYPES }.orEmpty()
    private fun status(o: JsonObject): String = o["status"].obj()?.get("slug").str().lowercase(Locale.ROOT)
    /** Sampul paling lebar yang tersedia ("w250", "w640", …). */
    private fun cover(o: JsonObject): String = o["thumbnail"].obj()?.get("variants").obj()
        ?.maxByOrNull { (k, _) -> k.filter(Char::isDigit).toIntOrNull() ?: 0 }?.value.str().takeIf { it.startsWith("https://") }.orEmpty()

    private fun unknown(): Nothing = throw KomikError("Jawaban Komiku tidak dikenali. Mungkin situsnya berubah.", blocked = true)

    /** Daftar atau hasil cari. Pencarian di situs tidak mengenal jenis dan status, jadi disaring lagi di sini. */
    fun list(o: JsonObject, type: String = "", status: String = ""): KomikPageList {
        if (o["items"] !is JsonArray) unknown()
        val items = o["items"].arr().mapNotNull { e ->
            val c = e as? JsonObject ?: return@mapNotNull null
            val s = c["slug"].str(); val t = c["title"].str()
            if (s.isEmpty() || t.isEmpty() || type.isNotEmpty() && type(c) != type || status.isNotEmpty() && status(c) != status) null
            else KomikItem("komiku", id(s), t, cover(c), type(c), "", c["alt_titles"].arr().joinToString(", ") { it.str() },
                num(c["latest_chapter"].obj()?.get("number")), c["genres"].names())
        }.distinctBy { it.id }
        val page = o["page"].str().toLongOrNull() ?: 1; val per = o["per_page"].str().toLongOrNull() ?: 0; val total = o["total"].str().toLongOrNull() ?: 0
        return KomikPageList(items, page * per < total)
    }

    /** Daftar chapter, terbaru di atas. [slug] = slug komiknya di situs baru. */
    fun chapters(slug: String, o: JsonObject, site: String): List<KomikChapter> {
        if (o["chapters"] !is JsonArray) unknown()
        return o["chapters"].arr().mapNotNull { e ->
            val c = e as? JsonObject ?: return@mapNotNull null
            val n = num(c["number"]); if (n.toDoubleOrNull() == null) return@mapNotNull null
            KomikChapter(chapterId(slug, n), n, if (c["is_premium"].str() == "true") "Premium" else "", c["published_at"].str(), "$site/$slug-chapter-$n")
        }.distinctBy { it.id }.sortedByDescending { it.ch.toDouble() }
    }

    /** [id] = id yang diminta (tetap dipakai walau slugnya sudah berganti di situs baru). [chapters] null = hanya info komiknya. */
    fun detail(id: String, o: JsonObject, chapters: JsonObject?, site: String): KomikDetail {
        val c = o["comic"].obj() ?: unknown()
        val s = c["slug"].str().ifEmpty { unknown() }
        return KomikDetail(
            "komiku", id, c["title"].str(), cover(c), c["synopsis"].str().trim(), status(c),
            c["genres"].arr().mapNotNull { g -> g.obj()?.get("name").str().ifEmpty { null } }.distinct().take(8),
            "", "", c["stats"].obj()?.get("views_total").str(), "$site/manga/$s",
            chapters?.let { chapters(s, it, site) }.orEmpty(), null, type = type(c),
        )
    }

    fun pages(o: JsonObject): List<String> {
        if (o["pages"] !is JsonArray) unknown()
        val l = o["pages"].arr().mapNotNull { p -> p.obj()?.get("src").str().takeIf { it.startsWith("https://") } }.distinct()
        if (l.isEmpty()) throw KomikError(if (o["is_premium"].str() == "true") "Chapter ini khusus anggota premium Komiku." else "Chapter ini tidak berisi gambar.")
        return l
    }

    /**
     * Genre dari `/api/taxonomies`. Situsnya punya genre kembar ("Romance" = `romance` dan `romance-2`): dijadikan satu pilihan, dan karena
     * beberapa slug berarti ATAU, id gabungannya bisa langsung dikirim. Karena itu pula hanya satu genre yang bisa dipilih sekaligus.
     */
    fun filters(a: JsonArray): KomikFilterData {
        val terms = a.firstOrNull { it.obj()?.get("key").str() == "genre" }.obj()?.get("terms").arr().mapNotNull { it.obj() }
            .filter { it["slug"].str().isNotEmpty() && it["object_count"].str() != "0" }
        if (terms.isEmpty()) unknown()
        val genres = terms.groupBy { it["name"].str().trim().lowercase(Locale.ROOT) }.values
            .map { g -> KomikGenre(g.joinToString(",") { it["slug"].str() }, g[0]["name"].str().trim()) }.sortedBy { it.name.lowercase(Locale.ROOT) }
        return KomikFilterData(genres, listOf("ongoing", "completed", "hiatus"), 1)
    }
}
