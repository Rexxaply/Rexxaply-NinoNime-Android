package com.ninonime.app.data.source.nekopoi

import com.ninonime.app.data.source.SourceHttp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Jaringan untuk [OuoBypass]: OkHttp tanpa redirect (DoH milik [SourceHttp]) dengan cookie manual,
 * lalu cadangan `HttpURLConnection` bila Cloudflare membalas 403 `Just a moment` (sidik TLS OkHttp kadang ditolak).
 */
internal object OuoNet : OuoBypass.Net {
    private val noRedirect: OkHttpClient by lazy {
        SourceHttp.client.newBuilder().followRedirects(false).followSslRedirects(false).build()
    }

    override suspend fun request(
        method: String,
        url: String,
        fields: Map<String, String>,
        headers: Map<String, String>,
        cookie: String,
    ): OuoBypass.Response {
        var firstError: Throwable? = null
        val first = try {
            viaOkHttp(method, url, fields, headers, cookie)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            firstError = e
            null
        }
        if (first != null && !OuoBypass.looksLikeCloudflare(first)) return first

        return try {
            viaUrlConnection(method, url, fields, headers, cookie)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            first ?: throw (e.takeIf { firstError == null } ?: firstError!!)
        }
    }

    private suspend fun viaOkHttp(
        method: String,
        url: String,
        fields: Map<String, String>,
        headers: Map<String, String>,
        cookie: String,
    ): OuoBypass.Response {
        val rb = Request.Builder().url(url)
        headers.forEach { (k, v) -> rb.header(k, v) }
        if (cookie.isNotEmpty()) rb.header("Cookie", cookie)
        if (method == "POST") {
            val body = FormBody.Builder()
            fields.forEach { (k, v) -> body.add(k, v) }
            rb.post(body.build())
        } else {
            rb.get()
        }
        return SourceHttp.await(noRedirect.newCall(rb.build())) { r ->
            OuoBypass.Response(
                code = r.code,
                body = r.body?.string().orEmpty(),
                location = r.header("Location"),
                setCookies = r.headers("Set-Cookie"),
            )
        }
    }

    private suspend fun viaUrlConnection(
        method: String,
        url: String,
        fields: Map<String, String>,
        headers: Map<String, String>,
        cookie: String,
    ): OuoBypass.Response = withContext(Dispatchers.IO) {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.instanceFollowRedirects = false
            c.useCaches = false
            c.connectTimeout = 15_000
            c.readTimeout = 20_000
            c.requestMethod = method
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (cookie.isNotEmpty()) c.setRequestProperty("Cookie", cookie)
            if (method == "POST") {
                c.doOutput = true
                val body = fields.entries.joinToString("&") { "${enc(it.key)}=${enc(it.value)}" }
                c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val cookies = c.headerFields.entries
                .filter { it.key?.equals("Set-Cookie", ignoreCase = true) == true }
                .flatMap { it.value.orEmpty() }
            OuoBypass.Response(
                code = code,
                body = body,
                location = c.getHeaderField("Location"),
                setCookies = cookies,
            )
        } finally {
            c.disconnect()
        }
    }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")
}
