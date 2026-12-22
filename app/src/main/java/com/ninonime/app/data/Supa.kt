package com.ninonime.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
    // Server utama (laptop sendiri) dan cadangan (Supabase Cloud), seperti js/api.js versi web. Utama mati → pindah otomatis.
    private class Srv(val url: String, val key: String)
    private val MAIN = Srv(BuildConfig.SUPABASE_URL.trimEnd('/'), BuildConfig.SUPABASE_ANON_KEY)
    private val BACKUP = Srv(BuildConfig.FALLBACK_URL.trimEnd('/'), BuildConfig.FALLBACK_KEY)
    private val hasBackup = BACKUP.url.isNotEmpty() && BACKUP.key.isNotEmpty() && BACKUP.url != MAIN.url
    @Volatile private var useBackup = false
    private val BASE get() = (if (useBackup) BACKUP else MAIN).url
    private val KEY get() = (if (useBackup) BACKUP else MAIN).key
    /** true bila sedang memakai server cadangan (state Compose). */
    var onBackup by mutableStateOf(false)
        private set
    // token login hanya berlaku di server yang menerbitkannya → sesi cadangan disimpan terpisah
    private val sessKey get() = if (useBackup) "session:cadangan" else "session"
    const val RESET_URL = "https://ninokuu.site/ninonime/resetpassword/"
    const val VERIFY_URL = "https://ninokuu.site/ninonime/verified/"

    val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private val JSON_MT = "application/json".toMediaType()
    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS).readTimeout(25, TimeUnit.SECONDS).build()

    private lateinit var sp: SharedPreferences
    fun init(ctx: Context) { if (!::sp.isInitialized) { sp = ctx.getSharedPreferences("ninonime", Context.MODE_PRIVATE); session = readSession() } }
    fun prefs(): SharedPreferences = sp

    /** Sesi saat ini (state Compose: layar ikut berganti saat masuk/keluar). */
    var session by mutableStateOf<Session?>(null)
        private set

    private fun readSession(): Session? = sp.getString(sessKey, null)?.let {
        runCatching { json.decodeFromString(SessionJson.serializer(), it).toSession() }.getOrNull()
    }
    private fun setSession(o: JsonObject?) {
        val s = o?.let { sessionFrom(it) }
        session = s
        sp.edit().apply { if (s == null) remove(sessKey) else putString(sessKey, json.encodeToString(SessionJson.serializer(), SessionJson.from(s))) }.apply()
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

    private fun isDown(c: Int) = c == 502 || c == 503 || c == 504 || (c in 520..530)

    /** Satu permintaan mentah ke server yang sedang aktif. null = tidak tersambung. */
    private fun raw(method: String, path: String, body: JsonElement?, token: String?, prefer: String? = null): Pair<Int, String>? {
        val rb = Request.Builder().url(BASE + path).header("apikey", KEY)
        // kunci publishable (sb_…) bukan JWT: cukup di header apikey; Authorization hanya untuk token login
        if (token != null) rb.header("Authorization", "Bearer $token")
        if (prefer != null) rb.header("Prefer", prefer)
        val payload = (body ?: JsonObject(emptyMap())).toString().toRequestBody(JSON_MT)
        when (method) { "GET" -> rb.get(); "PUT" -> rb.put(payload); "PATCH" -> rb.patch(payload); "DELETE" -> rb.delete(payload); else -> rb.post(payload) }
        return try { http.newCall(rb.build()).execute().use { it.code to it.body?.string().orEmpty() } } catch (e: IOException) { null }
    }

    private var forceRefresh = false
    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var probeJob: Job? = null
    private var lastOn = 0L

    private fun probeMain(): Boolean = try {
        val r = Request.Builder().url(MAIN.url + "/rest/v1/app_config?select=key&limit=1").header("apikey", MAIN.key).build()
        probeHttp.newCall(r).execute().use { it.isSuccessful }
    } catch (e: IOException) { false }
    private val probeHttp: OkHttpClient by lazy { http.newBuilder().connectTimeout(6, TimeUnit.SECONDS).readTimeout(6, TimeUnit.SECONDS).build() }

    /** Dicatat di Cloud (tabel fallback_log): kapan dan berapa kali server cadangan dipakai. Gagal → diam. */
    private fun logBackup(event: String, detail: String) {
        if (!hasBackup) return
        if (event == "on") { if (System.currentTimeMillis() - lastOn < 10 * 60_000L) return; lastOn = System.currentTimeMillis() }
        bgScope.launch {
            runCatching {
                val b = buildJsonObject { put("event", event); put("app", "ninonime"); put("version", BuildConfig.VERSION_NAME); put("detail", detail.take(150)) }
                val r = Request.Builder().url(BACKUP.url + "/rest/v1/fallback_log").header("apikey", BACKUP.key).header("Prefer", "return=minimal")
                    .post(b.toString().toRequestBody(JSON_MT)).build()
                http.newCall(r).execute().close()
            }
        }
    }

    private fun switchTo(backup: Boolean, detail: String) {
        if (useBackup == backup) return
        useBackup = backup
        session = readSession()          // sesi milik server tujuan (null → masuk lagi di server itu)
        onBackup = backup
        logBackup(if (backup) "on" else "off", detail)
        probeJob?.cancel(); probeJob = null
        // server utama dites lagi tiap 90 detik; pulih → kembali
        // tanpa sesi di server cadangan pengguna tidak bisa berbuat apa-apa → server utama dicek lebih sering (8 dtk), jangan menunggu 90 dtk
        if (backup) probeJob = bgScope.launch {
            while (true) {
                delay(if (session == null) 8_000L else 90_000L)
                if (probeMain()) { withContext(Dispatchers.Main) { switchTo(false, "pulih") }; break }
            }
        }
    }

    /** Ada sesi login di server utama (tersimpan di HP) walau layar sedang di server cadangan. */
    val hasMainSession: Boolean get() = ::sp.isInitialized && sp.contains("session")

    /** Tombol "Coba lagi" di layar sambung ulang: uji server utama sekarang, pulih → kembali. Mengembalikan true bila pulih. */
    suspend fun retryMain(): Boolean {
        if (!useBackup) return true
        val ok = withContext(Dispatchers.IO) { probeMain() || run { Thread.sleep(800); probeMain() } }
        if (ok) switchTo(false, "pulih (manual)")
        return ok
    }

    private fun tryFailover(status: Int): Boolean {
        if (!hasBackup || useBackup) return false
        // HP yang baru bangun dari latar belakang: sambungan lama (keep-alive) sudah mati dan radio belum siap → buang semua sambungan lama,
        // lalu uji dua kali dengan jeda 1,5 dtk. Tanpa evictAll, uji ikut memakai sambungan mati yang sama dan ikut gagal.
        http.connectionPool.evictAll()
        if (probeMain()) return false                 // server utama sehat: galatnya milik permintaan ini saja
        Thread.sleep(1_500)
        if (probeMain()) return false
        switchTo(true, if (status > 0) "HTTP $status" else "tidak terjangkau")
        return true
    }

    private fun badToken(text: String) = Regex("PGRST30[123]|JWT|key type|invalid_token|bad_jwt", RegexOption.IGNORE_CASE).containsMatchIn(text)

    /**
     * Satu pintu semua permintaan. auth = pakai token login (diperbarui otomatis); token = token eksplisit (jangan dialihkan ke server lain);
     * failover = boleh pindah ke server cadangan bila server utama mati.
     */
    private suspend fun call(method: String, path: String, body: JsonElement?, auth: Boolean = false, token: String? = null, failover: Boolean = true, prefer: String? = null): JsonElement? = withContext(Dispatchers.IO) {
        var reauth = false; var moved = false
        var res: Pair<Int, String>? = null
        for (i in 0 until 3) {
            val t = token ?: if (auth) accessToken() else null
            res = raw(method, path, body, t, prefer)
            val (code, text) = res ?: (0 to "")
            // token ditolak (milik server lain / rusak): perbarui; refresh token juga ditolak → sesi dihapus, ulangi tanpa login
            if (res != null && code == 401 && auth && t != null && !reauth && badToken(text)) { reauth = true; forceRefresh = true; accessToken(); continue }
            if (res != null && !isDown(code)) break
            if (!moved && failover) { moved = true; if (tryFailover(code)) continue }
            break
        }
        val (code, text) = res ?: throw ApiError(NET_MSG)
        if (code !in 200..299) {
            val j = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull()
            val m = j?.let { it.str("error_description") ?: it.str("msg") ?: it.str("message") ?: it.str("error") } ?: "HTTP $code"
            throw ApiError(translate(m), code)
        }
        if (text.isBlank()) null else json.parseToJsonElement(text)
    }
    private suspend fun auth(path: String, body: JsonElement?, method: String = "POST", token: String? = null) =
        // refresh token dan token eksplisit milik satu server: jangan dialihkan ke server lain
        call(method, "/auth/v1$path", body, token = token, failover = token == null && !path.contains("grant_type=refresh_token"))

    // token akses yang masih berlaku (diperbarui otomatis 1 menit sebelum habis)
    private val refreshLock = Mutex()
    suspend fun accessToken(): String? {
        val s = session ?: return null
        if (!forceRefresh && s.expiresAt * 1000 - System.currentTimeMillis() > 60_000) return s.accessToken
        return refreshLock.withLock {
            val cur = session ?: return@withLock null
            if (!forceRefresh && cur.expiresAt * 1000 - System.currentTimeMillis() > 60_000) return@withLock cur.accessToken
            forceRefresh = false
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
    /**
     * Masuk memakai USERNAME lewat Edge Function `username-login`: username → email dipetakan di server, alamat email
     * tidak pernah dikirim ke aplikasi sebelum password benar. Jawabannya sama bentuknya dengan jawaban GoTrue.
     */
    suspend fun signInUsername(username: String, password: String) {
        val body = buildJsonObject { put("username", username.trim().lowercase()); put("password", password) }
        setSession(call("POST", "/functions/v1/username-login", body) as? JsonObject)
    }
    /** NinoNime PC: ambil sesi baru setelah kodenya disetujui dari HP (Edge Function `pc-login`). */
    suspend fun signInPc(code: String, secret: String) {
        setSession(call("POST", "/functions/v1/pc-login", buildJsonObject { put("code", code); put("secret", secret) }, failover = false) as? JsonObject)
        if (session == null) throw ApiError("Gagal masuk. Coba lagi.")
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
    /** Ganti password akun yang sedang masuk (akunnya satu dengan Ninokuu, jadi berlaku di keduanya). */
    suspend fun updatePassword(password: String) {
        val t = accessToken() ?: throw ApiError("Sesi berakhir. Masuk lagi.")
        auth("/user", buildJsonObject { put("password", password) }, method = "PUT", token = t)
    }
    suspend fun recover(email: String) { auth("/recover?redirect_to=" + enc(RESET_URL), buildJsonObject { put("email", email.trim()) }) }
    suspend fun signOut() {
        val t = session?.accessToken
        setSession(null)
        // scope=local: hanya sesi di HP ini yang keluar. Bawaan Supabase ("global") mengeluarkan SEMUA sesi akun,
        // termasuk Ninokuu di HP yang sama (akunnya satu).
        if (t != null) runCatching { auth("/logout?scope=local", null, token = t) }
    }

    // ---------- Masuk dengan Google & tautan identitas (id_token, Manual Linking + PKCE) ----------
    /** Satu identitas masuk yang tertaut ke akun (GET /auth/v1/user → identities). */
    data class Identity(val identityId: String, val provider: String, val email: String?)

    /** Tukar ID token Google + nonce MENTAH jadi sesi (Supabase meng-hash nonce lalu mencocokkannya dengan klaim di token). Token tidak pernah dicatat. */
    suspend fun signInWithIdToken(provider: String, idToken: String, rawNonce: String) {
        setSession(auth("/token?grant_type=id_token", buildJsonObject { put("provider", provider); put("id_token", idToken); put("nonce", rawNonce) }) as? JsonObject)
        if (session == null) throw ApiError("Gagal masuk. Coba lagi.")
    }

    /** Daftar identitas akun yang sedang masuk. */
    suspend fun identities(): List<Identity> {
        val t = accessToken() ?: throw ApiError("Sesi berakhir. Masuk lagi.")
        val u = auth("/user", null, method = "GET", token = t) as? JsonObject ?: return emptyList()
        val arr = u["identities"] as? kotlinx.serialization.json.JsonArray ?: return emptyList()
        return arr.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val id = o.str("identity_id") ?: return@mapNotNull null
            Identity(id, o.str("provider").orEmpty(), (o["identity_data"] as? JsonObject)?.str("email"))
        }
    }

    /** Alamat otorisasi untuk MENAUTKAN penyedia ke akun yang sedang masuk (PKCE, tanpa pengalihan HTTP otomatis). */
    suspend fun linkAuthorizeUrl(provider: String, redirectTo: String, challenge: String): String {
        val t = accessToken() ?: throw ApiError("Sesi berakhir. Masuk lagi.")
        val path = "/user/identities/authorize?provider=${enc(provider)}&redirect_to=${enc(redirectTo)}&code_challenge=${enc(challenge)}&code_challenge_method=s256&skip_http_redirect=true"
        val u = (auth(path, null, method = "GET", token = t) as? JsonObject)?.str("url")
        if (u == null || !u.startsWith("https://")) throw ApiError("Gagal memulai penautan. Coba lagi.")
        return u
    }

    /** Tukar kode PKCE dari tautan balik jadi sesi baru (pengguna yang sama, identitas bertambah). */
    suspend fun exchangePkce(code: String, verifier: String) {
        setSession(auth("/token?grant_type=pkce", buildJsonObject { put("auth_code", code); put("code_verifier", verifier) }) as? JsonObject)
    }

    /** Putuskan satu identitas. Server menolak bila itu satu-satunya cara masuk. */
    suspend fun unlinkIdentity(identityId: String) {
        val t = accessToken() ?: throw ApiError("Sesi berakhir. Masuk lagi.")
        auth("/user/identities/${enc(identityId)}", null, method = "DELETE", token = t)
    }

    // ---------- REST & RPC ----------
    suspend fun rest(path: String): JsonElement? = call("GET", "/rest/v1/$path", null, auth = true)
    suspend fun rpc(fn: String, args: JsonObject = JsonObject(emptyMap())): JsonElement? =
        call("POST", "/rest/v1/rpc/$fn", args, auth = true)
    /** Ubah baris lewat REST (PATCH), misalnya profiles?id=eq.<uid>. */
    suspend fun patch(path: String, body: JsonObject) { call("PATCH", "/rest/v1/$path", body, auth = true) }
    /** Tambah baris, atau ubah bila kunci [onConflict] sudah ada (POST + merge-duplicates). Hanya kolom di [body] yang berubah. */
    suspend fun upsert(table: String, body: JsonElement, onConflict: String, ignoreDuplicates: Boolean = false) {
        call("POST", "/rest/v1/$table?on_conflict=$onConflict", body, auth = true, prefer = (if (ignoreDuplicates) "resolution=ignore-duplicates" else "resolution=merge-duplicates") + ",return=minimal")
    }
    /** Hapus baris lewat REST (DELETE). [path] WAJIB berisi saringan (mis. library?source=eq.x&comic_id=eq.y); tanpa saringan ditolak. */
    suspend fun delete(path: String) {
        require(path.contains('?') && path.substringAfter('?').contains('=')) { "DELETE tanpa saringan ditolak" }
        call("DELETE", "/rest/v1/$path", null, auth = true, prefer = "return=minimal")
    }

    /** Unggah berkas ke Storage atas nama pengguna (folder pertama jalur harus id-nya sendiri, diatur server). */
    suspend fun storagePut(bucket: String, path: String, bytes: ByteArray, mime: String) = withContext(Dispatchers.IO) {
        val t = accessToken() ?: throw ApiError("Masuk dulu.")
        val rb = Request.Builder().url("$BASE/storage/v1/object/$bucket/" + path.split("/").joinToString("/") { enc(it) })
            .header("apikey", KEY).header("Authorization", "Bearer $t").header("x-upsert", "false")
            .post(bytes.toRequestBody(mime.toMediaType()))
        val (code, text) = try { http.newCall(rb.build()).execute().use { it.code to it.body?.string().orEmpty() } } catch (e: IOException) { throw ApiError(NET_MSG) }
        if (code !in 200..299) throw ApiError(translate(runCatching { (json.parseToJsonElement(text) as? JsonObject)?.str("message") }.getOrNull() ?: "Gagal mengunggah (HTTP $code)"), code)
    }

    /** Hapus berkas Storage milik sendiri; kegagalan diabaikan (hanya merapikan). */
    suspend fun storageRemove(bucket: String, path: String) = withContext(Dispatchers.IO) {
        val t = accessToken() ?: return@withContext
        val rb = Request.Builder().url("$BASE/storage/v1/object/$bucket/" + path.split("/").joinToString("/") { enc(it) })
            .header("apikey", KEY).header("Authorization", "Bearer $t").delete()
        runCatching { http.newCall(rb.build()).execute().close() }
        Unit
    }
    fun publicUrl(bucket: String, path: String) = if (path.startsWith("https://")) path else "$BASE/storage/v1/object/public/$bucket/" + path.split("/").joinToString("/") { enc(it).replace("+", "%20") }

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
