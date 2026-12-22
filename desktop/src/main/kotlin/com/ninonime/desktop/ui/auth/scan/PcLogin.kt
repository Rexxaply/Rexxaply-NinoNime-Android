package com.ninonime.desktop.ui.auth.scan

import com.ninonime.app.data.ApiError
import com.ninonime.app.data.Supa
import com.ninonime.app.data.bool
import com.ninonime.app.data.obj
import com.ninonime.app.data.str
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.security.MessageDigest
import java.security.SecureRandom

/** Permintaan ke server untuk masuk lewat HP; dipisah supaya alurnya bisa diuji tanpa server. */
interface PcLoginApi {
    /** Kode baru untuk QR. [hash] = sha256 dari rahasia milik PC ini. */
    suspend fun start(hash: String): String
    /** wait, seen, ok, no, used, atau old (lihat supabase/nn-pc-login.sql). */
    suspend fun state(code: String, secret: String): String
    /** Mengambil sesi setelah disetujui; aplikasi langsung masuk. */
    suspend fun open(code: String, secret: String)
}

object ServerPcLogin : PcLoginApi {
    private val device: String by lazy { System.getenv("COMPUTERNAME")?.takeIf { it.isNotBlank() } ?: "PC Windows" }

    override suspend fun start(hash: String): String {
        val r = Supa.rpc("nn_pc_login_start", buildJsonObject { put("p_hash", hash); put("p_device", device) }).obj()
        return r?.takeIf { it.bool("ok") }?.str("code") ?: throw ApiError(r?.str("error") ?: "Kode belum bisa dibuat.")
    }

    override suspend fun state(code: String, secret: String) =
        Supa.rpc("nn_pc_login_state", buildJsonObject { put("p_code", code); put("p_secret", secret) }).obj()?.str("state") ?: "old"

    override suspend fun open(code: String, secret: String) = Supa.signInPc(code, secret)
}

/** Rahasia sekali pakai milik PC. Tidak pernah tampil di QR, jadi yang memotret layar tidak bisa mengambil sesinya. */
class PcSecret {
    val value: String = hex(ByteArray(32).also { SecureRandom().nextBytes(it) })
    val hash: String = hex(MessageDigest.getInstance("SHA-256").digest(value.toByteArray()))
    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
}
