package com.ninonime.app.data.source

import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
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
}
