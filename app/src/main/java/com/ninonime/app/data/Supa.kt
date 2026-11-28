package com.ninonime.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/** Galat untuk ditampilkan ke pengguna (pesan sudah bahasa Indonesia). */
class ApiError(message: String, val status: Int = 0) : Exception(message)

/** Sesi login Supabase (disimpan di HP). */
data class Session(val accessToken: String, val refreshToken: String, val expiresAt: Long, val userId: String, val email: String)

/**
 * Koneksi ke Supabase yang SAMA dengan Ninokuu: Auth (masuk/daftar/lupa password), REST (tabel profiles Ninokuu)
 * dan RPC (fungsi nn_* di supabase/schema.sql repo NinoNime). Sama dengan js/api.js versi web, tanpa pustaka Supabase.
 */
object Supa {
    private const val NET_MSG = "Tidak ada koneksi internet. Periksa jaringanmu lalu coba lagi."
    private val BASE = BuildConfig.SUPABASE_URL.trimEnd('/')
    private val KEY = BuildConfig.SUPABASE_ANON_KEY
    const val RESET_URL = "https://ninokuu.site/ninonime/resetpassword/"
    const val VERIFY_URL = "https://ninokuu.site/ninonime/verified/"

    val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private val JSON_MT = "application/json".toMediaType()
    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS).readTimeout(25, TimeUnit.SECONDS).build()

    private lateinit var prefs: SharedPreferences
    fun init(ctx: Context) { if (!::prefs.isInitialized) { prefs = ctx.getSharedPreferences("ninonime", Context.MODE_PRIVATE); session = readSession() } }
    fun prefs(): SharedPreferences = prefs

    /** Sesi saat ini (state Compose: layar ikut berganti saat masuk/keluar). */
    var session by mutableStateOf<Session?>(null)
        private set

    private fun readSession(): Session? = prefs.getString("session", null)?.let {
        runCatching { json.decodeFromString(SessionJson.serializer(), it).toSession() }.getOrNull()
    }
    private fun setSession(o: JsonObject?) {
        val s = o?.let { sessionFrom(it) }
        session = s
        prefs.edit().apply { if (s == null) remove("session") else putString("session", json.encodeToString(SessionJson.serializer(), SessionJson.from(s))) }.apply()
    }
    private fun sessionFrom(o: JsonObject): Session? {
        val at = o.str("access_token") ?: return null
        val user = o["user"] as? JsonObject
        val exp = o["expires_at"]?.jsonPrimitive?.longOrNull
            ?: (System.currentTimeMillis() / 1000 + (o["expires_in"]?.jsonPrimitive?.longOrNull ?: 3600))
        return Session(at, o.str("refresh_token").orEmpty(), exp, user?.str("id").orEmpty(), user?.str("email").orEmpty())
    }

    // ---------- HTTP ----------
    private val T = listOf(
        Regex("Invalid login credentials", RegexOption.IGNORE_CASE) to "Username/email atau password salah.",
        Regex("Email not confirmed", RegexOption.IGNORE_CASE) to "Email belum dikonfirmasi. Cek kotak masuk (dan folder spam).",
        Regex("User already registered", RegexOption.IGNORE_CASE) to "Email ini sudah terdaftar. Silakan masuk.",
        Regex("Password should be at least", RegexOption.IGNORE_CASE) to "Password minimal 8 karakter.",
        Regex("rate limit", RegexOption.IGNORE_CASE) to "Terlalu banyak percobaan. Coba lagi beberapa saat lagi.",
        Regex("JWT expired", RegexOption.IGNORE_CASE) to "Sesi berakhir, silakan masuk lagi.",
    )
    private fun translate(m: String) = T.firstOrNull { it.first.containsMatchIn(m) }?.second ?: m

    private suspend fun call(method: String, url: String, body: JsonElement?, token: String?): JsonElement? = withContext(Dispatchers.IO) {
        val rb = Request.Builder().url(url).header("apikey", KEY)
        if (token != null) rb.header("Authorization", "Bearer $token")
        val payload = (body ?: JsonObject(emptyMap())).toString().toRequestBody(JSON_MT)
        when (method) { "GET" -> rb.get(); "PUT" -> rb.put(payload); else -> rb.post(payload) }
        try {
            http.newCall(rb.build()).execute().use { r ->
                val text = r.body?.string().orEmpty()
                if (!r.isSuccessful) {
                    val j = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull()
                    val m = j?.let { it.str("error_description") ?: it.str("msg") ?: it.str("message") ?: it.str("error") } ?: "HTTP ${r.code}"
                    throw ApiError(translate(m), r.code)
                }
                if (text.isBlank()) null else json.parseToJsonElement(text)
            }
        } catch (e: IOException) { throw ApiError(NET_MSG) }
    }
    private suspend fun auth(path: String, body: JsonElement?, method: String = "POST", token: String? = null) =
        call(method, "$BASE/auth/v1$path", body, token)

    // token akses yang masih berlaku (diperbarui otomatis 1 menit sebelum habis)
    private val refreshLock = Mutex()
    suspend fun accessToken(): String? {
        val s = session ?: return null
        if (s.expiresAt * 1000 - System.currentTimeMillis() > 60_000) return s.accessToken
        return refreshLock.withLock {
            val cur = session ?: return@withLock null
            if (cur.expiresAt * 1000 - System.currentTimeMillis() > 60_000) return@withLock cur.accessToken
            try {
                val r = auth("/token?grant_type=refresh_token", buildJsonObject { put("refresh_token", cur.refreshToken) }) as? JsonObject
                setSession(r); session?.accessToken
            } catch (e: ApiError) {
                if (e.status == 400 || e.status == 401) setSession(null)
                null
            }
        }
    }

    // ---------- Auth ----------
    suspend fun signIn(email: String, password: String) {
        setSession(auth("/token?grant_type=password", buildJsonObject { put("email", email.trim()); put("password", password) }) as? JsonObject)
    }
    /** true = perlu konfirmasi email dulu; false = langsung masuk. */
    suspend fun signUp(email: String, password: String, username: String): Boolean {
        val r = auth("/signup?redirect_to=" + enc(VERIFY_URL), buildJsonObject {
            put("email", email.trim()); put("password", password)
            put("data", buildJsonObject { put("nn_username", username) })
        }) as? JsonObject
        if (r?.str("access_token") != null) { setSession(r); return false }
        return true
    }
    suspend fun recover(email: String) { auth("/recover?redirect_to=" + enc(RESET_URL), buildJsonObject { put("email", email.trim()) }) }
    suspend fun signOut() {
        val t = session?.accessToken
        setSession(null)
        // scope=local: hanya sesi di HP ini yang keluar. Bawaan Supabase ("global") mengeluarkan SEMUA sesi akun,
        // termasuk Ninokuu di HP yang sama (akunnya satu).
        if (t != null) runCatching { auth("/logout?scope=local", null, token = t) }
    }

    // ---------- REST & RPC ----------
    suspend fun rest(path: String): JsonElement? = call("GET", "$BASE/rest/v1/$path", null, accessToken() ?: KEY)
    suspend fun rpc(fn: String, args: JsonObject = JsonObject(emptyMap())): JsonElement? =
        call("POST", "$BASE/rest/v1/rpc/$fn", args, accessToken() ?: KEY)
    fun publicUrl(bucket: String, path: String) = "$BASE/storage/v1/object/public/$bucket/" + path.split("/").joinToString("/") { enc(it).replace("+", "%20") }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
}

// ---------- bantuan JSON ----------
fun JsonObject.str(k: String): String? = (this[k] as? kotlinx.serialization.json.JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull
fun JsonObject.bool(k: String): Boolean = (this[k] as? kotlinx.serialization.json.JsonPrimitive)?.booleanOrNull ?: false
fun JsonElement?.obj(): JsonObject? = this as? JsonObject
fun JsonElement?.firstObj(): JsonObject? = (this as? kotlinx.serialization.json.JsonArray)?.firstOrNull()?.jsonObject

@kotlinx.serialization.Serializable
private data class SessionJson(val a: String, val r: String, val e: Long, val u: String, val m: String) {
    fun toSession() = Session(a, r, e, u, m)
    companion object { fun from(s: Session) = SessionJson(s.accessToken, s.refreshToken, s.expiresAt, s.userId, s.email) }
}
