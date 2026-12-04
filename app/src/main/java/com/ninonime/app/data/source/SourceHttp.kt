package com.ninonime.app.data.source

import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.dnsoverhttps.DnsOverHttps
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
            .build()
    }

    /** Klien tanpa pengikut redirect, hanya untuk membaca header Location ([location]). Berbagi DNS, kolam, dan timeout dengan [client]. */
    private val noRedirect: OkHttpClient by lazy { client.newBuilder().followRedirects(false).followSslRedirects(false).build() }

    /**
     * Alamat tujuan redirect (HTTP 301/302/303/307/308) dari [url] tanpa mengikutinya; null bila tidak ada redirect atau gagal.
     * Dipakai sumber yang mendeteksi pindah domain. Alamat relatif diubah menjadi absolut.
     */
    suspend fun location(url: String, headers: Map<String, String> = emptyMap()): String? = withContext(Dispatchers.IO) {
        runCatching {
            val b = Request.Builder().url(url).header("User-Agent", UA)
            headers.forEach { (k, v) -> b.header(k, v) }
            noRedirect.newCall(b.build()).execute().use { r ->
                if (r.code !in 300..399) null else r.header("Location")?.let { loc -> url.toHttpUrl().resolve(loc)?.toString() ?: loc }
            }
        }.getOrNull()
    }

    /** Host milik NinoNime / katalog resmi: gambarnya dimuat apa adanya (tanpa Referer & User-Agent tambahan). */
    private val OWN_HOSTS = listOf("supabase.co", "workers.dev", "ninokuu.site", "jikan.moe", "myanimelist.net", "r2.dev", "r2.cloudflarestorage.com")
    private fun isOwn(host: String) = OWN_HOSTS.any { host == it || host.endsWith(".$it") }

    /** `i0.wp.com`..`i9.wp.com` (Jetpack CDN): Referer asli ada di segmen path pertama (mis. `/kuronime.sbs/...`). */
    private val WP_CDN_RE = Regex("""^i\d\.wp\.com$""", RegexOption.IGNORE_CASE)
    private fun wpCdnReferer(url: okhttp3.HttpUrl): String? {
        if (!WP_CDN_RE.matches(url.host)) return null
        val origin = url.pathSegments.firstOrNull { it.contains('.') } ?: return null
        return "https://$origin/"
    }

    /**
     * Klien untuk Coil: DNS DoH yang sama dengan [client]. Untuk gambar dari situs eksternal (sampul dari sumber) menambahkan
     * User-Agent dan Referer `https://<host>/` bila belum ada, karena banyak situs menolak gambar tanpa Referer.
     */
    val imageClient: OkHttpClient by lazy {
        client.newBuilder().addInterceptor { chain ->
            val req = chain.request()
            if (isOwn(req.url.host)) chain.proceed(req)
            else {
                val b = req.newBuilder()
                if (req.header("User-Agent") == null) b.header("User-Agent", UA)
                if (req.header("Referer") == null) {
                    b.header("Referer", wpCdnReferer(req.url) ?: "${req.url.scheme}://${req.url.host}/")
                }
                chain.proceed(b.build())
            }
        }.build()
    }

    /** GET teks (HTML/JSON) dengan header khusus sumber. Melempar galat bila HTTP bukan 2xx. */
    suspend fun get(url: String, headers: Map<String, String> = emptyMap()): String = withContext(Dispatchers.IO) {
        val b = Request.Builder().url(url).header("User-Agent", UA)
        headers.forEach { (k, v) -> b.header(k, v) }
        client.newCall(b.build()).execute().use { r ->
            if (!r.isSuccessful) throw com.ninonime.app.data.ApiError("Sumber membalas HTTP ${r.code}", r.code)
            r.body?.string().orEmpty()
        }
    }

    /** GET lalu urai sebagai HTML (Jsoup), dengan alamat dasar untuk tautan relatif. */
    suspend fun doc(url: String, headers: Map<String, String> = emptyMap()): Document = Jsoup.parse(get(url, headers), url)

    /** POST form (application/x-www-form-urlencoded), balasan teks (mis. `wp-admin/admin-ajax.php`). Melempar galat bila HTTP bukan 2xx. */
    suspend fun postForm(url: String, fields: Map<String, String>, headers: Map<String, String> = emptyMap()): String = withContext(Dispatchers.IO) {
        val body = FormBody.Builder().also { f -> fields.forEach { (k, v) -> f.add(k, v) } }.build()
        val b = Request.Builder().url(url).header("User-Agent", UA).header("X-Requested-With", "XMLHttpRequest").post(body)
        headers.forEach { (k, v) -> b.header(k, v) }
        client.newCall(b.build()).execute().use { r ->
            if (!r.isSuccessful) throw com.ninonime.app.data.ApiError("Sumber membalas HTTP ${r.code}", r.code)
            r.body?.string().orEmpty()
        }
    }

    /** POST body JSON (Content-Type: application/json), balasan teks. Melempar galat bila HTTP bukan 2xx. */
    suspend fun postJson(url: String, json: String, headers: Map<String, String> = emptyMap()): String = withContext(Dispatchers.IO) {
        val b = Request.Builder().url(url)
            .header("User-Agent", UA)
            .header("Content-Type", "application/json")
            .header("Accept", "application/json, text/plain, */*")
            .post(json.toRequestBody(JSON_MT))
        headers.forEach { (k, v) -> b.header(k, v) }
        client.newCall(b.build()).execute().use { r ->
            if (!r.isSuccessful) throw com.ninonime.app.data.ApiError("Sumber membalas HTTP ${r.code}", r.code)
            r.body?.string().orEmpty()
        }
    }
    private val JSON_MT = "application/json; charset=utf-8".toMediaType()
}
