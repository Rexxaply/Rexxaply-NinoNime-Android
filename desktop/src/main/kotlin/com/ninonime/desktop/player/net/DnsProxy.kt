package com.ninonime.desktop.player.net

import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * Proxy kecil di 127.0.0.1 untuk mpv: nama host diterjemahkan lewat [lookup] (DNS terenkripsi yang sama dengan sumbernya), jadi CDN yang
 * diblokir DNS provider tetap terbuka. Isi HTTPS tidak dibuka, hanya diteruskan. Alamat jaringan rumah ditolak.
 */
class DnsProxy(private val allowLocal: Boolean = false, private val lookup: (String) -> List<InetAddress>) : Closeable {
    private val server = ServerSocket(0, 64, InetAddress.getLoopbackAddress())
    private val count = AtomicInteger()
    private val pool = Executors.newCachedThreadPool { r -> Thread(r, "proxy-${count.incrementAndGet()}").apply { isDaemon = true } }
    val address = "127.0.0.1:${server.localPort}"

    init { pool.execute { while (!server.isClosed) { val c = try { server.accept() } catch (e: IOException) { break }; pool.execute { c.use { runCatching { serve(it) } } } } } }

    override fun close() { server.close(); pool.shutdownNow() }

    private fun serve(c: Socket) {
        c.tcpNoDelay = true; c.soTimeout = 30_000
        val input = c.getInputStream(); val out = c.getOutputStream()
        val head = readHead(input) ?: return
        val lines = head.split("\r\n"); val (method, target) = lines[0].split(" ").takeIf { it.size == 3 } ?: return refuse(out, 400)
        val tunnel = method == "CONNECT"
        if (!tunnel && !target.startsWith("http://", true)) return refuse(out, 400)
        val authority = if (tunnel) target else target.substring(7).substringBefore('/').substringBefore('?')
        val port = authority.substringAfterLast(':', "").toIntOrNull()?.takeIf { it in 1..65535 }
        val host = (if (port != null) authority.substringBeforeLast(':') else authority).removePrefix("[").removeSuffix("]")
        val up = try { dial(host, port ?: if (tunnel) 443 else 80) } catch (e: Exception) { return refuse(out, 502) }
        up.use {
            c.soTimeout = 0
            if (tunnel) out.write("HTTP/1.1 200 OK\r\n\r\n".toByteArray())
            else {
                // satu permintaan per sambungan: tidak perlu mengurai isi untuk tahu batasnya
                val rest = target.substring(7 + authority.length).ifEmpty { "/" }.let { if (it.startsWith("/")) it else "/$it" }
                val keep = lines.drop(1).filter { l -> l.isNotEmpty() && l.substringBefore(':').lowercase() !in HOP }
                up.getOutputStream().write((listOf("$method $rest HTTP/1.1") + keep + "Connection: close").joinToString("\r\n", postfix = "\r\n\r\n").toByteArray(Charsets.ISO_8859_1))
            }
            val back = pool.submit { copy(input, up.getOutputStream()); runCatching { up.shutdownOutput() } }
            copy(up.getInputStream(), out)
            runCatching { c.shutdownOutput() }
            runCatching { c.shutdownInput() }
            runCatching { back.get() }
        }
    }

    private fun dial(host: String, port: Int): Socket {
        var last: Exception = IOException("alamat tidak ditemukan")
        for (ip in lookup(host).take(4)) {
            if (!allowLocal && isLocal(ip)) { last = IOException("alamat lokal ditolak"); continue }
            val s = Socket()
            try { s.connect(InetSocketAddress(ip, port), 10_000); s.tcpNoDelay = true; s.keepAlive = true; return s } catch (e: IOException) { s.close(); last = e }
        }
        throw last
    }

    private fun refuse(out: OutputStream, code: Int) = out.write("HTTP/1.1 $code Gagal\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())

    private fun readHead(i: InputStream): String? {
        val b = StringBuilder()
        while (b.length < 65_536) { val c = i.read(); if (c < 0) return null; b.append(c.toChar()); if (b.endsWith("\r\n\r\n")) return b.substring(0, b.length - 4) }
        return null
    }

    private fun copy(from: InputStream, to: OutputStream) { try { from.copyTo(to, 64 * 1024) } catch (_: IOException) {} }

    companion object {
        private val HOP = setOf("connection", "proxy-connection", "proxy-authorization", "keep-alive")
        fun isLocal(a: InetAddress) = a.isLoopbackAddress || a.isSiteLocalAddress || a.isLinkLocalAddress || a.isAnyLocalAddress || a.isMulticastAddress || a.address.let { it.size == 16 && it[0].toInt() and 0xFE == 0xFC }
    }
}
