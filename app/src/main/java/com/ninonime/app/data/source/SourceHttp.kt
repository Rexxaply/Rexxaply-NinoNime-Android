package com.ninonime.app.data.source

import okhttp3.Call
import okhttp3.Callback
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.dnsoverhttps.DnsOverHttps
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.IOException
import java.net.InetAddress
import java.util.concurrent.TimeUnit

/**
 * Satu OkHttpClient untuk seluruh lapisan sumber (data/source/) dan pemutar (OkHttpDataSource):
 * DNS lewat HTTPS ke Cloudflare (bootstrap 1.1.1.1 & 1.0.0.1, tanpa bergantung DNS operator yang sering memblokir situs streaming),
 * kembali ke DNS biasa bila DoH gagal. Timeout dibuat aman supaya pemutar tidak menggantung.
 */
object SourceHttp {
    const val UA = "Mozilla/5.0 (Linux; Android 14; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    private val bootstrap: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS).build()

    private val doh: DnsOverHttps = DnsOverHttps.Builder()
        .client(bootstrap)
        .url("https://cloudflare-dns.com/dns-query".toHttpUrl())
        .bootstrapDnsHosts(InetAddress.getByName("1.1.1.1"), InetAddress.getByName("1.0.0.1"))
        .includeIPv6(false)
        .resolvePrivateAddresses(false)
        .build()

    val client: OkHttpClient by lazy {
        bootstrap.newBuilder()
            .dns(object : okhttp3.Dns {
                override fun lookup(hostname: String): List<InetAddress> =
                    runCatching { doh.lookup(hostname) }.getOrNull()?.takeIf { it.isNotEmpty() } ?: okhttp3.Dns.SYSTEM.lookup(hostname)
            })
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .callTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true).followSslRedirects(true)
            .retryOnConnectionFailure(true)
            // [await] memakai antrean OkHttp (bawaan 5 per host): dinaikkan supaya ekstraktor paralel ke satu host tidak saling menunggu
            .dispatcher(okhttp3.Dispatcher().apply { maxRequests = 64; maxRequestsPerHost = 12 })
            // OkHttp hanya membuang header Authorization saat redirect pindah host; header Cookie yang DITEMPEL pemanggil (mis. token
            // Gofile di header stream) ikut terbawa. Di sini dibuang bila host tujuan redirect berbeda dari host permintaan asal.
            // Cookie dari CookieJar untuk host baru tidak ikut terbuang (isinya berbeda dari Cookie asal).
            .addNetworkInterceptor { chain ->
                val req = chain.request()
                val orig = chain.call().request()
                val c = req.header("Cookie")
                if (c != null && !req.url.host.equals(orig.url.host, true) && c == orig.header("Cookie"))
                    chain.proceed(req.newBuilder().removeHeader("Cookie").build())
                else chain.proceed(req)
            }
            .build()
    }

    /** Klien tanpa pengikut redirect, hanya untuk membaca header Location ([location]). Berbagi DNS, kolam, dan timeout dengan [client]. */
    private val noRedirect: OkHttpClient by lazy { client.newBuilder().followRedirects(false).followSslRedirects(false).build() }

    /**
     * Alamat tujuan redirect (HTTP 301/302/303/307/308) dari [url] tanpa mengikutinya; null bila tidak ada redirect atau gagal.
     * Dipakai sumber yang mendeteksi pindah domain. Alamat relatif diubah menjadi absolut.
     */
    suspend fun location(url: String, headers: Map<String, String> = emptyMap()): String? = runCatching {
        val b = Request.Builder().url(url).header("User-Agent", UA)
        headers.forEach { (k, v) -> b.header(k, v) }
        await(noRedirect.newCall(b.build())) { r ->
            if (r.code !in 300..399) null else r.header("Location")?.let { loc -> url.toHttpUrl().resolve(loc)?.toString() ?: loc }
        }
    }.getOrElse { if (it is kotlinx.coroutines.CancellationException) throw it else null }

    /** Host milik NinoNime / katalog resmi: gambarnya dimuat apa adanya (tanpa Referer & User-Agent tambahan). */
    private val OWN_HOSTS = listOf("supabase.co", "workers.dev", com.ninonime.app.data.OwnDomain.HOST, com.ninonime.app.data.OwnDomain.OLD, "jikan.moe", "myanimelist.net", "r2.dev", "r2.cloudflarestorage.com")
    private fun isOwn(host: String) = OWN_HOSTS.any { host == it || host.endsWith(".$it") }

    /** `i0.wp.com`..`i9.wp.com` (Jetpack CDN): Referer asli ada di segmen path pertama (mis. `/kuronime.sbs/...`). */
    private val WP_CDN_RE = Regex("""^i\d\.wp\.com$""", RegexOption.IGNORE_CASE)
    private fun wpCdnReferer(url: okhttp3.HttpUrl): String? {
        if (!WP_CDN_RE.matches(url.host)) return null
        val origin = url.pathSegments.firstOrNull { it.contains('.') } ?: return null
        return "https://$origin/"
    }

    /**
     * Klien untuk Coil: DNS DoH yang sama dengan [client], dengan dispatcher lega (64 total / 12 per host),
     * retry otomatis saat sambungan putus, dan timeout realistis (15 dtk connect / 25 dtk read) agar gambar komik cepat & tahan latensi.
     * Untuk gambar dari situs eksternal menambahkan User-Agent dan Referer `https://<host>/` bila belum ada.
     */
    val imageClient: OkHttpClient by lazy {
        client.newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .dispatcher(okhttp3.Dispatcher().apply { maxRequests = 64; maxRequestsPerHost = 12 })
            .addInterceptor { chain ->
                val req0 = chain.request()
                // penanda "tanpa Referer" (pembaca komik): dibuang, dan Referer bawaan tidak ditambahkan
                val noRef = req0.header(com.ninonime.app.data.komik.KomikImg.NO_REF_HEADER) != null
                val req = if (noRef) req0.newBuilder().removeHeader(com.ninonime.app.data.komik.KomikImg.NO_REF_HEADER).removeHeader("Referer").build() else req0
                if (isOwn(req.url.host)) chain.proceed(req)
                else {
                    val b = req.newBuilder()
                    if (req.header("User-Agent") == null) b.header("User-Agent", UA)
                    if (!noRef && req.header("Referer") == null) {
                        b.header("Referer", wpCdnReferer(req.url) ?: "${req.url.scheme}://${req.url.host}/")
                    }
                    chain.proceed(b.build())
                }
            }
            .build()
    }

    /** Batas isi respons teks (HTML/JSON) yang mau dibaca: server yang mengirim file biner besar tidak membuat aplikasi kehabisan memori. */
    const val MAX_TEXT_BYTES: Long = 5L * 1024 * 1024

    /**
     * Jalankan [call] tanpa memblokir coroutine dan BISA DIBATALKAN: begitu coroutine pemanggil dibatalkan (mis. `withTimeoutOrNull`
     * habis), `call.cancel()` dipanggil sehingga sambungan yang macet (connect/baca) langsung diputus, bukan ditunggu sampai timeout OkHttp.
     * [read] dijalankan di utas OkHttp selagi respons terbuka (isi ikut terputus bila dibatalkan), lalu respons selalu ditutup.
     */
    suspend fun <T> await(call: Call, read: (Response) -> T): T = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            // setelah dibatalkan, resume diabaikan oleh coroutine (tidak ada hasil yang bocor ke pemanggil)
            override fun onFailure(call: Call, e: IOException) { cont.resumeWith(Result.failure(e)) }
            override fun onResponse(call: Call, response: Response) { cont.resumeWith(runCatching { response.use(read) }) }
        })
    }

    /** Isi respons sebagai teks, maksimal [max] byte; lebih dari itu dianggap bukan halaman/JSON dan dilempar sebagai galat. */
    fun Response.textCapped(max: Long = MAX_TEXT_BYTES): String {
        val b = body ?: return ""
        if (b.contentLength() > max) throw IOException("Respons terlalu besar (${b.contentLength()} byte)")
        val src = b.source()
        if (src.request(max + 1)) throw IOException("Respons terlalu besar (> $max byte)")
        val cs = b.contentType()?.charset(Charsets.UTF_8) ?: Charsets.UTF_8
        return src.buffer.readString(cs).removePrefix("\uFEFF")
    }

    private fun Response.okText(): String {
        if (!isSuccessful) throw com.ninonime.app.data.ApiError("Sumber membalas HTTP $code", code)
        return textCapped()
    }

    /** Hasil uji koneksi satu domain: URL tujuan akhir, kode HTTP, dan potongan awal isi HTML. */
    data class ProbeResponse(val finalUrl: String, val code: Int, val body: String)

    /**
     * GET terkontrol mengikuti maksimal [maxRedirects] hop redirect untuk uji domain panel developer.
     * Membaca maksimal 128 KB isi teks agar cepat dan aman dari respons besar.
     */
    suspend fun probe(url: String, maxRedirects: Int = 5): ProbeResponse {
        var cur = url
        var hops = 0
        while (true) {
            val req = Request.Builder().url(cur).header("User-Agent", UA).build()
            val step = await(noRedirect.newCall(req)) { r ->
                if (r.code in setOf(301, 302, 303, 307, 308)) {
                    val loc = r.header("Location")?.trim().orEmpty()
                    if (loc.isNotEmpty()) {
                        val next = cur.toHttpUrl().resolve(loc)?.toString() ?: loc
                        Triple(next, r.code, null as String?)
                    } else Triple(cur, r.code, "")
                } else {
                    val snippet = r.body?.let { b ->
                        val src = b.source()
                        src.request(131_072L)
                        val take = minOf(src.buffer.size, 131_072L)
                        val cs = b.contentType()?.charset(Charsets.UTF_8) ?: Charsets.UTF_8
                        src.buffer.clone().readString(take, cs).removePrefix("\uFEFF")
                    }.orEmpty()
                    Triple(cur, r.code, snippet)
                }
            }
            if (step.third != null) return ProbeResponse(step.first, step.second, step.third!!)
            hops++
            if (hops > maxRedirects) throw IOException("Terlalu banyak redirect (>$maxRedirects)")
            cur = step.first
        }
    }

    /** GET teks (HTML/JSON) dengan header khusus sumber. Melempar galat bila HTTP bukan 2xx atau isinya halaman tantangan Cloudflare. Bisa dibatalkan (lihat [await]). */
    suspend fun get(url: String, headers: Map<String, String> = emptyMap()): String {
        val b = Request.Builder().url(url).header("User-Agent", UA)
        headers.forEach { (k, v) -> b.header(k, v) }
        val text = await(client.newCall(b.build())) { it.okText() }
        if (SourceBlock.isChallenge(text)) throw com.ninonime.app.data.ApiError("Sumber sedang diblokir Cloudflare", 403)
        return text
    }

    /** Seperti [get], tetapi isi yang melewati [max] byte dipotong (nilai kedua true), bukan ditolak. Untuk daftar panjang yang bagian atasnya cukup. */
    suspend fun getPart(url: String, headers: Map<String, String>, max: Long): Pair<String, Boolean> {
        val b = Request.Builder().url(url).header("User-Agent", UA)
        headers.forEach { (k, v) -> b.header(k, v) }
        val part = await(client.newCall(b.build())) { r ->
            if (!r.isSuccessful) throw com.ninonime.app.data.ApiError("Sumber membalas HTTP ${r.code}", r.code)
            val src = r.body?.source() ?: return@await "" to false
            val cut = src.request(max + 1)
            src.buffer.readString(minOf(src.buffer.size, max), Charsets.UTF_8) to cut
        }
        if (SourceBlock.isChallenge(part.first)) throw com.ninonime.app.data.ApiError("Sumber sedang diblokir Cloudflare", 403)
        return part
    }

    /** GET lalu urai sebagai HTML (Jsoup), dengan alamat dasar untuk tautan relatif. */
    suspend fun doc(url: String, headers: Map<String, String> = emptyMap()): Document = Jsoup.parse(get(url, headers), url)

    /** POST form (application/x-www-form-urlencoded), balasan teks (mis. `wp-admin/admin-ajax.php`). Melempar galat bila HTTP bukan 2xx. */
    suspend fun postForm(url: String, fields: Map<String, String>, headers: Map<String, String> = emptyMap()): String {
        val body = FormBody.Builder().also { f -> fields.forEach { (k, v) -> f.add(k, v) } }.build()
        val b = Request.Builder().url(url).header("User-Agent", UA).header("X-Requested-With", "XMLHttpRequest").post(body)
        headers.forEach { (k, v) -> b.header(k, v) }
        return await(client.newCall(b.build())) { it.okText() }
    }

    /** POST body JSON (Content-Type: application/json), balasan teks. Melempar galat bila HTTP bukan 2xx. */
    suspend fun postJson(url: String, json: String, headers: Map<String, String> = emptyMap()): String {
        val b = Request.Builder().url(url)
            .header("User-Agent", UA)
            .header("Content-Type", "application/json")
            .header("Accept", "application/json, text/plain, */*")
            .post(json.toRequestBody(JSON_MT))
        headers.forEach { (k, v) -> b.header(k, v) }
        return await(client.newCall(b.build())) { it.okText() }
    }
    private val JSON_MT = "application/json; charset=utf-8".toMediaType()
}
