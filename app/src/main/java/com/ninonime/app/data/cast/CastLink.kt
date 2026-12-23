package com.ninonime.app.data.cast

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.ninonime.app.data.Supa
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.Proxy
import java.net.SocketTimeoutException
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager

/** Penolakan dari PC; [unpaired] = PC tidak lagi mengenal HP ini. */
class CastError(message: String, val unpaired: Boolean = false) : Exception(message)

/** PC yang sudah dipasangkan, disimpan di HP ini (tidak ikut akun). */
object CastStore {
    /** Yang dikenal lewat akun lain tidak ikut. */
    fun all(): List<CastPc> = CastPc.parseList(Supa.prefs().getString("cast_pcs", null)).filter { it.account.isEmpty() || it.account == Supa.session?.userId }
    /** Komputer milik akun ini yang belum dikenal; [found] = yang sedang menyala di WiFi. null = server belum punya fungsinya atau tidak terjangkau. */
    suspend fun fromAccount(found: List<CastFound>): CastPc? {
        val uid = Supa.session?.userId ?: return null
        val l = try { Supa.rpc("nn_pc_list") as? JsonArray } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { null } ?: return null
        return CastPc.fromAccount(l, uid).firstNotNullOfOrNull { p -> found.firstOrNull { it.id == p.id }?.let { p.copy(host = it.host, port = it.port, name = it.name) } }?.also(::save)
    }
    fun last(): CastPc? { val l = all(); val id = Supa.prefs().getString("cast_last", null); return l.firstOrNull { it.id == id } ?: l.firstOrNull() }
    fun save(pc: CastPc) = Supa.prefs().edit().putString("cast_pcs", CastPc.toJson(all().filter { it.id != pc.id } + pc)).putString("cast_last", pc.id).apply()
    fun session(): CastSession? = CastSession.parse(Supa.prefs().getString("cast_session", null))
    fun saveSession(s: CastSession?) = Supa.prefs().edit().apply { if (s == null) remove("cast_session") else putString("cast_session", s.json().toString()) }.apply()
    fun remove(id: String) = Supa.prefs().edit().putString("cast_pcs", CastPc.toJson(all().filter { it.id != id })).apply()
}

/** Sambungan ke NinoNime PC di jaringan rumah: pencarian UDP dan perintah HTTPS dengan sertifikat yang disematkan. */
class CastLink(private val ctx: Context) {
    private companion object {
        const val PORT = 47820
        const val QUERY = "NINONIME-CAST?1"
        val JSON = "application/json".toMediaType()
    }

    /** WiFi/LAN secara eksplisit: saat WiFi tanpa internet atau VPN menyala, sambungan bawaan tidak lewat jaringan rumah. */
    @Suppress("DEPRECATION")
    private fun lan(): Network? {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return null
        return runCatching {
            cm.allNetworks.firstOrNull { n ->
                val c = cm.getNetworkCapabilities(n) ?: return@firstOrNull false
                !c.hasTransport(NetworkCapabilities.TRANSPORT_VPN) && (c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
            }
        }.getOrNull()
    }

    /** Alamat siaran tiap jaringan lokal; sebagian router membuang 255.255.255.255, dan mode hotspot tidak punya objek [Network]. */
    private fun broadcasts(): Set<InetAddress> {
        val out = linkedSetOf(InetAddress.getByName("255.255.255.255"))
        runCatching {
            NetworkInterface.getNetworkInterfaces()?.toList().orEmpty().filter { it.isUp && !it.isLoopback && !it.isPointToPoint }
                .forEach { n -> n.interfaceAddresses.forEach { a -> a.broadcast?.let(out::add) } }
        }
        return out
    }

    suspend fun discover(ms: Long = 1_500): List<CastFound> = withContext(Dispatchers.IO) {
        val out = LinkedHashMap<String, CastFound>()
        runCatching {
            DatagramSocket().use { s ->
                s.broadcast = true; s.soTimeout = 200
                lan()?.let { n -> runCatching { n.bindSocket(s) } }
                val q = QUERY.toByteArray(); val to = broadcasts(); val buf = ByteArray(1024)
                val end = System.nanoTime() + ms * 1_000_000; var sent = 0; var next = System.nanoTime()
                while (System.nanoTime() < end) {
                    ensureActive()
                    if (sent < 3 && System.nanoTime() >= next) {      // UDP bisa hilang di WiFi: tanya beberapa kali
                        to.forEach { a -> runCatching { s.send(DatagramPacket(q, q.size, a, PORT)) } }
                        sent++; next = System.nanoTime() + 400_000_000
                    }
                    val p = DatagramPacket(buf, buf.size)
                    try { s.receive(p) } catch (e: SocketTimeoutException) { continue }
                    CastFound.parse(String(p.data, 0, p.length), p.address.hostAddress.orEmpty())?.let { out.putIfAbsent(it.id, it) }
                }
            }
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
        out.values.toList()
    }

    private var cached: Triple<String, Network?, OkHttpClient>? = null

    /**
     * Sertifikat PC buatan sendiri, jadi yang diperiksa sidik jarinya: harus sama dengan yang disimpan saat pemasangan.
     * [fp] kosong hanya dipakai untuk membaca sertifikat sebelum pemasangan ([seen]); kebenarannya dibuktikan lewat kode ([pair]).
     * Sidik jari dibaca di sini, bukan dari `response.handshake`: OkHttp mengosongkan daftar sertifikat yang bukan dari CA dikenal.
     */
    @Synchronized
    private fun client(fp: String, net: Network?, seen: ((String) -> Unit)? = null): OkHttpClient {
        if (seen == null) cached?.let { (f, n, c) -> if (f == fp && n == net) return c }
        @SuppressLint("CustomX509TrustManager")
        val tm = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) { throw CertificateException() }
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                val got = chain?.firstOrNull()?.encoded?.let(CastProof::fingerprint) ?: throw CertificateException("tanpa sertifikat")
                if (seen != null) seen(got) else if (got != fp) throw CertificateException("sertifikat PC berubah")
            }
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
        val ssl = SSLContext.getInstance("TLS").apply { init(null, arrayOf(tm), null) }
        val c = OkHttpClient.Builder().proxy(Proxy.NO_PROXY).connectTimeout(4, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS)
            .apply { net?.let { socketFactory(it.socketFactory) } }
            .sslSocketFactory(ssl.socketFactory, tm).hostnameVerifier { _, _ -> true }.build()
        if (seen == null) cached = Triple(fp, net, c)
        return c
    }

    /** Kirim lewat WiFi secara eksplisit; bila sistem menolak jalur itu (mis. VPN), sekali lagi lewat jaringan bawaan. */
    private fun <T> send(fp: String, req: Request, seen: ((String) -> Unit)? = null, read: (Response) -> T): T {
        val net = lan()
        try { return client(fp, net, seen).newCall(req).execute().use(read) } catch (e: IOException) {
            // hanya kegagalan SEBELUM permintaan terkirim yang boleh diulang
            if (net == null || !CastErrors.beforeSend(e)) throw e
        }
        return client(fp, null, seen).newCall(req).execute().use(read)
    }

    private suspend fun call(pc: CastPc, method: String, path: String, body: JsonObject? = null): JsonObject = withContext(Dispatchers.IO) {
        val req = Request.Builder().url("https://${pc.host}:${pc.port}$path").header("Authorization", "Bearer ${pc.token}")
            .method(method, body?.toString()?.toRequestBody(JSON)).build()
        send(pc.fp, req) { r ->
            val o = runCatching { Json.parseToJsonElement(r.body?.string().orEmpty()) as? JsonObject }.getOrNull()
            if (!r.isSuccessful) throw CastError((o?.get("error") as? JsonPrimitive)?.contentOrNull ?: "PC membalas ${r.code}", unpaired = r.code == 401)
            o ?: throw CastError("Balasan PC tidak dikenal")
        }
    }

    suspend fun status(pc: CastPc): CastState = CastState.parse(call(pc, "GET", "/v1/status"))
    suspend fun play(pc: CastPc, payload: JsonObject): Long = (call(pc, "POST", "/v1/play", payload)["cast_id"] as? JsonPrimitive)?.longOrNull ?: 0L
    suspend fun control(pc: CastPc, action: String, value: Double = 0.0) { call(pc, "POST", "/v1/control", buildJsonObject { put("action", action); put("value", value) }) }
    suspend fun episodes(pc: CastPc, body: JsonObject) { call(pc, "POST", "/v1/episodes", body) }
    suspend fun forget(pc: CastPc) { call(pc, "DELETE", "/v1/pair") }

    /** Pastikan PC menyala; alamatnya dicari ulang bila berubah (DHCP). null = tidak ditemukan. */
    suspend fun reach(pc: CastPc): CastPc? {
        try { status(pc); return pc } catch (e: IOException) { /* alamat lama mati: cari lagi */ }
        val f = discover().firstOrNull { it.id == pc.id } ?: return null
        val now = pc.copy(host = f.host, port = f.port, name = f.name, desktop = f.desktop)
        status(now)      // PC menjawab pencarian tapi sambungannya gagal: galatnya disampaikan, bukan "tidak ditemukan"
        return now
    }

    /**
     * Pasangkan dengan kode 6 angka yang tampil di PC. Kode tidak dikirim, hanya buktinya (terikat sertifikat yang dilihat HP), lalu PC
     * wajib membuktikan bahwa ia juga tahu kodenya. Perangkat lain yang menyamar sebagai PC gagal di salah satu langkah.
     */
    suspend fun pair(f: CastFound, code: String, phone: String): CastPc = withContext(Dispatchers.IO) {
        var got: String? = null
        send("", Request.Builder().url("https://${f.host}:${f.port}/v1/status").build(), seen = { got = it }) { }
        val fp = got ?: throw CastError("Sertifikat PC tidak terbaca")
        if (!fp.startsWith(f.id)) throw CastError("PC ini tidak bisa dipastikan, coba cari ulang")
        val nonce = CastProof.hex(ByteArray(16).also { SecureRandom().nextBytes(it) })
        val key = CastProof.key(code, fp, nonce)
        val tmp = CastPc(f.id, f.name, f.host, f.port, fp, "", f.desktop)
        val o = call(tmp, "POST", "/v1/pair", buildJsonObject { put("name", phone); put("nonce", nonce); put("proof", CastProof.proof(key, "hp")) })
        val token = (o["token"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        val proof = (o["proof"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        if (token.isEmpty() || !CastProof.same(proof, CastProof.proof(key, "pc|$token"))) throw CastError("PC ini tidak bisa membuktikan kodenya")
        tmp.copy(token = token)
    }
}
