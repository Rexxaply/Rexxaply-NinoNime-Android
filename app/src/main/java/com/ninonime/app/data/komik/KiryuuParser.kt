package com.ninonime.app.data.komik

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.jsoup.Jsoup
import java.net.URI
import java.util.Locale

/**
 * Pembaca halaman `kiryuu.net` (Laravel + Inertia; murni, diuji di jvm-tests `KiryuuParserTest`). Setiap halaman membawa datanya sebagai JSON di
 * atribut `data-page`. Id sama dengan yang dibuat server `ninokuu-api`: komik = slug, chapter = `<situs>/manga/<slug>/chapter/<nomor>`.
 */
object KiryuuParser {
    const val SITE = "https://kiryuu.net"
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val SLUG = Regex("^[\\p{L}\\p{N}_%][\\p{L}\\p{N}_%.-]{0,299}$")
    private val CHAPTER = Regex("^manga/([^/]+)/chapter/(\\d{1,6}(?:\\.\\d{1,3})?)$")
    private val STATUS = mapOf("ongoing" to "ongoing", "completed" to "completed", "tamat" to "completed", "end" to "completed", "on hiatus" to "hiatus", "hiatus" to "hiatus")

    private fun path(id: String) = if (id.startsWith("http", true)) runCatching { URI(id.trim()).rawPath }.getOrNull().orEmpty().trim('/') else id.trim('/')

    fun slug(id: String): String {
        val s = path(id).removePrefix("manga/").substringBefore('/')
        if (s.isNotEmpty() && s.all(Char::isDigit)) throw KomikError("Komik Kiryuu ini berasal dari situs lama. Cari lagi judulnya di Kiryuu.")
        if (!SLUG.matches(s) || ".." in s) throw KomikError("ID Kiryuu tidak valid")
        return s
    }

    /** Alamat halaman baca di [site] untuk id chapter dari domain mana pun. */
    fun chapterUrl(id: String, site: String): String {
        val m = CHAPTER.find(path(id)) ?: throw KomikError("Alamat chapter Kiryuu tidak valid")
        return "$site/manga/${slug(m.groupValues[1])}/chapter/${m.groupValues[2]}"
    }

    /** Data halaman; galat (blocked) bila bentuk halamannya berubah atau yang datang halaman tantangan. */
    fun props(html: String): JsonObject {
        val d = Jsoup.parse(html)
        val raw = d.selectFirst("#app[data-page]")?.attr("data-page") ?: d.selectFirst("script[data-page]")?.data()
        return runCatching { (json.parseToJsonElement(raw!!) as JsonObject)["props"].obj() }.getOrNull()
            ?: throw KomikError("Halaman Kiryuu tidak dikenali. Mungkin situsnya berubah.", blocked = true)
    }

    private fun type(o: JsonObject) = o["type"].str().lowercase(Locale.ROOT)
    private fun score(o: JsonObject) = o["rating"].str().toDoubleOrNull()?.takeIf { it > 0 && it <= 10 }?.let { String.format(Locale.ROOT, "%.1f", it).removeSuffix(".0") }.orEmpty()

    fun list(props: JsonObject): KomikPageList {
        val m = props["mangas"].obj()
        if (m?.get("data") !is JsonArray) throw KomikError("Halaman Kiryuu tidak dikenali. Mungkin situsnya berubah.", blocked = true)
        val items = m["data"].arr().mapNotNull { it.obj() }.filter { it["slug"].str().isNotEmpty() && type(it) != "novel" }.map { o ->
            KomikItem("kiryuu", o["slug"].str(), o["title"].str().ifEmpty { o["slug"].str() }, o["poster"].str(), type(o), score(o), o["alternative_titles"].str())
        }.distinctBy { it.id }
        return KomikPageList(items, m["next_page_url"].str().isNotEmpty())
    }

    // "Lookism Chapter 639" hanya mengulang nomornya; judul sungguhan ("Chapter 12 - Pertemuan") tetap dipakai
    private val PLAIN = Regex("^(?:.*\\s)?(?:chapter|ch\\.?)\\s*[\\d.]+$", RegexOption.IGNORE_CASE)

    fun detail(props: JsonObject, site: String): KomikDetail {
        val m = props["manga"].obj() ?: throw KomikError("Seri Kiryuu tidak ditemukan")
        val slug = m["slug"].str().ifEmpty { throw KomikError("Seri Kiryuu tidak ditemukan") }
        val chapters = m["chapters"].arr().mapNotNull { e ->
            val c = e.obj() ?: return@mapNotNull null
            val n = c["chapter_number"].str().removeSuffix(".0"); if (n.toDoubleOrNull() == null) return@mapNotNull null
            val url = "$site/manga/$slug/chapter/$n"
            KomikChapter(url, n, c["title"].str().trim().takeUnless { PLAIN.matches(it) }.orEmpty(), c["created_at"].str(), url)
        }.distinctBy { it.id }
        return KomikDetail(
            "kiryuu", slug, m["title"].str().ifEmpty { slug }, m["poster"].str(), m["synopsis"].str().trim(),
            STATUS[m["status"].str().trim().lowercase(Locale.ROOT)].orEmpty(),
            m["genres"].arr().mapNotNull { it.obj()?.get("name").str().ifEmpty { null } }.distinct().take(8),
            listOf(m["author"].str(), m["artist"].str()).map { it.trim() }.filter { it.isNotEmpty() && it != "-" }.distinct().joinToString(", "),
            score(m), m["views_count"].str(), "$site/manga/$slug", chapters, null, type = type(m),
        )
    }

    /** Gambar chapter menurut urutannya. `r2_url` = salinan cepat, `image_path` = asalnya (dipakai situs bila salinannya kosong). */
    fun pages(props: JsonObject, site: String): List<String> {
        val c = props["chapter"].obj() ?: throw KomikError("Chapter Kiryuu tidak ditemukan")
        val l = c["images"].arr().mapNotNull { it.obj() }.sortedBy { it["order"].str().toDoubleOrNull() ?: 0.0 }.mapNotNull { x ->
            val raw = x["r2_url"].str().ifBlank { x["image_path"].str() }.trim()
            runCatching { URI(site).resolve(raw).toString() }.getOrNull()?.takeIf { raw.isNotEmpty() && it.startsWith("https://") }?.let(KomikImg::direct)
        }.distinct()
        if (l.isEmpty()) throw KomikError("Chapter ini tidak berisi gambar.")
        return l
    }
}
