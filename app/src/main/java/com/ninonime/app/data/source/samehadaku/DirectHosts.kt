package com.ninonime.app.data.source.samehadaku

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URI
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.Locale

/**
 * Direct Server dari blok unduhan Samehadaku untuk tiga host: Gofile, Krakenfiles, Acefile (MediaFire ada di [MediaFire]).
 * Murni Jsoup + kotlinx.serialization + Kotlin (tanpa API Android); jaringan lewat [Net] supaya bisa diuji di JVM dengan balasan tiruan.
 */
internal object DirectHosts {
    enum class Host(val label: String) { GOFILE("Gofile"), KRAKEN("Krakenfiles"), ACE("Acefile") }

    /** Satu tautan blok unduhan. [url] sudah dinormalkan; [res] mis. "720p" (kosong bila tak diketahui). */
    data class Item(val host: Host, val url: String, val res: String, val mkv: Boolean, val hevc: Boolean) {
        /** Label resolusi seperti MediaFire: "720p", "720p MKV", "1080p x265". */
        val quality: String get() = label(res, mkv, hevc)
    }

    /** Hasil ekstraksi satu tautan. [isEmbed] true = halaman pemutar (WebView), bukan URL berkas. */
    data class Out(val url: String, val quality: String, val headers: Map<String, String>, val isEmbed: Boolean = false, val pairUrl: String = "")

    interface Net {
        /** GET teks; melempar galat bila HTTP bukan 2xx (404 = file mati). */
        suspend fun get(url: String, headers: Map<String, String> = emptyMap()): String
        suspend fun postForm(url: String, fields: Map<String, String>, headers: Map<String, String> = emptyMap()): String
    }

    const val UA = "Mozilla/5.0 (Linux; Android 14; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val RES_RE = Regex("""(?<![0-9])(2160p|1440p|1080p|720p|480p|360p|240p)(?![A-Za-z0-9])""", RegexOption.IGNORE_CASE)
    private val HEVC_RE = Regex("""x\.?265|hevc|h[._ -]?265""", RegexOption.IGNORE_CASE)
    private val ARCHIVE_HINT_RE = Regex("""\(\s*(?:rar|zip|7z|7zip)\s*\)""", RegexOption.IGNORE_CASE)
    private val ARCHIVE_SLUG_RE = Regex("""[-_.](rar|zip|7z|7zip)$""", RegexOption.IGNORE_CASE)
    private val VIDEO_EXT = setOf("mp4", "mkv", "webm", "m4v")
    private val ID_RE = Regex("""^[A-Za-z0-9_-]{4,40}$""")

    fun label(res: String, mkv: Boolean, hevc: Boolean): String =
        listOf(res, if (mkv) "MKV" else "", if (hevc) "x265" else "").filter { it.isNotEmpty() }.joinToString(" ").ifEmpty { "Direct" }

    // ------------------------------------------------------------------ Parser blok unduhan

    /**
     * Menilai satu `href`. Hanya tiga host yang diterima; shortener/safelink (ouo.io dll.), folder tanpa id, dan arsip (slug berakhiran
     * -rar/-zip/-7z) ditolak. Mengembalikan (host, alamat baku) atau null. Alamat baku: `https://gofile.io/d/{id}`,
     * `https://krakenfiles.com/view/{hash}/file.html` (juga menerima `/embed-video/{hash}`), `https://acefile.co/f/{id}`.
     */
    fun classify(href: String): Pair<Host, String>? {
        val u = runCatching { URI(href.trim()) }.getOrNull() ?: return null
        val scheme = u.scheme?.lowercase(Locale.ROOT)
        if (scheme != "http" && scheme != "https") return null
        val host = u.host?.lowercase(Locale.ROOT)?.removePrefix("www.") ?: return null
        val seg = u.rawPath.orEmpty().split('/').filter { it.isNotEmpty() }
        return when (host) {
            "gofile.io" -> if (seg.size >= 2 && seg[0] == "d" && ID_RE.matches(seg[1])) Host.GOFILE to "https://gofile.io/d/${seg[1]}" else null
            "krakenfiles.com" -> if (seg.size >= 2 && (seg[0] == "view" || seg[0] == "embed-video") && ID_RE.matches(seg[1])) Host.KRAKEN to "https://krakenfiles.com/view/${seg[1]}/file.html" else null
            "acefile.co" -> {
                val id = if (seg.size >= 2 && (seg[0] == "f" || seg[0] == "player")) seg[1] else return null
                if (!ID_RE.matches(id)) return null
                if (seg.size >= 3 && ARCHIVE_SLUG_RE.containsMatchIn(seg[2])) return null
                Host.ACE to "https://acefile.co/f/$id"
            }
            else -> null
        }
    }

    private fun struck(a: Element): Boolean = a.parents().plus(a).any { e ->
        e.tagName() in setOf("s", "del", "strike") || e.attr("style").contains("line-through", true) || e.className().contains("line-through", true)
    }

    /**
     * Tautan tiga host dari halaman episode/movie. Layout `div.download-eps` (judul `p b` = MP4|MKV|x265; `ul > li` = `strong` resolusi +
     * `.download-eps-links a`) dibaca dulu; bila tak ada hasil (tema lain), SEMUA `a[href]` di halaman dibaca dengan resolusi/format
     * dicari dari baris (`li`/`tr`/kotak) dan judul terdekat di atasnya. Bercoret & berlabel (RAR|ZIP|7Z) dilewati.
     * Urutan: H.264 dulu (MP4 sebelum MKV), x265 terakhir; di dalamnya resolusi tertinggi dulu.
     */
    fun parse(doc: Document): List<Item> {
        val out = ArrayList<Item>()
        val seen = HashSet<String>()
        fun add(a: Element, res: String, heading: String) {
            if (struck(a)) return
            if (ARCHIVE_HINT_RE.containsMatchIn(a.text()) || ARCHIVE_HINT_RE.containsMatchIn(a.attr("title"))) return
            val (host, url) = classify(a.absUrl("href").ifEmpty { a.attr("href") }) ?: return
            if (!seen.add(url)) return
            val slug = a.attr("href").lowercase(Locale.ROOT)
            val h = heading.uppercase(Locale.ROOT)
            val mkv = h.contains("MKV") || (h.isBlank() && host == Host.ACE && slug.endsWith("mkv"))   // judul blok menentukan; slug hanya cadangan
            out += Item(host, url, res.ifEmpty { RES_RE.find(slug)?.value?.lowercase(Locale.ROOT).orEmpty() }, mkv, HEVC_RE.containsMatchIn(heading) || (host == Host.ACE && HEVC_RE.containsMatchIn(slug)))
        }
        for (block in doc.select("div.download-eps")) {
            val heading = block.selectFirst("p b")?.text().orEmpty().ifEmpty { block.selectFirst("p")?.text().orEmpty() }
            for (li in block.select("ul > li")) {
                val res = MediaFire.resolutionOf(li.selectFirst("strong")?.text().orEmpty())
                for (a in li.select(".download-eps-links a[href]").ifEmpty { li.select("a[href]") }) add(a, res, heading)
            }
        }
        if (out.isEmpty()) {
            for (a in doc.select("a[href*=gofile.io], a[href*=krakenfiles.com], a[href*=acefile.co]")) {
                val row = a.closest("li, tr") ?: a.parent()
                val res = MediaFire.resolutionOf(row?.selectFirst("strong, b, span.res, .quality")?.text().orEmpty())
                    .ifEmpty { RES_RE.find(row?.text().orEmpty())?.value?.lowercase(Locale.ROOT).orEmpty() }
                add(a, res, headingAbove(a))
            }
        }
        return out.sortedWith(compareBy({ if (it.hevc) 1 else 0 }, { if (it.mkv) 1 else 0 }, { -(it.res.dropLast(1).toIntOrNull() ?: 0) }))
    }

    /** Judul format (MP4/MKV/x265) terdekat di atas tautan: teks saudara sebelumnya, naik tingkat demi tingkat. */
    private fun headingAbove(a: Element): String {
        var e: Element? = a
        var hops = 0
        while (e != null && hops < 6) {
            var s = e.previousElementSibling()
            while (s != null) {
                val t = s.text()
                if (t.length < 40 && Regex("""MKV|MP4|x\.?265|hevc""", RegexOption.IGNORE_CASE).containsMatchIn(t)) return t
                s = s.previousElementSibling()
            }
            e = e.parent(); hops++
        }
        return ""
    }

    /**
     * Batasi per host: [plain] tautan H.264 pertama + [hevc] tautan x265 pertama, supaya waktu muat tetap pendek. Acefile memakai batas lebih
     * longgar ([ACE_PLAIN] + [ACE_HEVC]): di episode lama hanya SEBAGIAN berkas yang punya mirror pemutar (mis. Sasaki to Pii-chan S1 Ep 1:
     * cuma MKV 1080p dari 11 berkas), dan berkas tanpa mirror langsung selesai setelah SATU permintaan (`DUAR=false`). Dulu hanya 3 MP4 + 1 x265
     * yang dicoba, persis yang semuanya terlindungi, sehingga MKV 1080p yang bisa diputar tak pernah disentuh.
     */
    fun pick(items: List<Item>, plain: Int = 3, hevc: Int = 1): List<Item> =
        Host.values().flatMap { h ->
            val p = if (h == Host.ACE) ACE_PLAIN else plain
            val x = if (h == Host.ACE) ACE_HEVC else hevc
            items.filter { it.host == h }.let { l -> l.filter { !it.hevc }.take(p) + l.filter { it.hevc }.take(x) }
        }
    const val ACE_PLAIN = 8
    const val ACE_HEVC = 3

    // ------------------------------------------------------------------ Gofile

    /**
     * Gofile: (1) token tamu = `POST https://api.gofile.io/accounts` (cadangan `GET /createAccount`) -> `data.token`; dipakai bersama
     * semua tautan Gofile dalam satu pemuatan daftar server. (2) `GET https://api.gofile.io/contents/{id}` dengan `Authorization: Bearer`
     * dan token situs (`X-Website-Token` + `wt`); beberapa cara token situs dicoba berurutan sampai `status == "ok"`. (3) Pilih berkas
     * video (.mp4/.mkv, terbesar) dari `data.children` / `data.contents`; `link`-nya hanya bisa diunduh dengan `Cookie: accountToken=<token>`,
     * jadi header itu ikut dikembalikan ke ExoPlayer.
     */
    class Gofile(private val net: Net, private val now: () -> Long = { System.currentTimeMillis() / 1000 }) {
        private val lock = Mutex()
        private var token: String? = null
        private var wtScraped: String? = null
        private var wtTried = false

        private suspend fun guestToken(): String? = lock.withLock {
            token?.let { return it }
            val t = runCatching { tokenFrom(net.postForm("https://api.gofile.io/accounts", emptyMap(), mapOf("Origin" to "https://gofile.io", "Referer" to "https://gofile.io/"))) }.getOrNull()
                ?: runCatching { tokenFrom(net.get("https://api.gofile.io/createAccount", mapOf("Origin" to "https://gofile.io"))) }.getOrNull()
            token = t
            t
        }

        private fun tokenFrom(body: String): String? {
            val o = json.parseToJsonElement(body).jsonObject
            if (o["status"].str() != "ok") return null
            return (o["data"] as? JsonObject)?.get("token").str().ifEmpty { null }
        }

        /** Token situs hasil pindai `global.js` (`appdata.wt = "..."`); null bila tidak ditemukan. Dicoba sekali per sesi. */
        private suspend fun scrapedWt(): String? = lock.withLock {
            if (!wtTried) {
                wtTried = true
                wtScraped = runCatching {
                    val js = net.get("https://gofile.io/dist/js/global.js", mapOf("Referer" to "https://gofile.io/"))
                    Regex("""(?:appdata\.wt|\bwt)\s*[=:]\s*["']([A-Za-z0-9]{6,})["']""").find(js)?.groupValues?.get(1)
                }.getOrNull()
            }
            wtScraped
        }

        suspend fun extract(item: Item): List<Out> {
            val id = item.url.substringAfterLast('/')
            val tk = guestToken() ?: return emptyList()
            val api = "https://api.gofile.io/contents/$id"
            val hash = websiteToken(UA, "en-US", tk, now() / 14400)
            // (wt, kirim sebagai) berurutan: hash terkini -> hasil pindai global.js -> konstanta lama
            val attempts = listOf<suspend () -> String?>({ hash }, { scrapedWt() }, { "4fd6sg89d7s6" })
            for (a in attempts) {
                val wt = a() ?: continue
                val body = runCatching {
                    net.get("$api?wt=$wt&contentFilter=&page=1&pageSize=1000&sortField=name&sortDirection=1", mapOf(
                        "Authorization" to "Bearer $tk", "X-Website-Token" to wt, "X-BL" to "en-US",
                        "Origin" to "https://gofile.io", "Referer" to "https://gofile.io/",
                    ))
                }.getOrNull() ?: continue
                val file = videoFile(body)
                if (file != null) {
                    val name = file.first
                    val fmt = label(item.res.ifEmpty { RES_RE.find(name)?.value?.lowercase(Locale.ROOT).orEmpty() },
                        item.mkv || name.substringAfterLast('.', "").equals("mkv", true), item.hevc || HEVC_RE.containsMatchIn(name))
                    return listOf(Out(file.second, fmt, headersFor(tk, file.second)))
                }
                // status ok tapi tanpa video (folder arsip / kosong) atau error: tidak ada gunanya mencoba token lain bila JSON valid & ok
                if (runCatching { json.parseToJsonElement(body).jsonObject["status"].str() == "ok" }.getOrDefault(false)) return emptyList()
            }
            return emptyList()
        }

        companion object {
            /**
             * Header ExoPlayer/unduhan: tautan Gofile menolak (302 ke halaman web) tanpa cookie `accountToken`. Cookie HANYA ditempel bila
             * [url] tujuan ada di `gofile.io` (atau subdomainnya, mis. `store1.gofile.io`), supaya token tidak terkirim ke host lain.
             */
            fun headersFor(token: String, url: String): Map<String, String> {
                val base = mapOf("User-Agent" to UA, "Referer" to "https://gofile.io/")
                return if (isGofileHost(url)) base + ("Cookie" to "accountToken=$token") else base
            }

            /** true bila host [url] = `gofile.io` atau `*.gofile.io` (skema http/https). */
            fun isGofileHost(url: String): Boolean {
                val u = runCatching { URI(url.trim()) }.getOrNull() ?: return false
                if (u.scheme?.lowercase(Locale.ROOT) !in setOf("http", "https")) return false
                val h = u.host?.lowercase(Locale.ROOT)?.trimEnd('.') ?: return false
                return h == "gofile.io" || h.endsWith(".gofile.io")
            }

            /** `sha256("UA::bahasa::tokenAkun::jam/4::5d4f7g8sd45fsd")` - token situs Gofile yang dibangkitkan skrip halamannya. */
            fun websiteToken(ua: String, lang: String, accountToken: String, bucket: Long): String =
                MessageDigest.getInstance("SHA-256").digest("$ua::$lang::$accountToken::$bucket::5d4f7g8sd45fsd".toByteArray())
                    .joinToString("") { "%02x".format(it) }

            /** (nama, link) berkas video terbesar dari balasan `contents`; null bila status bukan ok / tak ada video. */
            fun videoFile(body: String): Pair<String, String>? {
                val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
                if (root["status"].str() != "ok") return null
                val data = root["data"] as? JsonObject ?: return null
                val nodes = ArrayList<JsonObject>()
                (data["children"] as? JsonObject)?.values?.forEach { (it as? JsonObject)?.let(nodes::add) }
                (data["contents"] as? JsonObject)?.values?.forEach { (it as? JsonObject)?.let(nodes::add) }
                if (data["type"].str() == "file") nodes += data
                return nodes.filter { it["type"].str().ifEmpty { "file" } == "file" }
                    .mapNotNull { n ->
                        val name = n["name"].str(); val link = n["link"].str()
                        val mime = n["mimetype"].str()
                        val ok = name.substringAfterLast('.', "").lowercase(Locale.ROOT) in VIDEO_EXT || mime.startsWith("video/")
                        if (ok && link.startsWith("http", true)) Triple(name, link, n["size"].str().toLongOrNull() ?: 0L) else null
                    }
                    .maxByOrNull { it.third }?.let { it.first to it.second }
            }
        }
    }

    // ------------------------------------------------------------------ Krakenfiles

    /**
     * Krakenfiles: ambil halaman `/view/{hash}/file.html`; `hash` dari `data-file-hash` (cadangan: path URL / action form) dan `token` dari
     * `input[name=token]`; lalu `POST /download/{hash}` (form `token=...`, header `hash`) -> JSON `{"status":"ok","url":"..."}`.
     * Cadangan terakhir bila POST gagal: tag `<source src>` video di halaman. Klien [net] harus menyimpan cookie antar permintaan.
     */
    suspend fun krakenfiles(net: Net, item: Item): List<Out> {
        val view = item.url
        val html = net.get(view, mapOf("Referer" to "https://krakenfiles.com/"))
        val doc = Jsoup.parse(html, view)
        // hash dipakai di path POST: hanya diterima bila berformat id biasa (huruf/angka/-/_, 4–40 karakter), selain itu cadangan berikutnya
        val hash = doc.selectFirst("[data-file-hash]")?.attr("data-file-hash")?.trim().orEmpty().takeIf { ID_RE.matches(it) }
            ?: Regex("""/download/([A-Za-z0-9_-]+)""").find(doc.selectFirst("form#dl-form, form[action*=/download/]")?.attr("action").orEmpty())?.groupValues?.get(1)?.takeIf { ID_RE.matches(it) }
            ?: item.url.substringAfter("/view/").substringBefore('/').takeIf { ID_RE.matches(it) }.orEmpty()
        val token = doc.selectFirst("input[name=token]")?.attr("value")?.trim().orEmpty()
        val hdr = mapOf("User-Agent" to UA, "Referer" to "https://krakenfiles.com/")
        val label = pageLabel(item, doc.selectFirst("title")?.text().orEmpty() + " " + doc.selectFirst(".coin-name h5, .file-name")?.text().orEmpty())
        if (token.isNotEmpty() && hash.isNotEmpty()) {
            // POST gagal (HTTP/JSON) -> cadangan <source>; pembatalan coroutine (batas waktu) tetap diteruskan
            val url = try {
                val r = net.postForm("https://krakenfiles.com/download/$hash", mapOf("token" to token),
                    mapOf("hash" to hash, "Referer" to view, "Origin" to "https://krakenfiles.com", "Accept" to "application/json, text/plain, */*"))
                val o = json.parseToJsonElement(r).jsonObject
                if (o["status"].str().let { it.isNotEmpty() && it != "ok" }) null else absolute(o["url"].str(), "https://krakenfiles.com/")
            } catch (e: kotlin.coroutines.cancellation.CancellationException) { throw e
            } catch (e: Exception) { null }
            if (!url.isNullOrEmpty()) return listOf(Out(url, label, hdr))
        }
        val src = doc.select("video source[src], source[src], video[src]").map { it.attr("src").trim() }
            .firstOrNull { it.isNotEmpty() && (it.contains(".mp4", true) || it.contains(".mkv", true) || it.contains("play-video") || it.contains(".m3u8", true)) }
        return absolute(src.orEmpty(), view).takeIf { it.isNotEmpty() }?.let { listOf(Out(it, label, hdr)) } ?: emptyList()
    }

    /**
     * Alamat absolut https dari [u]: `//host/..` dan `http://` dijadikan https, alamat relatif (`/download/..`, `file.mp4`) diselesaikan
     * terhadap [base]. Kosong bila [u] kosong / tidak bisa diurai / skemanya bukan http(s) (mis. `javascript:`, `data:`).
     */
    internal fun absolute(u: String, base: String? = null): String {
        val t = u.trim()
        if (t.isEmpty()) return ""
        // sudah absolut: cukup naikkan ke https (tanpa mengurai ketat, supaya URL dengan karakter tak lazim tetap lolos)
        if (t.startsWith("//")) return "https:$t"
        if (t.startsWith("https://", true)) return t
        if (t.startsWith("http://", true)) return "https://" + t.substring(7)
        // skema lain (javascript:, data:, intent:, ...) ditolak
        val colon = t.indexOf(':')
        if (colon >= 0 && t.indexOfAny(charArrayOf('/', '?', '#')).let { it < 0 || colon < it }) return ""
        val r = base?.let { b -> runCatching { URI(b).resolve(t) }.getOrNull() } ?: return ""
        val sc = r.scheme?.lowercase(Locale.ROOT)
        if ((sc != "http" && sc != "https") || r.host.isNullOrEmpty()) return ""
        val out = r.toString()
        return if (sc == "http") "https" + out.substring(4) else out
    }

    /** Label dari item; format/resolusi yang belum ada diisi dari nama file di judul halaman. */
    private fun pageLabel(item: Item, name: String): String = label(
        item.res.ifEmpty { RES_RE.find(name)?.value?.lowercase(Locale.ROOT).orEmpty() },
        item.mkv || Regex("""\.mkv\b""", RegexOption.IGNORE_CASE).containsMatchIn(name),
        item.hevc || HEVC_RE.containsMatchIn(name),
    )

    // ------------------------------------------------------------------ Acefile

    private val ACE_BLOCKED = Regex(
        """file\s+(?:not\s+found|has\s+been\s+(?:deleted|removed))|(?:has|been)\s+(?:been\s+)?(?:deleted|removed|blocked)|\bnot\s+found\b|please\s+(?:log\s*in|sign\s*in)|g-recaptcha|h-captcha|cf-turnstile|just\s+a\s+moment|access\s+denied""",
        RegexOption.IGNORE_CASE,
    )
    // panjang tiap URL / nilai dibatasi supaya pencarian di teks raksasa tanpa pemisah tidak menjadi kuadratik
    private val ACE_VIDEO_RE = Regex("""https?:(?:\\?/){2}[^"'\s<>\\]{1,2048}?\.(?:mp4|mkv|m3u8|webm)(?:\?[^"'\s<>\\]{0,1024})?""", RegexOption.IGNORE_CASE)
    private val ACE_FILE_KEY_RE = Regex("""(?:file|src|source|video_url)["']?\s*[:=]\s*["']([^"']{1,2048})["']""", RegexOption.IGNORE_CASE)

    /** `https://acefile.co/f/{id}/nama` atau `/player/{id}` -> `https://acefile.co/player/{id}`. */
    fun acePlayerUrl(url: String): String? =
        Regex("""acefile\.co/(?:f|player)/([A-Za-z0-9_-]+)""", RegexOption.IGNORE_CASE).find(url)?.groupValues?.get(1)?.let { "https://acefile.co/player/$it" }

    private val ACE_ATOB_RE = Regex("""atob\(\s*["']([A-Za-z0-9+/=]{8,8192})["']\s*\)""")
    private val ACE_DUAR_RE = Regex("""DUAR\s*=\s*\[\s*\{\s*["']?id["']?\s*:\s*["']?(\d{1,20})""")
    private val ACE_NFCK_RE = Regex("""\bnfck\s*=\s*["']([0-9A-Za-z]{8,128})["']""")
    private val ACE_NO_MIRROR_RE = Regex("""\bDUAR\s*=\s*false\b""")
    private val ACE_LOCAL_RE = Regex("""/local/\d{1,20}\?key=[0-9A-Za-z]{8,128}""")
    private const val ACE_REF = "https://acefile.co/"

    private fun isAceHost(u: String): Boolean {
        val h = runCatching { URI(u).host?.lowercase(Locale.ROOT) }.getOrNull() ?: return false
        return h == "acefile.co" || h.endsWith(".acefile.co")
    }

    /**
     * Acefile: halaman `/player/{id}` hanya berisi kerangka; URL iframe pemutar (`/local/{id mirror}?key=...`) diisi oleh script ber-packer
     * (`DUAR=[{"id":"..."}]` + `nfck="..."`), lalu halaman `/local/...` (JW Player) memuat `sources: JSON.parse(atob("..."))` berisi
     * `/service/play/{id}/{hash}/` TANPA ekstensi (dialihkan ke Google Drive, berkas MKV/MP4, mendukung Range). Urutan: cari URL video di halaman
     * pemutar -> ikuti iframe `/local/...` (maks. 2 lompatan, hanya host acefile.co) -> ambil sumbernya. Berhasil = Direct (+ halaman pemutar
     * sebagai pasangan WEB). Halaman valid tanpa URL video = hanya Embed ke `/player/{id}`. 404/HTTP galat, hilang, perlu login/CAPTCHA, atau
     * diblokir = kosong (dilewati diam-diam).
     */
    suspend fun acefile(net: Net, item: Item): List<Out> {
        val player = acePlayerUrl(item.url) ?: return emptyList()
        val html = net.get(player, mapOf("Referer" to ACE_REF, "User-Agent" to UA))
        var video = aceVideoFrom(html, player)
        if (video == null) {
            var page = html; var base = player
            val seen = hashSetOf(player)
            for (hop in 0 until 2) {
                val next = aceFrameUrl(unpackAll(page), Jsoup.parse(page, base), base) ?: break
                if (!seen.add(next)) break
                // galat jaringan pada lompatan = berhenti (jatuh ke Embed); pembatalan coroutine (batas waktu) tetap diteruskan
                val body = try { net.get(next, mapOf("Referer" to base, "User-Agent" to UA)) }
                    catch (e: kotlin.coroutines.cancellation.CancellationException) { throw e }
                    catch (e: Exception) { break }
                page = body; base = next
                video = aceVideoFrom(body, next)
                if (video != null) break
            }
        }
        if (video != null) {
            val hdr = mapOf("User-Agent" to UA, "Referer" to ACE_REF)
            return listOf(Out(video, item.quality, hdr, false, pairUrl = player),
                Out(player, "Web", mapOf("Referer" to ACE_REF), true))
        }
        // `DUAR=false` = file belum punya mirror pemutar ("VIDEO DILINDUNGI": harus disalin dulu dengan akun login) -> WEB pun hanya
        // menampilkan halaman salin/login, jadi dilewati (tidak memenuhi daftar server dengan entri yang tak bisa diputar)
        if (ACE_NO_MIRROR_RE.containsMatchIn(unpackAll(html))) return emptyList()
        val doc = Jsoup.parse(html, player)
        val text = doc.text()
        if (html.isBlank() || ACE_BLOCKED.containsMatchIn(text) || ACE_BLOCKED.containsMatchIn(html.take(4000).replace(Regex("""<script.*?</script>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)), ""))) return emptyList()
        return listOf(Out(player, item.quality, mapOf("Referer" to ACE_REF), true))
    }

    /** URL video dari satu halaman Acefile: sumber `atob(...)` JW Player dulu, lalu pencarian umum di teks + hasil bongkar packer. */
    internal fun aceVideoFrom(html: String, base: String): String? {
        val text = unpackAll(html)
        aceAtobSources(text, base).firstOrNull()?.let { return it }
        return findVideo(text, Jsoup.parse(html, base), base)
    }

    /**
     * Daftar `file` dari `atob("<base64 JSON>")` bentuk JW Player (`[{"file":"\/service\/play\/ID\/HASH\/","label":"HD","default":true}]`), sudah
     * mutlak terhadap [base]; yang `default` didahulukan. Isi atob yang bukan JSON berisi `file`/`src` (mis. URL API Google) diabaikan.
     */
    internal fun aceAtobSources(text: String, base: String): List<String> {
        val out = ArrayList<Pair<Boolean, String>>()
        for (m in ACE_ATOB_RE.findAll(text)) {
            val dec = runCatching { String(java.util.Base64.getDecoder().decode(m.groupValues[1]), Charsets.UTF_8) }.getOrNull() ?: continue
            if (dec.length > 8192 || !(dec.startsWith("[") || dec.startsWith("{"))) continue
            val el = runCatching { Json.parseToJsonElement(dec) }.getOrNull() ?: continue
            val list = (el as? kotlinx.serialization.json.JsonArray)?.toList() ?: listOf(el)
            for (o in list.take(16)) {
                val obj = o as? JsonObject ?: continue
                val f = (obj["file"] ?: obj["src"]).str()
                val abs = absolute(f, base)
                if (abs.isEmpty()) continue
                val def = (obj["default"] as? JsonPrimitive)?.contentOrNull == "true"
                out += def to abs
            }
        }
        return out.sortedBy { if (it.first) 0 else 1 }.map { it.second }
    }

    /** URL iframe pemutar Acefile (`/local/...` atau `/p/...`, hanya host acefile.co): dari atribut HTML bila terisi, selain itu dihitung dari script. */
    internal fun aceFrameUrl(text: String, doc: Document, base: String): String? {
        val cand = ArrayList<String>()
        doc.select("li.linkserver[data-holder=local][data-video]").forEach { cand += it.attr("data-video") }
        doc.select("iframe[src]").forEach { cand += it.attr("src") }
        ACE_LOCAL_RE.find(text)?.let { cand += it.value }
        val id = ACE_DUAR_RE.find(text)?.groupValues?.get(1)
        val key = ACE_NFCK_RE.find(text)?.groupValues?.get(1)
        if (id != null && key != null) cand += "/local/$id?key=$key"
        return cand.map { absolute(it, base) }
            .firstOrNull { u -> u.isNotEmpty() && isAceHost(u) && runCatching { URI(u).path.orEmpty() }.getOrDefault("").let { it.startsWith("/local/") || it.startsWith("/p/") } }
    }

    private fun findVideo(js: String, doc: Document, base: String? = null): String? {
        doc.select("video source[src], source[src], video[src]").map { it.attr("src").trim() }.firstOrNull { it.startsWith("http", true) || it.startsWith("//") }?.let { absolute(it, base) }?.takeIf { it.isNotEmpty() }?.let { return it }
        val cands = ArrayList<String>()
        ACE_VIDEO_RE.findAll(js).forEach { cands += it.value }
        ACE_FILE_KEY_RE.findAll(js).forEach { m -> m.groupValues[1].let { if (it.contains(".mp4", true) || it.contains(".m3u8", true) || it.contains(".mkv", true) || it.contains(".webm", true)) cands += it } }
        return cands.map { it.replace("\\/", "/").replace("\\u0026", "&").replace("&amp;", "&") }
            .filter { it.startsWith("http", true) || it.startsWith("//") }
            .filterNot { it.contains("/ads/", true) || it.contains("doubleclick", true) || it.contains("preview", true) && it.contains(".jpg", true) }
            .sortedBy { if (it.contains(".m3u8", true)) 1 else 0 }   // berkas langsung lebih disukai daripada HLS
            .map { absolute(it, base) }.firstOrNull { it.isNotEmpty() }
    }

    private const val ALPHA = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ"

    private fun unbase(s: String, base: Int): Int {
        var n = 0
        for (c in s) { val d = ALPHA.indexOf(c); if (d < 0 || d >= base) return -1; n = n * base + d }
        return n
    }

    /** Batas teks yang dipindai unpacker (karakter); halaman lebih panjang dari ini hanya dipindai bagian awalnya. */
    private const val PACK_SCAN_MAX = 3_000_000

    /** Hasil pindai pola packer: payload (sudah di-unescape), basis, dan daftar kata. */
    internal data class Packed(val payload: String, val base: Int, val words: List<String>)

    /**
     * Cari pola `}('payload', basis, jumlah, 'k|a|t|a'.split('|'))` dengan PEMINDAI MANUAL (tanpa regex backtracking): tiap literal
     * string dibaca sekali dari kiri ke kanan, jadi waktunya linear terhadap panjang teks dan tidak ada rekursi (aman dari ReDoS dan
     * StackOverflowError walau payload ratusan KB atau penuh garis miring terbalik). Total karakter yang dipindai dibatasi beberapa kali
     * panjang teks; lewat batas = dianggap tidak ada pola.
     */
    internal fun findPacked(src0: String): Packed? {
        val src = if (src0.length > PACK_SCAN_MAX) src0.substring(0, PACK_SCAN_MAX) else src0
        val n = src.length
        var budget = 4L * n + 10_000          // jumlah langkah maksimum untuk SEMUA percobaan
        fun ws(i0: Int): Int { var i = i0; while (i < n && src[i].isWhitespace()) i++; return i }
        /** Baca literal string berkutip mulai [i0] (karakter kutip). Mengembalikan (isi sudah di-unescape, indeks sesudah kutip penutup). */
        fun lit(i0: Int): Pair<String, Int>? {
            if (i0 >= n) return null
            val q = src[i0]
            if (q != '\'' && q != '"') return null
            val sb = StringBuilder()
            var i = i0 + 1
            while (i < n) {
                if (--budget < 0) return null
                val c = src[i]
                when {
                    c == '\\' && i + 1 < n -> {
                        val d = src[i + 1]
                        // \' \" \\ -> karakternya sendiri; escape lain dibiarkan apa adanya (sama seperti eval JS untuk kata-kata payload)
                        if (d == '\'' || d == '"' || d == '\\') sb.append(d) else sb.append(c).append(d)
                        i += 2
                    }
                    c == q -> return sb.toString() to i + 1
                    else -> { sb.append(c); i++ }
                }
            }
            return null
        }
        fun num(i0: Int): Pair<Int, Int>? {
            var i = i0; val st = i
            while (i < n && src[i].isDigit() && i - st < 9) i++
            if (i == st) return null
            return src.substring(st, i).toInt() to i
        }
        fun expect(i0: Int, s: String): Int? = if (src.startsWith(s, i0)) i0 + s.length else null

        var from = 0
        while (budget > 0) {
            val brace = src.indexOf('}', from)
            if (brace < 0) return null
            from = brace + 1
            var i = ws(brace + 1)
            i = expect(i, "(") ?: continue
            val (payload, a1) = lit(ws(i)) ?: continue
            i = expect(ws(a1), ",") ?: continue
            val (base, a2) = num(ws(i)) ?: continue
            i = expect(ws(a2), ",") ?: continue
            val (_, a3) = num(ws(i)) ?: continue
            i = expect(ws(a3), ",") ?: continue
            val (words, a4) = lit(ws(i)) ?: continue
            i = expect(ws(a4), ".split(") ?: continue
            val (sep, a5) = lit(ws(i)) ?: continue
            if (sep != "|") continue
            if (expect(ws(a5), ")") == null) continue
            if (base !in 2..62) continue
            return Packed(payload, base, words.split('|'))
        }
        return null
    }

    /** Batas panjang hasil satu lapis bongkar (karakter): payload kecil + kata kamus panjang tidak bisa dilipatgandakan sampai kehabisan memori. */
    private const val UNPACK_MAX = 2 * 1024 * 1024
    /** Batas panjang satu kata kamus packer (karakter); packer asli hanya berisi potongan pendek seperti nama variabel, host, path. */
    private const val PACK_WORD_MAX = 4 * 1024

    /**
     * Bongkar satu lapis `p,a,c,k,e,d`; null bila tidak ada pola packer, ada kata kamus lebih dari [PACK_WORD_MAX], atau hasilnya melewati
     * [UNPACK_MAX] (dihentikan di tengah jalan, sebelum memori terpakai lebih jauh).
     */
    fun unpack(src: String): String? {
        val p = findPacked(src) ?: return null
        if (p.words.any { it.length > PACK_WORD_MAX }) return null
        val pay = p.payload
        val out = StringBuilder(minOf(pay.length + 16, UNPACK_MAX))
        var last = 0
        for (m in WORD_RE.findAll(pay)) {
            out.append(pay, last, m.range.first)
            val k = unbase(m.value, p.base)
            out.append(p.words.getOrNull(k)?.takeIf { k >= 0 && it.isNotEmpty() } ?: m.value)
            last = m.range.last + 1
            if (out.length > UNPACK_MAX) return null
        }
        out.append(pay, last, pay.length)
        return if (out.length > UNPACK_MAX) null else out.toString()
    }
    private val WORD_RE = Regex("""\b\w+\b""")

    /** Teks asli + semua lapis hasil bongkar (maks. 3), digabung untuk dicari URL video. */
    fun unpackAll(html: String): String {
        val sb = StringBuilder(html)
        var cur: String = html
        repeat(3) {
            cur = unpack(cur) ?: return sb.toString()
            sb.append('\n').append(cur)
        }
        return sb.toString()
    }

    // ------------------------------------------------------------------ Isolasi galat per host

    /**
     * Jalankan [block] untuk SATU host/embed: galat apa pun (HTTP 404 file mati, jaringan, parsing) -> daftar kosong supaya server lain di
     * episode yang sama tetap tampil. HANYA pembatalan coroutine ([kotlin.coroutines.cancellation.CancellationException], termasuk batas waktu
     * `withTimeoutOrNull`) yang diteruskan. Tanpa ini, satu `async` yang melempar membatalkan seluruh `coroutineScope` pemuatan server.
     */
    suspend inline fun <T> guarded(block: () -> List<T>): List<T> =
        try { block() }
        catch (e: kotlin.coroutines.cancellation.CancellationException) { throw e }
        catch (e: Exception) { emptyList() }

    // ------------------------------------------------------------------ Satu pintu

    /** Ekstrak satu [item]; galat jaringan dilempar (pemanggil membungkus dengan runCatching + batas waktu). */
    suspend fun extract(item: Item, net: Net, gofile: Gofile): List<Out> = when (item.host) {
        Host.GOFILE -> gofile.extract(item)
        Host.KRAKEN -> krakenfiles(net, item)
        Host.ACE -> acefile(net, item)
    }

    private fun JsonElement?.str(): String = (this as? JsonPrimitive)?.contentOrNull.orEmpty()
}
