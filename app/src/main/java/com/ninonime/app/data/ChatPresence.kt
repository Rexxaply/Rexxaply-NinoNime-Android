package com.ninonime.app.data

import com.ninonime.app.BuildConfig
import com.ninonime.app.data.source.SourceHttp
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Jumlah pengguna "online" di Chat Publik secara realtime lewat Supabase Realtime Presence (WebSocket kecil, tanpa pustaka baru).
 * Dijalankan oleh layar Chat dalam `repeatOnLifecycle(STARTED)`: [session] suspend selama layar terlihat. Keluar dari layar / aplikasi ke latar
 * membatalkannya → `untrack` + `phx_leave` + tutup soket (tidak ada koneksi yang bocor). Putus jaringan → sambung ulang dengan jeda 2–30 detik;
 * selama tidak tersambung angka tetap dari RPC `nn_chat_ping` (cadangan lama), lihat [Chat.setOnlineLive].
 */
object ChatPresence {
    private const val TOPIC = "realtime:nn-chat-online"
    private const val HEARTBEAT_MS = 25_000L
    private const val ACK_MS = 10_000L      // heartbeat tanpa balasan sepanjang ini = soket dianggap mati → sambung ulang

    // soket panjang: tanpa batas baca/panggilan, keepalive tingkat OkHttp tambahan di luar heartbeat Phoenix
    private val client: OkHttpClient by lazy {
        SourceHttp.client.newBuilder().readTimeout(0, TimeUnit.MILLISECONDS).callTimeout(0, TimeUnit.MILLISECONDS)
            .pingInterval(25, TimeUnit.SECONDS).build()
    }

    /** Kunci presence: id akun bila masuk, selain itu id perangkat tamu yang tetap (satu perangkat = satu hitungan). */
    private fun presenceKey(): String {
        Supa.session?.userId?.takeIf { it.isNotBlank() }?.let { return it }
        val p = Supa.prefs()
        p.getString("nn_device_id", null)?.takeIf { it.isNotBlank() }?.let { return "g-$it" }
        val id = UUID.randomUUID().toString()
        p.edit().putString("nn_device_id", id).apply()
        return "g-$id"
    }

    private fun wsUrl() = BuildConfig.SUPABASE_URL.trimEnd('/').replaceFirst("https://", "wss://").replaceFirst("http://", "ws://") +
        "/realtime/v1/websocket?apikey=${BuildConfig.SUPABASE_ANON_KEY}&vsn=1.0.0"

    @Volatile private var live: Pair<WebSocket, AtomicInteger>? = null
    @Volatile private var typing = false
    @Volatile private var myName = ""
    @Volatile private var myAvatar = ""

    /** Id sesi aplikasi ini: yang mengetik di perangkat lain milik akun yang sama tetap terlihat, hanya diri sendiri yang disembunyikan. */
    private val sid: String = UUID.randomUUID().toString().take(12)

    private fun trackMsg(ref: Int) = PresenceBook.track(TOPIC, ref.toString(), java.time.Instant.now().toString(), typing, myName, myAvatar, sid, coming?.fx?.id.orEmpty(), coming?.plate.orEmpty())

    /** Belum sempat terkirim karena soketnya belum tersambung. */
    @Volatile private var coming: Entrance? = null

    /** Kabari yang sedang di chat bahwa kamu baru masuk, beserta efeknya. Ikut pada satu kabar presence saja. */
    fun enter(e: Entrance) {
        coming = e; myName = e.name; myAvatar = e.avatar
        live?.let { (ws, ref) -> if (ready) send(ws, ref) }
    }

    @Volatile private var ready = false
    private fun send(ws: WebSocket, ref: AtomicInteger) { if (ws.send(trackMsg(ref.incrementAndGet()))) coming = null }

    /** Kabari pengguna lain bahwa kamu sedang/berhenti mengetik (hanya bila sudah masuk). Dikirim sebagai pembaruan presence (kecil). */
    fun setTyping(on: Boolean, name: String = "", avatar: String = "") {
        if (on && Supa.session == null) return
        if (typing == on && (!on || (myName == name && myAvatar == avatar))) return
        typing = on; if (on) { myName = name; myAvatar = avatar }
        live?.let { (ws, ref) -> send(ws, ref) }
    }

    /** Tahan presence selama dipanggil; selesai hanya karena dibatalkan. */
    suspend fun session() {
        var backoff = 2_000L
        try {
            while (true) {
                val joined = runCatching { connectOnce() }.getOrDefault(false)
                Chat.setOnlineLive(null)           // tidak tersambung: kembali ke angka RPC
                Chat.updateTypers(emptyList())
                backoff = if (joined) 2_000L else (backoff * 2).coerceAtMost(30_000L)
                delay(backoff)
            }
        } finally {
            Chat.setOnlineLive(null); Chat.updateTypers(emptyList())
        }
    }

    /** Satu koneksi sampai putus. Mengembalikan true bila sempat bergabung (untuk mengatur jeda sambung ulang). */
    private suspend fun connectOnce(): Boolean = coroutineScope {
        val token = Supa.accessToken() ?: BuildConfig.SUPABASE_ANON_KEY
        val key = presenceKey()
        val book = PresenceBook("1")
        val refN = AtomicInteger(1)
        val closed = CompletableDeferred<Unit>()
        val joined = AtomicBoolean(false)
        val lastAck = AtomicInteger(0)
        val ws = client.newWebSocket(Request.Builder().url(wsUrl()).build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) { webSocket.send(PresenceBook.join(TOPIC, key, token, "1")) }
            override fun onMessage(webSocket: WebSocket, text: String) {
                when (val ev = book.handle(text)) {
                    PresenceBook.Ev.Joined -> {
                        joined.set(true)
                        ready = true; send(webSocket, refN)
                    }
                    is PresenceBook.Ev.Count -> { Chat.setOnlineLive(ev.n.coerceAtLeast(1)); Chat.updateTypers(book.typers(sid)); Enters.arrive(book.arrivals(sid)) }      // diri sendiri sudah pasti hadir
                    is PresenceBook.Ev.Beat -> lastAck.set(ev.ref)
                    PresenceBook.Ev.Dead -> { webSocket.cancel(); closed.complete(Unit) }
                    PresenceBook.Ev.None -> {}
                }
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { closed.complete(Unit) }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) { closed.complete(Unit) }
        })
        live = ws to refN
        val beat = launch {
            while (isActive) {
                delay(HEARTBEAT_MS)
                val r = refN.incrementAndGet()
                if (!ws.send(PresenceBook.heartbeat(r.toString()))) { ws.cancel(); closed.complete(Unit); break }
                delay(ACK_MS)
                // tak ada balasan (jaringan berganti / soket setengah mati): tutup & sambung ulang, angka dikoreksi dari server
                if (lastAck.get() < r) { ws.cancel(); closed.complete(Unit); break }
            }
        }
        try {
            closed.await()
        } finally {
            beat.cancel(); live = null; ready = false
            // keluar dengan rapi walau dibatalkan (layar ditutup / aplikasi ke latar): kabari server lalu tutup soket
            withContext(NonCancellable) {
                if (joined.get()) {
                    ws.send(PresenceBook.untrack(TOPIC, refN.incrementAndGet().toString()))
                    ws.send(PresenceBook.leave(TOPIC, refN.incrementAndGet().toString()))
                }
                ws.close(1000, null)
            }
            book.reset()
        }
        joined.get()
    }
}
