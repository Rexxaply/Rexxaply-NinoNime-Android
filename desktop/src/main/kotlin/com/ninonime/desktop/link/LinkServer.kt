package com.ninonime.desktop.link

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpsConfigurator
import com.sun.net.httpserver.HttpsParameters
import com.sun.net.httpserver.HttpsServer
import java.io.Closeable
import java.net.BindException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.Executors
import kotlin.concurrent.thread
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put

/** Yang dikerjakan aplikasi untuk HP. Dipanggil dari utas server; melempar [IllegalStateException] = ditolak dengan alasan itu. */
interface LinkHandler {
    fun play(p: LinkPayload): Long
    fun episodes(e: LinkEpisodes)
    fun status(): JsonObject
    fun control(action: String, value: Double)
    fun paired(phone: String) {}
    /** HP ini baru saja menghubungi (dipakai untuk menampilkan siapa yang sedang tersambung). */
    fun seen(phone: LinkPhone) {}
}

/**
 * Server untuk HP di WiFi yang sama. Protokolnya sama dengan penerima Cast (pc/PROTOKOL.md), jadi aplikasi HP yang sudah ada langsung mengenalinya.
 * Hanya menjawab jaringan lokal, dan selain pemasangan semua permintaan wajib membawa kunci milik HP yang sudah dipasangkan.
 */
class LinkServer(private val store: LinkStore, private val name: String, private val on: LinkHandler, port: Int = PORT, findPort: Int = FIND_PORT) : Closeable {
    private val http: HttpsServer = try { HttpsServer.create(InetSocketAddress(port), 16) } catch (e: BindException) { HttpsServer.create(InetSocketAddress(0), 16) }
    private val pool = Executors.newFixedThreadPool(6) { r -> Thread(r, "hubung").apply { isDaemon = true } }
    private val udp: DatagramSocket
    val port: Int get() = http.address.port

    init {
        udp = try { DatagramSocket(null).apply { reuseAddress = false; bind(InetSocketAddress(findPort)) } } catch (e: Exception) { http.stop(0); pool.shutdown(); throw Taken() }
        http.httpsConfigurator = object : HttpsConfigurator(store.tls()) { override fun configure(p: HttpsParameters) { p.setSSLParameters(sslContext.defaultSSLParameters) } }
        http.executor = pool
        http.createContext("/", ::handle)
        http.start()
        thread(isDaemon = true, name = "hubung-cari") { answer() }
    }

    /** Pencariannya sudah dipegang program lain, hampir pasti penerima NinoNime PC (Cast). */
    class Taken : Exception("NinoNime PC (Cast) sedang berjalan di komputer ini")
    private class Reply(val code: Int, message: String) : Exception(message)

    private fun handle(x: HttpExchange) = x.use {
        val out = try { 200 to route(x) } catch (e: Reply) { e.code to error(e.message) } catch (e: IllegalArgumentException) { 400 to error(e.message ?: "isi permintaan tidak sah") }
        catch (e: IllegalStateException) { 409 to error(e.message) } catch (e: Exception) { 500 to error("Aplikasi di PC gagal menjawab.") }
        val b = out.second.toString().toByteArray()
        runCatching { x.responseHeaders.add("Content-Type", "application/json"); x.sendResponseHeaders(out.first, b.size.toLong()); x.responseBody.write(b) }
    }

    private fun error(m: String?) = buildJsonObject { put("error", m.orEmpty()) }
    private val ok = buildJsonObject { put("ok", true) }

    private fun body(x: HttpExchange): JsonObject {
        val b = x.requestBody.readNBytes(MAX_BODY + 1)
        if (b.size > MAX_BODY) throw Reply(413, "isi permintaan terlalu besar")
        return runCatching { Json.parseToJsonElement(b.decodeToString()) as JsonObject }.getOrElse { throw Reply(400, "isi permintaan tidak sah") }
    }

    private fun route(x: HttpExchange): JsonObject {
        if (!isLan(x.remoteAddress.address)) throw Reply(403, "hanya jaringan lokal")
        val what = "${x.requestMethod} ${x.requestURI.path}"
        if (what == "POST /v1/pair") {
            val o = body(x); fun s(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
            val (token, proof) = try { store.pair(s("name"), s("nonce"), s("proof")) } catch (e: LinkStore.Refused) { throw Reply(403, e.message.orEmpty()) }
            on.paired(s("name").take(60))
            return buildJsonObject { put("token", token); put("proof", proof); put("name", name) }
        }
        val phone = store.allowed(x.requestHeaders.getFirst("Authorization").orEmpty().removePrefix("Bearer ")) ?: throw Reply(401, "HP ini belum dipasangkan")
        on.seen(phone)
        return when (what) {
            "GET /v1/status" -> on.status()
            "POST /v1/play" -> buildJsonObject { put("cast_id", on.play(LinkPayload.parse(body(x)))) }
            "POST /v1/episodes" -> { on.episodes(LinkEpisodes.parse(body(x))); ok }
            "POST /v1/control" -> {
                val o = body(x); val action = (o["action"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                val last = if (action == "stop") on.status() else null       // jawaban "stop" = keadaan terakhirnya, supaya HP melanjutkan dari posisi yang tepat
                on.control(action, (o["value"] as? JsonPrimitive)?.doubleOrNull ?: 0.0)
                last ?: ok
            }
            // kunci lewat akun dipakai bersama semua HP di akun itu: melepas satu HP tidak boleh memutus yang lain
            "DELETE /v1/pair" -> { if (phone.account.isEmpty()) store.forget(phone.hash); ok }
            else -> throw Reply(404, "tidak dikenal")
        }
    }

    private fun answer() {
        val a = buildJsonObject { put("v", 1); put("name", name); put("id", store.id); put("port", port); put("app", "desktop") }.toString().toByteArray()
        val buf = ByteArray(512)
        while (!udp.isClosed) try {
            val p = DatagramPacket(buf, buf.size); udp.receive(p)
            if (String(p.data, 0, p.length) == QUERY && isLan(p.address)) udp.send(DatagramPacket(a, a.size, p.socketAddress))
        } catch (e: Exception) { if (!udp.isClosed) Thread.sleep(100) }       // Windows melaporkan "port unreachable" sebagai galat baca
    }

    override fun close() { udp.close(); http.stop(0); pool.shutdown() }

    companion object {
        const val PORT = 47821
        const val FIND_PORT = 47820
        private const val QUERY = "NINONIME-CAST?1"
        private const val MAX_BODY = 512 * 1024
        internal fun isLan(a: InetAddress): Boolean = a.isLoopbackAddress || a.isSiteLocalAddress || a.isLinkLocalAddress || a is Inet6Address && a.address[0].toInt() and 0xfe == 0xfc
    }
}
