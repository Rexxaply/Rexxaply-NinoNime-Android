package com.ninonime.app.data.source.kuronime

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/**
 * Pembaca data halaman Kuronime baru (Inertia/Svelte SSR): datanya JSON di `<script data-page="app" type="application/json">`.
 * Berkas MURNI (tanpa Android/Jsoup), dites di jvm-tests.
 */
object KuronimeJson {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val SCRIPT_RE = Regex("""<script[^>]*\bdata-page=["']app["'][^>]*>(.*?)</script>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val DIV_RE = Regex("""<div[^>]*\bid=["']app["'][^>]*\bdata-page=(["'])(.*?)\1""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val NS_RE = Regex("""data-key-namespace=["']([^"']+)["']""")
    private val PREFIX_RE = Regex("""data-cookie-prefix=["']([^"']+)["']""")
    private val EP_TAIL_RE = Regex("""-episode-\d+.*$""", RegexOption.IGNORE_CASE)

    data class Card(
        val slug: String, val title: String, val href: String, val poster: String, val type: String, val year: Int?,
        val released: Int?, val total: Int?, val ongoing: Boolean, val views: Long,
        /** Hanya kartu "episode terbaru" Beranda: nomor episode dan gambar kecilnya. */
        val episode: Int? = null, val thumbnail: String = "",
    ) {
        /** Jalur seri kanonis `/anime/<slug>/` (kartu episode terbaru: slug seri diturunkan dari slug episode). */
        val seriesPath: String get() = seriesPathOf(href.ifEmpty { slug })
    }

    data class Pager(val page: Int, val lastPage: Int, val total: Int) { val hasNext get() = page < lastPage }
    data class Ep(val number: Int, val title: String, val href: String, val filler: Boolean)
    data class Named(val label: String, val href: String)
    data class Detail(
        val slug: String, val title: String, val poster: String, val banner: String, val type: String, val year: Int?,
        val released: Int?, val total: Int?, val description: String, val english: String, val japanese: String,
        val synonyms: List<String>, val duration: String, val aired: String, val status: String, val score: Double?,
        val genres: List<String>, val studios: List<String>, val premiered: String,
    )
    data class Sched(val airsAt: String, val title: String, val href: String, val episode: Int?)

    /** Objek `props` dari HTML halaman, atau null bila bukan halaman data-page. */
    fun props(html: String): JsonObject? = root(html)?.get("props") as? JsonObject

    private fun root(html: String): JsonObject? {
        val raw = SCRIPT_RE.find(html)?.groupValues?.get(1)?.trim()
            ?: DIV_RE.find(html)?.groupValues?.get(2)?.let { unescape(it) }
            ?: return null
        return runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull()
    }

    /** Versi aset Inertia (`version` di akar data-page), untuk header `X-Inertia-Version`; kosong bila tak ada. */
    fun inertiaVersion(html: String): String = (root(html)?.get("version") as? JsonPrimitive)?.contentOrNull.orEmpty()

    fun keyNamespace(html: String): String = NS_RE.find(html)?.groupValues?.get(1) ?: KuronimeCrypto.DEFAULT_NS
    fun cookiePrefix(html: String): String = PREFIX_RE.find(html)?.groupValues?.get(1) ?: "__Host-kucinghitam"

    fun seriesPathOf(hrefOrSlug: String): String {
        val clean = hrefOrSlug.trim().substringBefore('#').substringBefore('?').trimEnd('/')
        val slug = if (clean.contains("/anime/")) clean.substringAfter("/anime/").substringBefore('/')
        else EP_TAIL_RE.replace(clean.substringAfterLast('/'), "")
        return "/anime/${slug.lowercase()}/"
    }

    /** Daftar kartu: kunci `anime` bila ada; selain itu array objek pertama yang berciri kartu (slug+href) di props. */
    fun cardsOf(props: JsonObject): List<Card> {
        val arr = (props["anime"] as? JsonArray) ?: props.values.firstOrNull { isCardArray(it) } as? JsonArray ?: return emptyList()
        return cards(arr)
    }

    fun cards(arr: JsonArray): List<Card> = arr.mapNotNull { card(it as? JsonObject) }

    fun card(o: JsonObject?): Card? {
        o ?: return null
        val href = o.str("href")
        val slug = o.str("slug").ifEmpty { href.trimEnd('/').substringAfterLast('/') }
        val title = o.str("title")
        if (title.isEmpty() || (slug.isEmpty() && href.isEmpty())) return null
        val eps = o["episodes"] as? JsonObject
        return Card(
            slug = slug, title = title, href = href, poster = o.str("poster"), type = o.str("type"), year = o.int("year"),
            released = eps?.int("released"), total = eps?.int("total"), ongoing = o.bool("isOngoing"),
            views = o.dbl("views")?.toLong() ?: 0L, episode = o.int("episode"), thumbnail = o.str("thumbnail"),
        )
    }

    fun pager(props: JsonObject): Pager? {
        val p = props["pagination"] as? JsonObject ?: return null
        val page = p.int("page") ?: return null
        return Pager(page, p.int("lastPage") ?: page, p.int("total") ?: 0)
    }

    /** Nilai terpilih sebuah saringan yang dipantulkan server (`filters.values.<key>`), untuk memeriksa saringan benar-benar dipakai. */
    fun filterEcho(props: JsonObject, key: String): List<String> {
        val v = ((props["filters"] as? JsonObject)?.get("values") as? JsonObject)?.get(key) ?: return emptyList()
        return when (v) {
            is JsonArray -> v.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            is JsonPrimitive -> listOfNotNull(v.contentOrNull?.takeIf { it.isNotEmpty() })
            else -> emptyList()
        }
    }

    fun detail(props: JsonObject): Detail? {
        val a = props["anime"] as? JsonObject ?: return null
        val eps = a["episodes"] as? JsonObject
        val syn = (a["synonyms"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()
        return Detail(
            slug = a.str("slug"), title = a.str("title").ifEmpty { return null }, poster = a.str("poster"), banner = a.str("banner"),
            type = a.str("type"), year = a.int("year"), released = eps?.int("released"), total = eps?.int("total"),
            description = a.str("description"), english = a.str("english"), japanese = a.str("japanese"), synonyms = syn,
            duration = a.str("duration"), aired = a.str("aired"), status = a.str("status"), score = a.dbl("score"),
            genres = labels(a["genres"]), studios = labels(a["studios"]), premiered = a.str("premiered"),
        )
    }

    fun episodes(props: JsonObject): List<Ep> = (props["episodes"] as? JsonArray).orEmpty().mapNotNull { e ->
        val o = e as? JsonObject ?: return@mapNotNull null
        val href = o.str("href").ifEmpty { return@mapNotNull null }
        val n = o.dbl("number")?.toInt() ?: return@mapNotNull null
        Ep(n, o.str("title"), href, o.bool("filler"))
    }

    /** Slug episode untuk URL stream: `episode.slug`, kalau tak ada dari href. */
    fun episodeSlug(props: JsonObject): String {
        val e = props["episode"] as? JsonObject ?: return ""
        return e.str("slug").ifEmpty { e.str("href").trimEnd('/').substringAfterLast('/') }
    }

    fun schedule(props: JsonObject): List<Sched> = (props["schedule"] as? JsonArray).orEmpty().flatMap { d ->
        ((d as? JsonObject)?.get("entries") as? JsonArray).orEmpty().mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val title = o.str("title").ifEmpty { return@mapNotNull null }
            Sched(o.str("airsAt"), title, o.str("href"), o.int("episode"))
        }
    }

    // ---- balasan stream terdekripsi ----

    data class StreamInfo(val url: String, val expiresAt: Long?, val waiting: Boolean, val reason: String, val mirrors: List<String>, val pixeldrain: List<String> = emptyList())

    fun streamInfo(plain: String): StreamInfo? {
        val o = runCatching { json.parseToJsonElement(plain) as? JsonObject }.getOrNull() ?: return null
        val mirrors = (o["mirrors"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.str("name")?.ifEmpty { null } }
        // `mirrors[{host,name,sources:[{label}]}]`: tanpa URL; URL-nya diminta per label lewat POST /mirror
        val pixeldrain = (o["mirrors"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
            .filter { it.str("host").equals("pixeldrain", true) }
            .flatMap { m -> (m["sources"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.str("label")?.ifEmpty { null } } }
            .distinct()
        return StreamInfo(o.str("url"), o["expiresAt"]?.let { (it as? JsonPrimitive)?.longOrNull }, o.bool("isWaiting"), o.str("reason"), mirrors, pixeldrain)
    }

    private val PIXELDRAIN_RE = Regex("""^https://pixeldrain\.(?:com|net|dev)/(?:u|e|api/file)/([A-Za-z0-9_-]+)""", RegexOption.IGNORE_CASE)

    /** Balasan /mirror terdekripsi `{"url":"https://pixeldrain.com/u/<id>?embed"}` → alamat berkas langsung; null bila bentuk lain. */
    fun pixeldrainFile(plain: String): String? {
        val o = runCatching { json.parseToJsonElement(plain) as? JsonObject }.getOrNull() ?: return null
        val id = PIXELDRAIN_RE.find(o.str("url"))?.groupValues?.get(1) ?: return null
        return "https://pixeldrain.com/api/file/$id"
    }

    /** Isi body respons `{"v":1,"k":..,"n":..,"c":..}`; null bila bukan bentuk itu. */
    fun envelope(body: String): Triple<String, String, String>? {
        val o = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return null
        val k = o.str("k"); val n = o.str("n"); val c = o.str("c")
        return if (k.isEmpty() || n.isEmpty() || c.isEmpty()) null else Triple(k, n, c)
    }

    /** Decode HANYA urutan %XX → UTF-8; `+` tetap `+` (URLDecoder mengubahnya jadi spasi dan merusak token base64 Laravel). */
    fun percentDecode(s: String): String {
        if (!s.contains('%')) return s
        val out = java.io.ByteArrayOutputStream(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            val h = if (c == '%' && i + 2 < s.length) s.substring(i + 1, i + 3).toIntOrNull(16) else null
            if (h != null) { out.write(h); i += 3 } else { out.write(c.toString().toByteArray(Charsets.UTF_8)); i++ }
        }
        return String(out.toByteArray(), Charsets.UTF_8)
    }

    // ---- util ----
    private fun isCardArray(e: JsonElement): Boolean {
        val first = (e as? JsonArray)?.firstOrNull() as? JsonObject ?: return false
        return first.containsKey("href") && first.containsKey("title")
    }
    private fun labels(e: JsonElement?): List<String> = (e as? JsonArray).orEmpty().mapNotNull {
        when (it) { is JsonObject -> it.str("label"); is JsonPrimitive -> it.contentOrNull.orEmpty(); else -> "" }.ifEmpty { null }
    }
    private fun JsonObject.str(k: String): String = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull.orEmpty().trim()
    private fun JsonObject.dbl(k: String): Double? = (this[k] as? JsonPrimitive)?.let { it.doubleOrNull ?: it.contentOrNull?.toDoubleOrNull() }
    private fun JsonObject.int(k: String): Int? = dbl(k)?.toInt()
    private fun JsonObject.bool(k: String): Boolean = (this[k] as? JsonPrimitive)?.booleanOrNull ?: false

    private fun unescape(s: String) = s.replace("&quot;", "\"").replace("&#039;", "'").replace("&#39;", "'")
        .replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
}
