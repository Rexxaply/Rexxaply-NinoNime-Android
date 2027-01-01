package com.ninonime.app.data

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.ninonime.app.BuildConfig
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.security.MessageDigest
import java.security.SecureRandom
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** Profil Ninokuu (tabel profiles, Supabase yang sama): nama tampilan, EXP, peran. */
data class Profile(val name: String?, val exp: Long, val role: String?, val verified: Boolean, val avatar: String? = null)

/**
 * Akun NinoNime: akses keypass, username, profil Ninokuu. Sama dengan js/access.js, js/level.js, js/auth.js versi web.
 * Nilai terakhir disimpan di HP (per akun) supaya layar langsung tampil sebelum server menjawab.
 */
object Account {
    /** null = belum diketahui (belum pernah dicek di HP ini). */
    var access by mutableStateOf<Boolean?>(null)
        private set
    var keypass by mutableStateOf("")
        private set
    var username by mutableStateOf<String?>(null)
        private set
    var profile by mutableStateOf<Profile?>(null)
        private set
    /** Nama tampilan NinoNime (nn_profiles.display_name); null = belum diatur. */
    var nnName by mutableStateOf<String?>(null)
        private set
    /** Admin NinoNime (tabel nn_admins): boleh membuka Panel developer. Dicek ke server tiap masuk. */
    var isAdmin by mutableStateOf(false)
        private set
    /** Punya keypass tapi belum mengisi Nama Asli (nn_access → need_name): aplikasi menahan di layar isi nama. */
    var needName by mutableStateOf(false)
        private set

    private fun k(name: String) = "$name:${Supa.session?.userId ?: "-"}"

    /** Muat nilai tersimpan milik akun yang sedang masuk (dipanggil saat aplikasi dibuka / setelah masuk). */
    fun loadCached() {
        val p = Supa.prefs()
        access = if (p.contains(k("acc"))) p.getBoolean(k("acc"), false) else null
        keypass = p.getString(k("kp"), "").orEmpty()
        username = p.getString(k("user"), null)
        nnName = p.getString(k("dn"), null)
        isAdmin = p.getBoolean(k("adm"), false)
        needName = p.getBoolean(k("nn"), false)
        profile = p.getString(k("prof"), null)?.let { s ->
            runCatching { Supa.json.parseToJsonElement(s).obj() }.getOrNull()?.let(::profileOf)
        }
        Wallet.loadCached()
        com.ninonime.app.data.Style.load()
        NameLooks.load()
    }
    fun clear() { identityList = null; com.ninonime.app.ui.komik.KomikCache.clear(); access = null; keypass = ""; username = null; nnName = null; profile = null; isAdmin = false; needName = false; Library.forget(); AnimeLists.forget(); MentionNames.clear(); Wallet.clear(); com.ninonime.app.data.Style.clear(); NameLooks.clear() }

    private fun saveAccess(a: Boolean, code: String) {
        access = a; keypass = code
        Supa.prefs().edit().putBoolean(k("acc"), a).putString(k("kp"), code).apply()
    }

    /** Cek akses ke server (keypass bisa dicabut admin). */
    suspend fun refreshAccess() {
        if (Supa.session == null) return
        val r = Supa.rpc("nn_access").obj()
        // need_name = punya keypass, hanya kurang Nama Asli: akses tetap "ada" di HP, dan layar isi nama yang menahan
        val need = r?.bool("need_name") == true
        saveAccess(r?.bool("access") == true || need, r?.str("code").orEmpty())
        storeNeedName(need)
    }

    private fun storeNeedName(v: Boolean) {
        needName = v
        Supa.prefs().edit().putBoolean(k("nn"), v).apply()
    }

    /** Simpan Nama Asli (wajib). Gagal → ApiError dengan pesan server. Berhasil → akses dicek ulang, aplikasi terbuka. */
    suspend fun saveRealName(raw: String) {
        com.ninonime.app.data.RealName.error(raw)?.let { throw ApiError(it) }
        val r = Supa.rpc("nn_set_real_name", buildJsonObject { put("p_name", com.ninonime.app.data.RealName.clean(raw)) }).obj()
        if (r?.bool("ok") != true) throw ApiError(r?.str("error") ?: "Gagal menyimpan nama asli.")
        runCatching { refreshAccess() }
        if (needName) storeNeedName(false)      // server lama tanpa need_name: jangan tahan lagi setelah nama tersimpan
    }

    /** Cek ke server apakah akun ini admin (sama dengan api.rpc("nn_is_admin") versi web). */
    suspend fun refreshAdmin() {
        if (Supa.session == null) return
        val ok = (Supa.rpc("nn_is_admin") as? kotlinx.serialization.json.JsonPrimitive)?.content == "true"
        isAdmin = ok
        Supa.prefs().edit().putBoolean(k("adm"), ok).apply()
    }

    /** Lepas keypass dari akun ini (nn_release_keypass). Berhasil → akses dicek ulang, gerbang keypass muncul lagi. */
    suspend fun releaseKeypass() {
        val r = Supa.rpc("nn_release_keypass").obj()
        if (r?.bool("ok") != true) throw ApiError(r?.str("error") ?: "Gagal menghapus keypass.")
        runCatching { refreshAccess() }.onFailure { saveAccess(false, "") }
    }

    /** Tukar keypass. Gagal → ApiError dengan pesan dari server. */
    suspend fun redeem(code: String) {
        val r = Supa.rpc("nn_redeem_keypass", buildJsonObject { put("p_code", code) }).obj()
        if (r?.bool("access") != true) throw ApiError(r?.str("error") ?: "Keypass tidak valid.")
        saveAccess(true, r.str("code").orEmpty())
        runCatching { refreshAccess() }       // keypass sah, tapi Nama Asli mungkin belum diisi: ambil status need_name
    }

    /** Kode aktivasi untuk dikirim ke bot WhatsApp → (kode, email). */
    suspend fun requestActivation(): Pair<String, String> {
        val r = Supa.rpc("nn_request_activation").obj()
        if (r?.bool("ok") != true) throw ApiError(r?.str("error") ?: "Gagal membuat kode aktivasi.")
        return r.str("code").orEmpty() to r.str("email").orEmpty()
    }

    suspend fun claimUsername() {
        val u = runCatching { Supa.rpc("nn_claim_username").obj()?.str("username") }.getOrNull() ?: return
        username = u; Supa.prefs().edit().putString(k("user"), u).apply()
    }

    /** Simpan nama tampilan NinoNime di HP (null/kosong = dihapus). */
    fun saveNnName(n: String?) {
        nnName = n?.takeIf { it.isNotBlank() }
        Supa.prefs().edit().apply { if (nnName == null) remove(k("dn")) else putString(k("dn"), nnName) }.apply()
    }

    /** Ambil nama tampilan NinoNime dari server (nn_my_display_name). Galat jaringan / fungsi belum terpasang: nilai lama dipakai. */
    suspend fun refreshNnName() {
        if (Supa.session == null) return
        val r = runCatching { Supa.rpc("nn_my_display_name") }.getOrNull() ?: return
        saveNnName((r as? kotlinx.serialization.json.JsonPrimitive)?.takeIf { it.isString }?.content)
    }

    fun saveUsername(u: String) { username = u; Supa.prefs().edit().putString(k("user"), u).apply() }

    suspend fun refreshProfile() {
        val id = Supa.session?.userId ?: return
        // avatar_path ikut dibaca; bila kolomnya belum ada di server, jatuh ke kolom dasar
        val row = (runCatching { Supa.rest("profiles?id=eq.$id&select=name,exp,role,verified,avatar_path").firstObj() }.getOrNull()
            ?: runCatching { Supa.rest("profiles?id=eq.$id&select=name,exp,role,verified").firstObj() }.getOrNull()) ?: return
        profile = profileOf(row)
        Supa.prefs().edit().putString(k("prof"), row.toString()).apply()
    }
    private fun profileOf(o: kotlinx.serialization.json.JsonObject) =
        Profile(o.str("name"), o["exp"]?.jsonPrimitive?.longOrNull ?: 0, o.str("role"), o.bool("verified"),
            o.str("avatar_path")?.takeIf { it.isNotBlank() }?.let { Supa.publicUrl("avatars", it) })

    /** Nama tampilan: nama tampilan NinoNime → nama profil Ninokuu → username NinoNime → bagian depan email. */
    val displayName: String
        get() = nnName?.takeIf { it.isNotBlank() }
            ?: profile?.name?.takeIf { it.isNotBlank() }
            ?: username?.takeIf { it.isNotBlank() }
            ?: Supa.session?.email?.substringBefore('@')?.takeIf { it.isNotBlank() }
            ?: "kamu"

    // ---------- daftar / masuk ----------
    /** Username: huruf kecil, angka, titik, garis bawah; diawali huruf; 3–20 karakter. */
    val USER_RE = Regex("^[a-z][a-z0-9_.]{2,19}$")
    /** Saring masukan username: huruf besar diturunkan, karakter selain a-z 0-9 _ . dibuang. */
    fun cleanUsername(raw: String): String = raw.lowercase().filter { it in 'a'..'z' || it in '0'..'9' || it == '_' || it == '.' }.take(20)

    /** true = tersedia; pesan galat dari server bila tidak. */
    suspend fun usernameFree(u: String): Pair<Boolean, String?> {
        val r = Supa.rpc("nn_username_free", buildJsonObject { put("p_username", u) }).obj()
        return (r?.bool("free") == true) to r?.str("error")
    }
    suspend fun reserveUsername(u: String, email: String) {
        val r = Supa.rpc("nn_reserve_username", buildJsonObject { put("p_username", u); put("p_email", email.lowercase()) }).obj()
        if (r?.bool("ok") != true) throw ApiError(r?.str("error") ?: "Username sudah dipakai. Coba yang lain.")
    }
    /** Masuk dengan username ATAU email. Username diproses di server (Edge Function), email tidak pernah diminta ke server. */
    suspend fun signIn(userOrEmail: String, password: String) {
        val v = userOrEmail.trim()
        try {
            if (v.contains('@')) Supa.signIn(v, password) else Supa.signInUsername(v, password)
        } catch (e: ApiError) {
            // 429 = terlalu banyak percobaan: pesan dari server sudah menyebut menit tunggu
            if (e.status == 429) throw e
            // fungsi belum terpasang di server (404) → arahkan masuk lewat email
            if (e.status == 404 && !v.contains('@')) throw ApiError("Masuk dengan username belum tersedia. Masuk memakai email dulu.")
            if (e.status in listOf(400, 401, 422)) {
                if (Regex("confirm|konfirm", RegexOption.IGNORE_CASE).containsMatchIn(e.message.orEmpty()))
                    throw ApiError("Email belum dikonfirmasi. Cek kotak masuk atau spam.")
                throw ApiError("Username/email atau password salah.")
            }
            throw e
        }
        afterSignIn()
    }
    suspend fun afterSignIn() {
        loadCached()
        claimUsername()
        runCatching { refreshNnName() }
        runCatching { refreshAccess() }
        if (access == null) access = false      // belum pernah dicek & server tak terjangkau: tampilkan gerbang keypass
        runCatching { refreshProfile() }
        runCatching { refreshAdmin() }
        runCatching { Wallet.refresh() }
    }
    suspend fun signOut() { Supa.signOut(); clear() }

    // ================= Masuk dengan Google & tautan akun =================
    // Aturan: Client Secret TIDAK ada di APK (hanya Client ID Web, bukan rahasia); ID token, access token, dan nonce tidak pernah dicatat ke log.

    /** Naik tiap tautan Google berubah (ditautkan / diputus) → kartu Akun Google menyegarkan diri. */
    var googleTick by mutableIntStateOf(0)
        private set
    /** Client ID Web terisi di build ini (secret GOOGLE_WEB_CLIENT_ID). Kosong → tombol Google menampilkan pesan ramah. */
    val googleReady: Boolean get() = BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotBlank()

    private val rng = SecureRandom()
    private fun randomBytes(n: Int) = ByteArray(n).also { rng.nextBytes(it) }
    private fun sha256(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b)
    private fun hexLower(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
    private fun b64url(b: ByteArray) = Base64.encodeToString(b, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)

    /**
     * Masuk / daftar lewat Google (Credential Manager). rawNonce acak → SHA-256 heks huruf kecil dikirim ke Google;
     * idToken + rawNonce ditukar ke Supabase. Pengguna Google baru otomatis dibuatkan username unik. Gerbang keypass tetap berlaku.
     * Dibatalkan pengguna → ApiError ramah (bukan crash).
     */
    suspend fun signInWithGoogle(activityCtx: Context) {
        val cid = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()
        if (cid.isEmpty()) throw ApiError("Masuk dengan Google belum aktif di versi ini. Pakai username/email dulu ya.")
        val rawNonce = hexLower(randomBytes(32))
        val option = GetGoogleIdOption.Builder()
            .setServerClientId(cid)
            .setFilterByAuthorizedAccounts(false)
            .setAutoSelectEnabled(false)
            .setNonce(hexLower(sha256(rawNonce.toByteArray(Charsets.UTF_8))))
            .build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val result = try {
            CredentialManager.create(activityCtx).getCredential(activityCtx, request)
        } catch (e: GetCredentialCancellationException) {
            throw ApiError("Masuk dengan Google dibatalkan.")
        } catch (e: NoCredentialException) {
            throw ApiError("Tidak ada akun Google di HP ini. Tambahkan akun Google di Pengaturan HP, lalu coba lagi.")
        } catch (e: GetCredentialProviderConfigurationException) {
            throw ApiError("Layanan Google di HP ini belum siap. Perbarui Google Play Services, lalu coba lagi.")
        } catch (e: GetCredentialException) {
            throw ApiError("Gagal membuka Google. Coba lagi sebentar lagi.")
        }
        val cred = result.credential
        val idToken = try {
            if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL)
                GoogleIdTokenCredential.createFrom(cred.data).idToken
            else null
        } catch (e: GoogleIdTokenParsingException) { null }
        if (idToken.isNullOrEmpty()) throw ApiError("Jawaban Google tidak dikenali. Coba lagi.")
        try {
            Supa.signInWithIdToken("google", idToken, rawNonce)
        } catch (e: ApiError) {
            if (e.status == 0) throw e                      // tak ada koneksi: pesan jaringan apa adanya
            throw ApiError("Google menolak masuk. Coba lagi, atau pakai username/email.", e.status)
        }
        // layar masuk segera hilang saat sesi terisi (cakupan pemanggil dibatalkan) → lanjutan dijalankan di cakupan milik Account
        appScope.launch { runCatching { afterSignIn() }; runCatching { ensureUsername() } }
    }
    private val appScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main)

    private val usernameLock = Mutex()
    /** Pengguna Google baru belum punya username: buat otomatis dari bagian depan email (unik), lewat RPC reservasi yang sama dengan pendaftaran biasa. */
    private suspend fun ensureUsername() = usernameLock.withLock {
        claimUsername()
        if (username != null) return@withLock
        val em = Supa.session?.email.orEmpty()
        if (em.isBlank()) return@withLock
        var base = cleanUsername(em.substringBefore('@')).dropWhile { it !in 'a'..'z' }.take(15)
        if (base.length < 3) base = "nino"
        for (i in 0 until 6) {
            val cand = if (i == 0) base else base + (1000 + rng.nextInt(9000))
            if (!USER_RE.matches(cand)) continue
            try {
                if (!usernameFree(cand).first) continue
                reserveUsername(cand, em)
                claimUsername()
                if (username != null) return@withLock
            } catch (e: ApiError) { if (e.status == 0 && e.message?.contains("internet") == true) return@withLock }
        }
    }

    /** Identitas masuk yang tertaut ke akun ini (untuk kartu Akun Google). */
    suspend fun identities(): List<Supa.Identity> = Supa.identities().also { identityList = it }

    /** Hasil terakhir [identities] (null = belum dimuat); dipakai baris Email di halaman Akun untuk menandai akun yang hanya masuk lewat Google. */
    var identityList by mutableStateOf<List<Supa.Identity>?>(null); private set
    /** True bila SEMUA cara masuk akun ini hanyalah Google (tanpa password/email). */
    val onlyGoogle: Boolean get() = identityList?.let { l -> l.isNotEmpty() && l.all { it.provider == "google" } } == true

    /** Buka Chrome Custom Tab untuk MENAUTKAN Google ke akun yang sedang masuk (Manual Linking + PKCE). Hasilnya diterima [handleAuthCallback]. */
    suspend fun startGoogleLink(ctx: Context) {
        if (Supa.session == null) throw ApiError("Masuk dulu.")
        val verifier = b64url(randomBytes(48))
        val challenge = b64url(sha256(verifier.toByteArray(Charsets.US_ASCII)))
        val url = Supa.linkAuthorizeUrl("google", BuildConfig.AUTH_REDIRECT, challenge)
        Supa.prefs().edit().putString(GL_VERIFIER, verifier).putLong(GL_AT, System.currentTimeMillis()).apply()
        CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(ctx, Uri.parse(url))
    }
    private const val GL_VERIFIER = "gl_pkce_verifier"
    private const val GL_AT = "gl_pkce_at"

    /**
     * Tautan balik dari Custom Tab ([BuildConfig.AUTH_REDIRECT]?code=… atau ?error=…). Hanya diproses bila ada permintaan tautan yang menunggu
     * (verifier PKCE tersimpan ≤ 15 menit, sekali pakai). Mengembalikan pesan untuk ditampilkan.
     */
    suspend fun handleAuthCallback(uri: Uri): String {
        val p = Supa.prefs()
        val verifier = p.getString(GL_VERIFIER, null)
        val at = p.getLong(GL_AT, 0L)
        p.edit().remove(GL_VERIFIER).remove(GL_AT).apply()
        if (verifier.isNullOrEmpty() || System.currentTimeMillis() - at > 15 * 60_000L || Supa.session == null)
            return "Permintaan tautan sudah kedaluwarsa. Coba tautkan lagi dari halaman Akun."
        // Supabase menaruh galat di query atau fragmen; kode PKCE di query
        fun param(k: String) = uri.getQueryParameter(k) ?: runCatching { Uri.parse("x://x?" + uri.fragment.orEmpty()).getQueryParameter(k) }.getOrNull()
        val errCode = param("error_code"); val errDesc = param("error_description").orEmpty()
        if (errCode != null || param("error") != null) {
            return if (errCode == "identity_already_exists" || errDesc.contains("already", ignoreCase = true))
                "Akun Google itu sudah terhubung ke akun NinoNime lain. Pakai akun Google yang berbeda."
            else "Penautan Google dibatalkan atau gagal. Coba lagi."
        }
        val code = param("code") ?: return "Tautan balik tidak valid. Coba lagi."
        return try {
            Supa.exchangePkce(code, verifier)
            googleTick++
            "Akun Google berhasil ditautkan."
        } catch (e: ApiError) {
            if (e.status == 0) e.message.orEmpty()
            else if (e.message.orEmpty().contains("already", ignoreCase = true) || e.message.orEmpty().contains("sudah", ignoreCase = true))
                "Akun Google itu sudah terhubung ke akun NinoNime lain. Pakai akun Google yang berbeda."
            else "Gagal menautkan Google. Coba lagi."
        }
    }

    /** Putuskan satu identitas (id dari [identities]). Server menolak bila itu satu-satunya cara masuk; UI juga menonaktifkan tombolnya. */
    suspend fun unlinkIdentity(identityId: String) {
        try { Supa.unlinkIdentity(identityId) }
        catch (e: ApiError) {
            if (e.status == 0) throw e
            throw ApiError("Tidak bisa memutus tautan. Pastikan masih ada cara masuk lain (password).", e.status)
        }
        googleTick++
    }
}
