package com.ninonime.app.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

/** Adegan yang mirip gambar yang dikirim. [names] = nama judulnya dari yang paling mungkin ada di sumber; [sure] = 0..100. */
data class Scene(val id: Int, val names: List<String>, val episode: String, val from: Double, val to: Double, val sure: Int, val image: String, val adult: Boolean) {
    val title get() = names.firstOrNull().orEmpty()
    val at: String get() { val s = from.toInt().coerceAtLeast(0); return "%d:%02d".format(s / 60, s % 60) }
}

/** Membaca jawaban trace.moe (murni, uji SceneLogicTest). */
object SceneLogic {
    /** Di bawah ini hasilnya lebih sering salah daripada benar. */
    const val SURE = 87

    fun trouble(code: Int): String? = when (code) {
        in 200..299 -> null
        402 -> "Jatah cari gambar bulan ini sudah habis. Jatahnya kembali tanggal 1."
        429 -> "Tunggu pencarian sebelumnya selesai, lalu coba lagi."
        400, 413, 415 -> "Gambar ini tidak bisa dibaca. Coba gambar lain."
        else -> "Pencariannya sedang sibuk. Coba lagi sebentar."
    }

    /** Satu judul muncul sekali, dengan adegan yang paling mirip. 18+ dibuang. */
    fun parse(text: String): List<Scene> {
        val o = runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return emptyList()
        return (o["result"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.mapNotNull(::scene).filter { !it.adult && it.names.isNotEmpty() && it.sure >= 60 }.sortedByDescending { it.sure }.distinctBy { it.id }.take(6)
    }

    private fun scene(o: JsonObject): Scene? {
        fun JsonObject.s(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        fun JsonObject.d(k: String) = (this[k] as? JsonPrimitive)?.doubleOrNull ?: 0.0
        val a = o["anilist"] as? JsonObject ?: return null; val t = a["title"] as? JsonObject
        val names = (listOfNotNull(t?.s("romaji"), t?.s("english")) + (a["synonyms"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim() }).filter { n -> n.any { it in 'a'..'z' || it in 'A'..'Z' } }.distinct()
        // episode bisa angka, teks, daftar, atau kosong (film)
        val ep = when (val e = o["episode"]) { is JsonArray -> e.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.joinToString(", "); is JsonPrimitive -> e.contentOrNull.orEmpty(); else -> "" }
        return Scene((a["id"] as? JsonPrimitive)?.intOrNull ?: return null, names, ep, o.d("from"), o.d("to"), (o.d("similarity") * 100).toInt().coerceIn(0, 100), o.s("image").takeIf { it.startsWith("https://") }.orEmpty(), (a["isAdult"] as? JsonPrimitive)?.contentOrNull == "true")
    }
}
