package com.ninonime.app.data

import android.content.Context
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlin.coroutines.resume

/**
 * "Masuk di PC" sisi HP: pindai QR di layar NinoNime PC, lihat nama PC-nya, lalu setujui atau tolak (supabase/nn-pc-login.sql).
 * Token login HP tidak pernah dikirim; PC mendapat sesinya sendiri dari server.
 */
object PcLogin {
    sealed interface Scan { data class Found(val code: String) : Scan; data object Cancelled : Scan; data object NotOurs : Scan; data object Unavailable : Scan }

    /** Pemindai bawaan Google Play services: tanpa izin kamera di aplikasi, gambarnya tidak pernah sampai ke NinoNime. */
    suspend fun scan(activity: Context): Scan = when (val r = read(activity)) {
        is Read.Text -> PcLoginCode.parse(r.text)?.let { Scan.Found(it) } ?: Scan.NotOurs
        Read.Cancelled -> Scan.Cancelled
        Read.Unavailable -> Scan.Unavailable
    }

    sealed interface Read { data class Text(val text: String) : Read; data object Cancelled : Read; data object Unavailable : Read }

    /** Isi kode QR apa pun yang dipindai. */
    suspend fun read(activity: Context): Read = suspendCancellableCoroutine { c ->
        fun done(r: Read) { if (c.isActive) c.resume(r) }
        try {
            val opt = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).enableAutoZoom().build()
            GmsBarcodeScanning.getClient(activity, opt).startScan()
                .addOnSuccessListener { b -> done(Read.Text(b.rawValue.orEmpty())) }
                .addOnCanceledListener { done(Read.Cancelled) }
                .addOnFailureListener { done(Read.Unavailable) }
        } catch (e: Exception) { done(Read.Unavailable) }
    }

    /** Nama PC yang meminta masuk. */
    suspend fun look(code: String): String {
        val r = call("nn_pc_login_look") { put("p_code", code) }
        return r.str("device") ?: "PC Windows"
    }

    /** PC yang sedang masuk ke akun ini. [seenAt] = terakhir NinoNime dibuka di sana. */
    class Pc(val id: String, val name: String, val seenAt: Long?)

    /** Daftar PC yang tersambung (supabase/nn-pc-hubung.sql + nn-pc-status.sql). */
    suspend fun linked(): List<Pc> = (Supa.rpc("nn_pc_list") as? JsonArray).orEmpty().mapNotNull { e ->
        val o = e as? JsonObject ?: return@mapNotNull null
        fun s(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
        Pc(s("id"), s("name").ifBlank { "PC" }, isoMs(s("seen_at"))).takeIf { it.id.isNotEmpty() }
    }

    /** Putuskan PC. true = akunnya juga keluar di sana; false = hanya sambungannya yang dilepas. */
    suspend fun out(id: String): Boolean {
        val r = call("nn_pc_out") { put("p_id", id) }
        com.ninonime.app.data.cast.CastStore.remove(id)
        return (r["ended"] as? JsonPrimitive)?.contentOrNull == "true"
    }

    suspend fun answer(code: String, ok: Boolean) { call("nn_pc_login_answer") { put("p_code", code); put("p_ok", ok) } }

    private suspend fun call(fn: String, args: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit): kotlinx.serialization.json.JsonObject {
        val r = try { Supa.rpc(fn, buildJsonObject(args)).obj() } catch (e: ApiError) { throw if (e.status == 404) ApiError("Masuk di PC belum aktif di server.") else e }
        if (r?.bool("ok") != true) throw ApiError(r?.str("error") ?: "Belum berhasil. Coba lagi.")
        return r
    }
}
