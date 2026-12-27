package com.ninonime.app.data.komik

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Aturan mengunduh banyak chapter sekaligus (murni, diuji di jvm-tests): satu chapter yang gagal tidak menghentikan sisanya. */
object ChapterBatch {
    const val TRIES = 3
    /** Gagal berturut-turut sebanyak ini = internet atau situsnya yang bermasalah; sisanya tidak dicoba dulu. */
    const val GIVE_UP = 3

    /** [failed] = yang gagal dan yang belum sempat dicoba, menurut urutan aslinya. [error] = alasan yang boleh dibaca pengguna, bila ada. */
    class Result<T>(val saved: Int, val failed: List<T>, val error: String)

    /** [one] mengembalikan false bila dibatalkan pengguna: berhenti tanpa menghitung sisanya sebagai gagal. */
    suspend fun <T> run(items: List<T>, one: suspend (index: Int, item: T) -> Boolean): Result<T> {
        val failed = ArrayList<T>(); var saved = 0; var streak = 0; var error = ""
        for ((i, x) in items.withIndex()) {
            try {
                if (!one(i, x)) return Result(saved, failed, error)
                saved++; streak = 0
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                failed += x; error = (e as? KomikError)?.message.orEmpty()      // galat jaringan mentah tidak untuk pengguna
                if (++streak >= GIVE_UP) { failed += items.drop(i + 1); break }
            }
        }
        return Result(saved, failed, error)
    }

    /** Status HTTP yang biasanya hilang sendiri: situs sedang membatasi atau kewalahan. */
    fun passing(code: Int): Boolean = code == 408 || code == 429 || code >= 500

    /** Ulangi [block] paling banyak [TRIES] kali selama galatnya sementara menurut [again], dengan jeda 2 lalu 6 detik. */
    suspend fun <T> retry(again: (Exception) -> Boolean, pause: suspend (Long) -> Unit = { delay(it) }, block: suspend () -> T): T {
        var n = 1
        while (true) {
            try { return block() } catch (e: CancellationException) { throw e } catch (e: Exception) { if (n >= TRIES || !again(e)) throw e }
            pause(if (n == 1) 2_000L else 6_000L); n++
        }
    }

    /** Kabar setelah antreannya habis; hanya diawali "Selesai" bila memang semuanya tersimpan. Kosong = tidak ada yang perlu dikabarkan. */
    fun summary(saved: Int, failed: Int, error: String): String = when {
        failed == 0 -> if (saved > 0) "Selesai · $saved chapter tersimpan" else ""
        saved > 0 -> "$saved chapter tersimpan, $failed gagal"
        else -> error.take(90).ifBlank { "$failed chapter gagal diunduh" }
    }
}

/** Satu komik di antrean unduhan yang disimpan di HP. [chapters] = id chapter dan nomornya, hanya yang belum terunduh. */
data class QueuedComic(val src: String, val id: String, val title: String, val cover: String, val format: String, val paused: Boolean, val chapters: List<Pair<String, String>>)

/** Isi berkas antrean: [waiting] dilanjutkan saat aplikasi dibuka, [failed] menunggu pengguna menekan "Coba lagi". */
data class ComicQueue(val waiting: List<QueuedComic> = emptyList(), val failed: List<QueuedComic> = emptyList()) {
    fun encode(): String = buildJsonObject { put("waiting", list(waiting)); put("failed", list(failed)) }.toString()

    companion object {
        private fun list(l: List<QueuedComic>) = buildJsonArray { l.filter { it.chapters.isNotEmpty() }.forEach { q -> add(buildJsonObject {
            put("src", q.src); put("id", q.id); put("title", q.title); put("cover", q.cover); put("format", q.format); put("paused", q.paused)
            put("chapters", buildJsonArray { q.chapters.forEach { (id, ch) -> add(buildJsonArray { add(JsonPrimitive(id)); add(JsonPrimitive(ch)) }) } })
        }) } }

        /** Entri yang rusak dilewati, yang lain tetap terbaca. */
        fun decode(raw: String): ComicQueue {
            val o = runCatching { Json.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return ComicQueue()
            fun read(k: String) = (o[k] as? JsonArray).orEmpty().mapNotNull { e ->
                val q = e as? JsonObject ?: return@mapNotNull null
                val l = (q["chapters"] as? JsonArray).orEmpty().mapNotNull { c -> (c as? JsonArray)?.takeIf { it.size == 2 }?.let { it[0].str() to it[1].str() }?.takeIf { it.first.isNotEmpty() } }
                if (q["src"].str().isEmpty() || q["id"].str().isEmpty() || l.isEmpty()) null
                else QueuedComic(q["src"].str(), q["id"].str(), q["title"].str(), q["cover"].str(), q["format"].str().ifEmpty { "CBZ" }, (q["paused"] as? JsonPrimitive)?.booleanOrNull == true, l)
            }
            return ComicQueue(read("waiting"), read("failed"))
        }
    }
}
