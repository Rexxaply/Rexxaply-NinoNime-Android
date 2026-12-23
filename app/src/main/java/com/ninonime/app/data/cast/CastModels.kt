package com.ninonime.app.data.cast

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/* Bagian murni dari Cast ke PC (tanpa API Android, diuji jvm-tests). Protokol: pc/PROTOKOL.md. */

private fun JsonObject.s(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
private fun JsonObject.b(k: String) = (this[k] as? JsonPrimitive)?.booleanOrNull
private fun JsonObject.l(k: String) = (this[k] as? JsonPrimitive)?.longOrNull ?: 0L

/** PC yang menjawab pencarian di WiFi. [id] = awal sidik jari sertifikatnya, [desktop] = aplikasi NinoNime penuh (bukan penerima Cast saja). */
data class CastFound(val id: String, val name: String, val host: String, val port: Int, val desktop: Boolean = false) {
    companion object {
        private val ID = Regex("[0-9a-f]{16}")

        /** Jawaban datang dari jaringan: bentuk yang tidak dikenal diabaikan (null). */
        fun parse(raw: String, host: String): CastFound? {
            val o = runCatching { Json.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return null
            val id = o.s("id"); val port = (o["port"] as? JsonPrimitive)?.intOrNull ?: 0
            if (!ID.matches(id) || port !in 1..65535) return null
            return CastFound(id, cleanName(o.s("name")), host, port, o.s("app") == "desktop")
        }

        fun cleanName(s: String): String = s.filter { it >= ' ' && it != '\u007f' }.trim().take(60).ifEmpty { "PC" }
    }
}

/** PC yang sudah dipasangkan. [fp] = SHA-256 sertifikat (hex), [token] = kunci milik HP ini. */
data class CastPc(val id: String, val name: String, val host: String, val port: Int, val fp: String, val token: String, val desktop: Boolean = false,
    /** Dikenal lewat akun ini (tanpa kode); kosong = dipasangkan dengan kode. */
    val account: String = "",
) {
    fun json(): JsonObject = buildJsonObject { put("id", id); put("name", name); put("host", host); put("port", port); put("fp", fp); put("token", token); if (desktop) put("app", "desktop"); if (account.isNotEmpty()) put("acct", account) }

    companion object {
        fun parseList(raw: String?): List<CastPc> =
            (runCatching { Json.parseToJsonElement(raw.orEmpty()) as? JsonArray }.getOrNull()).orEmpty().mapNotNull { e ->
                val o = e as? JsonObject ?: return@mapNotNull null
                CastPc(o.s("id"), o.s("name"), o.s("host"), o.l("port").toInt(), o.s("fp"), o.s("token"), o.s("app") == "desktop", o.s("acct"))
                    .takeIf { it.id.isNotEmpty() && it.fp.length == 64 && it.token.isNotEmpty() && it.port in 1..65535 }
            }
        /** Daftar komputer milik akun dari server (supabase/nn-pc-hubung.sql); alamatnya baru diketahui setelah ditemukan di WiFi. */
        fun fromAccount(l: JsonArray, uid: String): List<CastPc> = l.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            CastPc(o.s("id"), CastFound.cleanName(o.s("name")), "", 0, o.s("fp"), o.s("token"), true, uid).takeIf { it.fp.length == 64 && it.fp.startsWith(it.id) && it.id.length == 16 && it.token.length == 64 }
        }

        fun toJson(l: List<CastPc>): String = JsonArray(l.map { it.json() }).toString()
    }
}

/**
 * Tontonan yang dikenal kedua sisi (judul, sumber, episode), bukan sekadar alamat video. Dengan ini NinoNime Desktop mencari server dan episode
 * berikutnya sendiri, dan HP bisa meneruskan apa yang diputar di PC. 18+ tidak pernah ditulis di sini.
 */
data class CastWatch(
    val animeId: Int, val title: String, val cover: String, val category: String, val sourceId: String, val sourceKey: String,
    val episode: Int, val total: Int = 0, val server: String = "", val quality: String = "",
) {
    fun json(): JsonObject = buildJsonObject {
        put("id", animeId); put("title", title); put("cover", cover); put("category", category); put("source", sourceId); put("key", sourceKey)
        put("episode", episode); put("total", total); put("server", server); put("quality", quality)
    }
    fun session(pcId: String, castId: Long, uid: String, now: Long) =
        CastSession(pcId, castId, uid, animeId, title, cover, category, sourceId, sourceKey, episode, total, server, quality, now)

    companion object {
        fun parse(o: JsonObject?): CastWatch? {
            if (o == null) return null
            fun t(k: String, max: Int) = o.s(k).filter { it >= ' ' && it != '\u007f' }.take(max)
            return CastWatch(o.l("id").toInt(), t("title", 300), t("cover", 2_000), t("category", 20), t("source", 40), t("key", 2_000), o.l("episode").toInt(), o.l("total").toInt().coerceIn(0, 100_000), t("server", 80), t("quality", 40))
                .takeIf { it.animeId != 0 && it.title.isNotBlank() && it.episode > 0 && it.category != "MATURE" }
        }
    }
}

/** Trek subtitle / audio video yang sedang diputar di PC. */
data class CastTrack(val id: Long, val label: String, val selected: Boolean)

/** Keadaan pemutaran di PC. [ask] = kode episode yang dipilih di PC (0 = tidak ada).
 * [full] / [pinned] null = NinoNime PC versi lama yang belum mengenal perintah itu. */
data class CastState(
    val state: String, val castId: Long, val posMs: Long, val durMs: Long, val volume: Int, val error: String, val http: Int,
    val subs: List<CastTrack> = emptyList(), val audios: List<CastTrack> = emptyList(),
    val muted: Boolean = false, val full: Boolean? = null, val locked: Boolean = false, val ask: Int = 0, val pinned: Boolean? = null,
    /** Tontonan di NinoNime Desktop; null = penerima Cast, atau video yang hanya dikenal lewat alamatnya. */
    val watch: CastWatch? = null,
    /** Tombol "Lanjutkan di HP" baru saja ditekan di PC. */
    val handoff: Boolean = false,
) {
    /** Video masih ada di layar PC. */
    val live: Boolean get() = state == "playing" || state == "paused" || state == "buffering" || state == "loading"

    companion object {
        fun parse(o: JsonObject) = CastState(o.s("state"), o.l("cast_id"), o.l("pos_ms"), o.l("dur_ms"), o.l("volume").toInt().coerceIn(0, 100), o.s("error"), o.l("http").toInt(),
            tracks(o, "subs"), tracks(o, "audios"), o.b("muted") == true, o.b("fullscreen"), o.b("locked") == true, o.l("ask").toInt(), o.b("pinned"), CastWatch.parse(o["watch"] as? JsonObject), o.b("handoff") == true)

        private fun tracks(o: JsonObject, k: String): List<CastTrack> = (o[k] as? JsonArray).orEmpty().take(60).mapNotNull { e ->
            val t = e as? JsonObject ?: return@mapNotNull null
            CastTrack(t.l("id"), CastFound.cleanName(t.s("label")), t.b("selected") == true).takeIf { it.id > 0 }
        }
    }
}

/**
 * Video yang terakhir dikirim HP ini, disimpan supaya HP bisa menyambung lagi setelah aplikasi ditutup. [castId] unik per pemutaran di PC,
 * jadi sesi lama tidak akan cocok dengan video lain. [title] kosong = judul 18+: tidak ditulis ke penyimpanan dan tidak dipulihkan sendiri.
 */
data class CastSession(
    val pcId: String, val castId: Long, val uid: String, val animeId: Int, val title: String, val cover: String, val category: String,
    val sourceId: String, val sourceKey: String, val episode: Int, val total: Int, val server: String, val quality: String, val at: Long = 0,
) {
    fun same(s: CastState): Boolean = castId > 0 && s.castId == castId
    fun fresh(now: Long): Boolean = now - at in 0..MAX_AGE

    fun json(): JsonObject = buildJsonObject {
        put("pc", pcId); put("cast", castId); put("uid", uid); put("id", animeId); put("t", title); put("c", cover); put("k", category)
        put("s", sourceId); put("sk", sourceKey); put("ep", episode); put("n", total); put("sv", server); put("q", quality); put("at", at)
    }

    companion object {
        private const val MAX_AGE = 12 * 3_600_000L

        fun parse(raw: String?): CastSession? {
            val o = runCatching { Json.parseToJsonElement(raw.orEmpty()) as? JsonObject }.getOrNull() ?: return null
            return CastSession(
                o.s("pc"), o.l("cast"), o.s("uid"), o.l("id").toInt(), o.s("t"), o.s("c"), o.s("k"), o.s("s"), o.s("sk"),
                o.l("ep").toInt(), o.l("n").toInt(), o.s("sv"), o.s("q"), o.l("at"),
            ).takeIf { it.pcId.isNotEmpty() && it.castId > 0 && it.animeId != 0 && it.episode > 0 }
        }
    }
}

/** Pembuktian kode pemasangan; hasilnya harus sama persis dengan pc/cast/pair.go. */
object CastProof {
    private const val ROUNDS = 200_000

    fun key(code: String, fp: String, nonce: String): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(code.toCharArray(), "ninonime-cast|$fp|$nonce".toByteArray(), ROUNDS, 256)).encoded

    fun proof(key: ByteArray, msg: String): String =
        hex(Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }.doFinal(msg.toByteArray()))

    fun same(a: String, b: String): Boolean = MessageDigest.isEqual(a.toByteArray(), b.toByteArray())
    fun fingerprint(der: ByteArray): String = hex(MessageDigest.getInstance("SHA-256").digest(der))
    fun hex(b: ByteArray): String = b.joinToString("") { "%02x".format(it) }
}

/** Menerjemahkan galat jaringan ke PC supaya jelas harus memeriksa apa. */
object CastErrors {
    /** Sambungan TCP belum terbentuk: belum ada yang terkirim. */
    fun beforeSend(e: Throwable): Boolean = when (e) {
        is java.net.ConnectException, is java.net.NoRouteToHostException -> true
        is java.net.SocketTimeoutException -> e.message.orEmpty().contains("connect", true)
        is java.net.SocketException -> e.message.orEmpty().let { it.contains("EPERM") || it.contains("Binding", true) }
        else -> false
    }

    fun text(e: Throwable, host: String): String = when {
        beforeSend(e) -> "PC terlihat, tapi sambungannya ditahan ($host). Biasanya firewall Windows: pasang ulang NinoNime PC dan izinkan."
        e is javax.net.ssl.SSLException -> "Sambungan aman ke PC gagal: ${e.message.orEmpty().take(120)}"
        e is java.net.SocketTimeoutException -> "PC terlalu lama menjawab. Coba lagi."
        else -> "PC tidak bisa dihubungi: ${e.javaClass.simpleName} ${e.message.orEmpty().take(120)}".trim()
    }
}
