package com.ninonime.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
    }
    fun clear() { com.ninonime.app.ui.komik.KomikCache.clear(); access = null; keypass = ""; username = null; nnName = null; profile = null; isAdmin = false; needName = false; Library.forget(); MentionNames.clear(); Wallet.clear(); com.ninonime.app.data.Style.clear() }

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
}
