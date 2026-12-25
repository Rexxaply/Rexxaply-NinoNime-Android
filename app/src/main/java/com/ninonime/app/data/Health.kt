package com.ninonime.app.data

import android.content.Context
import com.ninonime.app.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Pencatat galat ringan (supabase/nn-health.sql). Hemat egress: crash disimpan di HP lalu dikirim SEKALI saat aplikasi dibuka lagi,
 * galat sumber/pemutar dikirim paling banyak 5 kali per sesi aplikasi dan tidak dikirim ulang bila pesannya sama. Server menolak
 * lebih dari 30 catatan per akun per hari. Tidak ada data pribadi: hanya jenis, sumber, pesan singkat, versi.
 */
object ErrorLog {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sent = HashSet<String>()
    private const val MAX_PER_SESSION = 5
    private var prefs: android.content.SharedPreferences? = null

    fun install(ctx: Context) {
        prefs = ctx.applicationContext.getSharedPreferences("nn_errlog", Context.MODE_PRIVATE)
        val old = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching {
                val top = e.stackTrace.take(3).joinToString(" < ") { "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}" }
                prefs?.edit()?.putString("crash", "${e.javaClass.simpleName}: ${e.message.orEmpty().take(120)} @ $top")?.commit()
            }
            old?.uncaughtException(t, e)
        }
    }

    /** Kirim crash yang tertunda dari sesi sebelumnya (dipanggil setelah masuk). */
    fun flush() {
        val p = prefs ?: return
        val c = p.getString("crash", null) ?: return
        p.edit().remove("crash").apply()
        post("crash", "app", c)
    }

    /** Catat galat sumber/pemutar. [ctx] = id sumber atau nama layar. */
    fun report(kind: String, ctx: String, msg: String) {
        val key = "$kind|$ctx|${msg.take(60)}"
        synchronized(sent) { if (sent.size >= MAX_PER_SESSION || !sent.add(key)) return }
        post(kind, ctx, msg)
    }

    private fun post(kind: String, ctx: String, msg: String) {
        if (Supa.session == null) return
        scope.launch {
            runCatching {
                Supa.rpc("nn_log_error", buildJsonObject { put("p_kind", kind); put("p_ctx", ctx); put("p_msg", msg); put("p_ver", BuildConfig.VERSION_NAME) })
            }
        }
    }
}

data class HealthError(val kind: String, val ctx: String, val n: Long, val n24: Long, val users: Long, val last: String, val msg: String)
data class HealthDay(val day: String, val users: Long, val chat: Long, val comments: Long, val errors: Long)
data class HealthInfo(val errors: List<HealthError>, val days: List<HealthDay>)
data class OrphanInfo(val worker: String, val scanned: Long, val orphans: Long, val bytes: Long, val deleted: Long)

/** Data tab Kesehatan di panel developer. Semua fungsi server menolak non-admin. */
object Health {
    private fun JsonObject.s(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
    private fun JsonObject.l(k: String) = (this[k] as? JsonPrimitive)?.longOrNull ?: 0L

    suspend fun load(): HealthInfo {
        val o = Supa.rpc("nn_dev_health") as? JsonObject ?: JsonObject(emptyMap())
        val errs = (o["errors"] as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty().map { HealthError(it.s("kind"), it.s("ctx"), it.l("n"), it.l("n24"), it.l("users"), it.s("last"), it.s("msg")) }
        val days = (o["daily"] as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty().map { HealthDay(it.s("day"), it.l("users"), it.l("chat"), it.l("comments"), it.l("errors")) }
        return HealthInfo(errs, days)
    }

    suspend fun clearErrors() { Supa.rpc("nn_dev_errors_clear") }

    /** Cek (apply=false) atau hapus (apply=true) berkas yatim di dua Worker R2. */
    suspend fun orphans(apply: Boolean): List<OrphanInfo> {
        val token = Supa.accessToken() ?: throw ApiError("Masuk dulu.")
        val q = if (apply) "?apply=1" else ""
        return listOf("Stiker, avatar, banner, sampul" to "${StickerConfig.API}/admin/orphans$q", "Lagu & banner video" to "${ProfileMusic.API}/admin/orphans$q").map { (name, url) ->
            val (code, text) = kotlinx.coroutines.withContext(Dispatchers.IO) {
                val req = Request.Builder().url(url).header("Authorization", "Bearer $token")
                if (apply) req.post(ByteArray(0).toRequestBody())      // menghapus wajib POST, melihat cukup GET
                Supa.http.newCall(req.build()).execute().use { it.code to it.body?.string().orEmpty() }
            }
            val j = runCatching { Supa.json.parseToJsonElement(text) as? JsonObject }.getOrNull()
            if (code !in 200..299) throw ApiError((j?.get("error") as? JsonPrimitive)?.contentOrNull ?: "Gagal memeriksa (HTTP $code).")
            OrphanInfo(name, j?.l("scanned") ?: 0, j?.l("orphans") ?: 0, j?.l("bytes") ?: 0, j?.l("deleted") ?: 0)
        }
    }
}
