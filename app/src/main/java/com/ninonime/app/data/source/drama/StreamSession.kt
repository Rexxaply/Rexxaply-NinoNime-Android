package com.ninonime.app.data.source.drama

import com.ninonime.app.data.source.SourceHttp
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Satu sesi pemutaran CDN Pentos (drama/film).
 *
 * Token stream hanya ditempel di URL master (`…/v/<zona>/<id>/config-<n>.json?t=…&pm=browser`), sedangkan varian, init map,
 * dan segmen diminta tanpa query — bahkan di host CDN yang berbeda-beda. [pathPrefix] membatasi cakupan token (terikat jalur,
 * bukan host), [query] disimpan supaya [interceptor] bisa menempelkannya lagi ke setiap permintaan di bawah direktori master.
 *
 * Token berumur ±1 jam; [claim]/[renewalToken] dipakai [StreamSessions] untuk mengambil master baru tanpa Turnstile lagi.
 */
internal class StreamSession(
    masterUrl: HttpUrl,
    var claim: String?,
    var redeemUrl: String?,
    var renewalToken: String?,
    var progressToken: String?,
    val userAgent: String?,
    val cookie: String?,
) {
    val pathPrefix: String = masterUrl.encodedPath.substringBeforeLast("/") + "/"
    /** Host master: token hanya ditempel ke host ini atau CDN Pentos sekeluarga ([StreamScope.sameCdn]). */
    val host: String = masterUrl.host
    val createdAt: Long = System.currentTimeMillis()

    @Volatile var query: String = masterUrl.encodedQuery.orEmpty()
    @Volatile var lastRefreshAt = 0L

    val canRefresh get() = claim != null || renewalToken != null

    /** Kedaluwarsa token (epoch detik) dari `t=…/.<expiry>-<sig>`; [Long.MAX_VALUE] bila tak terbaca. */
    val expiresAt: Long
        get() {
            val t = runCatching { URLDecoder.decode(query, "UTF-8") }.getOrDefault(query)
            return Regex("""/\.(\d{9,11})-""").find(t)?.groupValues?.get(1)?.toLongOrNull() ?: Long.MAX_VALUE
        }

    /** Permintaan di bawah direktori master, di host master atau CDN Pentos sekeluarga (bukan host sembarang). */
    fun covers(url: HttpUrl): Boolean = StreamScope.covers(host, pathPrefix, url.host, url.encodedPath)

    /** Salinan [request] dengan parameter query master ditambahkan; `t` lama diganti bila berbeda (token kedaluwarsa). */
    fun sign(request: Request, withQuery: String): Request {
        if (withQuery.isBlank()) return request
        val url = request.url
        val builder = url.newBuilder()
        withQuery.split("&").forEach { pair ->
            val key = pair.substringBefore("=")
            val value = pair.substringAfter("=", "")
            if (key.isBlank()) return@forEach
            val existing = url.queryParameter(key)
            val decoded = runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
            when {
                existing == null -> builder.addEncodedQueryParameter(key, value)
                key == "t" && existing != decoded -> builder.setEncodedQueryParameter(key, value)
            }
        }
        return request.newBuilder().url(builder.build()).build()
    }
}

/**
 * Daftar sesi stream Pentos yang aktif (kunci = URL master). Dipakai dua arah:
 * - lapisan sumber ([DramaFetch]) dan jembatan WebView (`NN.session`) mendaftarkan claim/renewalToken,
 * - pemutar ([com.ninonime.app.ui.player.PlayerHost]) mengambil [interceptorFor] supaya semua permintaan HLS ikut ditandatangani.
 */
internal object StreamSessions {
    private const val TOKEN_REFRESH_MARGIN_SEC = 120L
    private const val MAX_SESSIONS = 12

    private val sessions = ConcurrentHashMap<String, StreamSession>()

    fun register(
        master: String,
        claim: String?,
        redeemUrl: String?,
        renewalToken: String?,
        progressToken: String?,
        userAgent: String?,
        cookie: String?,
    ) {
        val url = master.toHttpUrlOrNull() ?: return
        // hanya master https bertoken di bawah `/v/…/` (pola Pentos); selain itu tidak didaftarkan sama sekali
        if (!url.isHttps) return
        // tanpa `t` tidak ada token untuk ditempel / diperbarui
        if (url.queryParameter("t").isNullOrBlank()) return
        val prefix = StreamScope.prefixOf(url.encodedPath) ?: return
        val redeem = StreamScope.safeRedeem(redeemUrl, idlixHosts())
        if (sessions.size >= MAX_SESSIONS) prune()
        // satu video = satu sesi: entri lama (URL master versi bare/berbeda query) diperbarui, bukan diduplikasi
        val existing = sessions.values.firstOrNull { it.pathPrefix == prefix && StreamScope.sameCdn(it.host, url.host) }
        if (existing != null) {
            val incoming = url.encodedQuery.orEmpty()
            val incomingExpiry = expiryOf(incoming)
            synchronized(existing) {
                claim?.let { existing.claim = it }
                redeem?.let { existing.redeemUrl = it }
                renewalToken?.let { existing.renewalToken = it }
                progressToken?.let { existing.progressToken = it }
                if (incomingExpiry >= existing.expiresAt) existing.query = incoming   // token lebih lama tidak menimpa yang segar
            }
            return
        }
        sessions[master] = StreamSession(url, claim, redeem, renewalToken, progressToken, userAgent, cookie)
    }

    /** Kedaluwarsa dari query token (`t=…/.<expiry>-<sig>`), [Long.MAX_VALUE] bila tak terbaca. */
    private fun expiryOf(query: String): Long {
        val t = runCatching { URLDecoder.decode(query, "UTF-8") }.getOrDefault(query)
        return Regex("""/\.(\d{9,11})-""").find(t)?.groupValues?.get(1)?.toLongOrNull() ?: Long.MAX_VALUE
    }

    /** Tanpa data claim: token masih bisa ditempel ke varian/segmen, hanya belum bisa diperbarui. */
    fun registerBare(master: String, userAgent: String?, cookie: String?) =
        register(master, null, null, null, null, userAgent, cookie)

    fun has(master: String): Boolean = sessions.containsKey(master) || find(master) != null

    /** Interceptor untuk [url] (URL master / varian / segmen), atau null bila tidak ada sesi bertoken. */
    fun interceptorFor(url: String): Interceptor? {
        val session = find(url) ?: return null
        if (session.query.isBlank()) return null
        return Interceptor { chain -> intercept(chain, session) }
    }

    private fun find(url: String): StreamSession? {
        val u = url.toHttpUrlOrNull() ?: return null
        return sessions.values.firstOrNull { it.covers(u) }
    }

    /** Host IDLIX yang sedang aktif (untuk menyaring `redeemUrl` absolut). */
    private fun idlixHosts(): List<String> =
        listOfNotNull(DramaConfig.currentBase.toHttpUrlOrNull()?.host)

    private fun prune() {
        val cutoff = System.currentTimeMillis() - 3 * 60 * 60 * 1000L
        sessions.entries.removeAll { it.value.createdAt < cutoff }
        if (sessions.size >= MAX_SESSIONS) sessions.keys.take(sessions.size - MAX_SESSIONS + 1).forEach { sessions.remove(it) }
    }

    private fun intercept(chain: Interceptor.Chain, session: StreamSession): Response {
        val request = chain.request()
        if (!session.covers(request.url)) return chain.proceed(request)
        if (session.canRefresh && session.expiresAt - nowSec() < TOKEN_REFRESH_MARGIN_SEC) {
            refresh(session, usedQuery = null)
        }
        val used = session.query
        val response = chain.proceed(session.sign(request, used))
        if (response.code != 401 && response.code != 403) return response
        if (!session.canRefresh || !refresh(session, usedQuery = used)) return response
        response.close()
        return chain.proceed(session.sign(request, session.query))
    }

    /**
     * Ambil master baru untuk [session]. [usedQuery] = token yang tadi ditolak (null = perbarui sebelum habis);
     * hanya satu permintaan yang memperbarui, permintaan lain memakai hasilnya.
     */
    private fun refresh(session: StreamSession, usedQuery: String?): Boolean = synchronized(session) {
        if (usedQuery != null && session.query != usedQuery) return true
        if (usedQuery == null && session.expiresAt - nowSec() >= TOKEN_REFRESH_MARGIN_SEC) return true
        if (nowSec() - session.lastRefreshAt < 15) return false
        session.lastRefreshAt = nowSec()
        val newUrl = runCatching { runBlocking { redeem(session) } }.getOrNull()?.toHttpUrlOrNull() ?: return false
        if (newUrl.encodedQuery.isNullOrBlank()) return false
        session.query = newUrl.encodedQuery.orEmpty()
        true
    }

    /** Redeem claim lama; bila sudah kedaluwarsa, perbarui claim dulu lewat `refresh-claim` (tanpa Turnstile). */
    private suspend fun redeem(session: StreamSession): String? {
        val base = DramaConfig.ensureBase()
        session.claim?.let { claim -> postRedeem(session, claim, base)?.let { return it } }
        val renewal = session.renewalToken ?: return null
        val payload = buildJsonObject {
            put("renewalToken", renewal)
            session.progressToken?.let { put("progressToken", it) }
        }
        val raw = runCatching {
            SourceHttp.postJson("$base/api/watch/session/refresh-claim", payload.toString(), headers(session, base, withCookie = true))
        }.getOrNull() ?: return null
        val obj = runCatching { Json.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return null
        if (obj.str("kind") != "pentos") return null
        val claim = obj.str("claim") ?: return null
        session.claim = claim
        obj.str("renewalToken")?.let { session.renewalToken = it }
        obj.str("progressToken")?.let { session.progressToken = it }
        StreamScope.safeRedeem(obj.str("redeemUrl"), idlixHosts())?.let { session.redeemUrl = it }
        return postRedeem(session, claim, base)
    }

    private suspend fun postRedeem(session: StreamSession, claim: String, base: String): String? {
        val raw = StreamScope.safeRedeem(session.redeemUrl, idlixHosts()).orEmpty()
        val external = raw.startsWith("http", ignoreCase = true)
        val url = when {
            external -> raw
            raw.isNotBlank() -> base + (if (raw.startsWith("/api")) "" else "/api") + (if (raw.startsWith("/")) raw else "/$raw")
            else -> "$base/api/watch/session/redeem"
        }
        val body = buildJsonObject {
            put("claim", claim)
            put("mode", "browser")
        }.toString()
        val text = runCatching { SourceHttp.postJson(url, body, headers(session, base, withCookie = !external)) }.getOrNull() ?: return null
        val obj = runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return null
        return obj.str("url")?.takeIf { it.startsWith("https://", true) }
    }

    private fun headers(session: StreamSession, base: String, withCookie: Boolean): Map<String, String> = buildMap {
        put("Accept", "application/json")
        put("Content-Type", "application/json")
        put("Origin", base)
        put("Referer", "$base/")
        session.userAgent?.takeIf { it.isNotBlank() }?.let { put("User-Agent", it) }
        if (withCookie) session.cookie?.takeIf { it.isNotBlank() }?.let { put("Cookie", it) }
    }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

    private fun nowSec() = System.currentTimeMillis() / 1000
}
