package com.ninonime.app.data

import android.content.Context
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.coroutines.resume

/**
 * "Masuk di PC" sisi HP: pindai QR di layar NinoNime PC, lihat nama PC-nya, lalu setujui atau tolak (supabase/nn-pc-login.sql).
 * Token login HP tidak pernah dikirim; PC mendapat sesinya sendiri dari server.
 */
object PcLogin {
    sealed interface Scan { data class Found(val code: String) : Scan; data object Cancelled : Scan; data object NotOurs : Scan; data object Unavailable : Scan }

    /** Pemindai bawaan Google Play services: tanpa izin kamera di aplikasi, gambarnya tidak pernah sampai ke NinoNime. */
    suspend fun scan(activity: Context): Scan = suspendCancellableCoroutine { c ->
        fun done(r: Scan) { if (c.isActive) c.resume(r) }
        try {
            val opt = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).enableAutoZoom().build()
            GmsBarcodeScanning.getClient(activity, opt).startScan()
                .addOnSuccessListener { b -> done(PcLoginCode.parse(b.rawValue.orEmpty())?.let { Scan.Found(it) } ?: Scan.NotOurs) }
                .addOnCanceledListener { done(Scan.Cancelled) }
                .addOnFailureListener { done(Scan.Unavailable) }
        } catch (e: Exception) { done(Scan.Unavailable) }
    }

    /** Nama PC yang meminta masuk. */
    suspend fun look(code: String): String {
        val r = call("nn_pc_login_look") { put("p_code", code) }
        return r.str("device") ?: "PC Windows"
    }

    suspend fun answer(code: String, ok: Boolean) { call("nn_pc_login_answer") { put("p_code", code); put("p_ok", ok) } }

    private suspend fun call(fn: String, args: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit): kotlinx.serialization.json.JsonObject {
        val r = try { Supa.rpc(fn, buildJsonObject(args)).obj() } catch (e: ApiError) { throw if (e.status == 404) ApiError("Masuk di PC belum aktif di server.") else e }
        if (r?.bool("ok") != true) throw ApiError(r?.str("error") ?: "Belum berhasil. Coba lagi.")
        return r
    }
}
