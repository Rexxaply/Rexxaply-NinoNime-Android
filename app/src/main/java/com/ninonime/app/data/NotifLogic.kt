package com.ninonime.app.data

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/**
 * Satu notifikasi di kotak lonceng. [kind]: "chat" = sebutan/balasan di chat publik ([refId] = id pesannya); "topup" = kabar koin;
 * "ninokuu" = notifikasi dari aplikasi manga Ninokuu (chapter baru, balasan, pengumuman; lihat [comicId], [chapter], [link]);
 * kosong = episode baru / balasan komentar NinoNime. Jenis tak dikenal tetap ditampilkan apa adanya (tidak pernah dibuang).
 */
data class Notif(
    val id: Long, val title: String, val body: String, val animeId: Int?, val episode: Int?, val cover: String, val read: Boolean, val at: Long?,
    val kind: String = "", val refId: Long? = null,
    /** Asal notifikasi ("ninokuu" / "" = NinoNime) + rujukan khusus Ninokuu. */
    val source: String = "", val comicId: String = "", val chapter: String = "", val link: String = "",
) {
    /** Berasal dari Ninokuu (kolom `kind`/`source` dari server, atau baris bertanda komik). */
    val fromNinokuu: Boolean get() = NotifLogic.isNinokuu(this)
}

/** Yang terjadi saat notifikasi diketuk. */
enum class NotifTap { CHAT, ANIME, NINOKUU, NONE }

/** Penguraian & aturan ketuk notifikasi; murni (diuji di jvm-tests). Tidak pernah melempar galat untuk data yang janggal. */
object NotifLogic {
    private fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull
    private fun JsonObject.lng(k: String): Long? = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.let { it.longOrNull ?: it.contentOrNull?.trim()?.toLongOrNull() }
    private fun JsonObject.int(k: String): Int? = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.let { it.intOrNull ?: it.contentOrNull?.trim()?.toIntOrNull() }
    private fun JsonObject.bool(k: String): Boolean = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.let { it.booleanOrNull ?: (it.contentOrNull?.lowercase() == "true") } ?: false

    private fun iso(s: String?): Long? = s?.takeIf { it.isNotBlank() }?.let { t ->
        runCatching { java.time.OffsetDateTime.parse(t).toInstant().toEpochMilli() }.getOrNull()
            ?: runCatching { java.time.LocalDate.parse(t.take(10)).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrNull()
    }

    /** Alamat gambar hanya https (gambar lain dibuang supaya tidak memuat sumber tak aman). */
    private fun https(u: String?) = u?.trim()?.takeIf { it.startsWith("https://") }.orEmpty()

    /** Satu baris `items` dari nn_notifs; null hanya bila bukan objek. Field kosong/tak dikenal diberi nilai aman. */
    fun parse(o: JsonObject?): Notif? {
        o ?: return null
        val source = o.str("source").orEmpty().trim().lowercase()
        val kind = o.str("kind").orEmpty().trim().lowercase().ifEmpty { if (source == "ninokuu") "ninokuu" else "" }
        val title = o.str("title").orEmpty().trim().take(200)
        val body = o.str("body").orEmpty().trim().take(500)
        return Notif(
            id = o.lng("id") ?: 0L, title = title.ifEmpty { if (kind == "ninokuu" || source == "ninokuu") "Ninokuu" else "Notifikasi" }, body = body,
            animeId = o.int("anime_id"), episode = o.int("episode"), cover = https(o.str("cover")), read = o.bool("read"),
            at = iso(o.str("created_at")), kind = kind, refId = o.lng("ref_id"),
            source = source, comicId = o.str("comic_id").orEmpty(), chapter = o.str("chapter").orEmpty().take(40), link = o.str("link").orEmpty().take(600),
        )
    }

    fun isNinokuu(n: Notif) = n.kind == "ninokuu" || n.source == "ninokuu"

    /** Ninokuu dan chat tidak pernah membuka halaman Info anime (id-nya bukan anime NinoNime); hanya notifikasi anime asli yang membukanya. */
    fun tap(n: Notif): NotifTap = when {
        isNinokuu(n) -> NotifTap.NINOKUU
        n.kind == "chat" -> NotifTap.CHAT
        n.animeId != null && n.animeId > 0 -> NotifTap.ANIME
        else -> NotifTap.NONE
    }

    /** Teks singkat saat notifikasi Ninokuu diketuk (Mode Baca belum dirilis → hanya info; sudah dibuka → arahkan ke Mode Baca). */
    fun ninokuuHint(n: Notif, readModeOpen: Boolean): String {
        val what = n.chapter.takeIf { it.isNotBlank() }?.let { "chapter $it" } ?: "kabar"
        return if (readModeOpen) "Buka Mode Baca (Ninokuu) untuk melihat $what." else "Ini $what dari Ninokuu. Buka aplikasi Ninokuu untuk melihatnya."
    }
}
