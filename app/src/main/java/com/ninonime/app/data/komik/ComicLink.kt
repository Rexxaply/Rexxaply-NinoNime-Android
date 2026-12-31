package com.ninonime.app.data.komik

import com.ninonime.app.data.OwnDomain
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Chapter yang ditunjuk tautan: nomornya ([label]) dan/atau id-nya ([id]). Salah satunya selalu terisi. */
data class ChapterRef(val label: String, val id: String = "")

/** Isi tautan chapter yang sudah diperiksa: aman langsung dibuka. */
data class ComicTarget(val src: String, val id: String, val chapter: ChapterRef)

/** Isi tautan sebelum ditulis: sumber, slug komik, nomor chapter, dan id chapter (hanya bila nomornya tidak cukup). Sekaligus kunci kode pendek di server. */
data class ComicShare(val src: String, val slug: String, val num: String, val chapterId: String)

/**
 * Tautan bagikan chapter komik (murni, uji ComicLinkTest): `https://ninokuu.id/c/<isi>` dan `ninonime://c/<isi>`. Isinya salah satu dari:
 * - kode pendek 8–10 huruf/angka ([code]), yang rinciannya disimpan server ([ChapterShare], supabase/nn-chapter-share.sql);
 * - token terenkripsi (paling sedikit 16 huruf, [parse]), dipakai saat server tidak terjangkau dan untuk tautan lama.
 *
 * Token = Base64URL tanpa `=` dari segel 10 byte + isi terenkripsi AES. Segelnya HMAC-SHA256 dari isinya dan sekaligus menjadi IV, jadi satu huruf saja
 * berubah membuat token ditolak, dan chapter yang sama selalu menghasilkan token yang sama.
 *
 * Kuncinya ikut di aplikasi (repo ini publik), jadi token hanya menyamarkan sumber dan judul dari orang yang melihat tautannya; siapa pun yang membaca kode
 * ini bisa membuat token sendiri. Karena itu isi token maupun jawaban server tetap diperiksa ([target]): hanya sumber yang ada di aplikasi dan slug biasa (bukan alamat situs lain), dan id
 * chapter tidak pernah dibuka langsung, hanya dicocokkan dengan daftar chapter komiknya ([find]).
 */
object ComicLink {
    private const val MAX = 2000
    private const val TAG = 10
    private val HEAD = Regex("^(?:https://${Regex.escape(OwnDomain.HOST)}/c/|ninonime://c/)", RegexOption.IGNORE_CASE)
    private val TOKEN = Regex("^[A-Za-z0-9_-]{16,1800}$")
    private val CODE = Regex("^[A-Za-z0-9]{8,10}$")
    private val LABEL = Regex("^[A-Za-z0-9](?:[A-Za-z0-9._-]{0,38}[A-Za-z0-9])?$")
    private val SLUG = Regex("^[\\p{L}\\p{N}_%][\\p{L}\\p{N}_%.-]{0,299}$")
    /** Sandi pendek sumber di dalam token. Hanya boleh ditambah: mengganti isinya mematikan tautan yang sudah beredar. */
    private val CODES = mapOf("komiku" to "k", "kiryuu" to "r", "shinigami" to "s", "westmanga" to "w", "bacakomik" to "b")

    // ---- segel dan sandi. Mengganti SEED mematikan semua tautan yang sudah beredar
    private const val SEED = "ninonime/c/1:7f0c2b9e5d1a4386"
    private fun key(use: String) = MessageDigest.getInstance("SHA-256").digest("$SEED/$use".toByteArray(Charsets.UTF_8))
    private val aesKey by lazy { SecretKeySpec(key("isi"), "AES") }
    private val macKey by lazy { SecretKeySpec(key("segel"), "HmacSHA256") }
    private fun seal(plain: ByteArray) = Mac.getInstance("HmacSHA256").run { init(macKey); doFinal(plain) }.copyOf(TAG)
    private fun crypt(mode: Int, tag: ByteArray, data: ByteArray) =
        Cipher.getInstance("AES/CTR/NoPadding").run { init(mode, aesKey, IvParameterSpec(tag.copyOf(16))); doFinal(data) }

    /** Byte pertama = pengacak: dicoba berurutan sampai tokennya hanya huruf dan angka (atau paling tidak ujungnya), karena `-` dan `_` di ujung sering terpotong aplikasi chat. */
    private fun encode(text: String): String {
        val body = text.toByteArray(Charsets.UTF_8); var edge: String? = null; var any = ""
        for (salt in 0..255) {
            val plain = byteArrayOf(salt.toByte()) + body; val tag = seal(plain)
            val t = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArrayOutputStream().apply { write(tag); write(crypt(Cipher.ENCRYPT_MODE, tag, plain)) }.toByteArray())
            if (t.all(Char::isLetterOrDigit)) return t
            if (edge == null && t.first().isLetterOrDigit() && t.last().isLetterOrDigit()) edge = t
            any = t
        }
        return edge ?: any
    }

    /** Isi token; null = rusak, terpotong, atau diubah. */
    private fun decode(token: String): String? = runCatching {
        val all = Base64.getUrlDecoder().decode(token)
        if (all.size < TAG + 2 || Base64.getUrlEncoder().withoutPadding().encodeToString(all) != token) return null       // satu isi = satu tulisan
        val tag = all.copyOf(TAG); val plain = crypt(Cipher.DECRYPT_MODE, tag, all.copyOfRange(TAG, all.size))
        if (!MessageDigest.isEqual(tag, seal(plain))) return null
        String(plain, 1, plain.size - 1, Charsets.UTF_8)
    }.getOrNull()

    /** Slug komik [id] di sumbernya; null = bukan id komik yang sah. */
    private fun slug(src: String, id: String): String? = when (src) {
        "komiku" -> KomikuParser.slug(id)
        "kiryuu" -> runCatching { KiryuuParser.slug(id) }.getOrNull()
        else -> id
    }?.takeIf { SLUG.matches(it) && ".." !in it }

    /** Slug dan id komik untuk tautan halaman Info ([com.ninonime.app.data.TitleLink]), dengan pemeriksaan yang sama. */
    internal fun comicSlug(src: String, id: String, sources: Set<String>): String? = if (src in sources) slug(src, id) else null
    internal fun comicId(src: String, item: String, sources: Set<String>): String? =
        item.takeIf { src in sources && SLUG.matches(it) }?.let { slug(src, it) }?.let { if (src == "komiku") KomikuParser.id(it) else it }

    private fun num(s: String) = s.trim().replace(',', '.').toBigDecimalOrNull()?.stripTrailingZeros()
    private fun same(a: String, b: String) = a == b || num(a).let { it != null && it == num(b) }
    private fun clean(s: String) = s.length <= 600 && s.none { it.isISOControl() || it == '\uFFFD' }

    /** Isi tautan chapter [c]; [all] = semua chapter komiknya. null = tidak bisa ditautkan (sumber di luar [sources], atau id-nya janggal). */
    fun share(src: String, id: String, c: KomikChapter, all: List<KomikChapter>, sources: Set<String>): ComicShare? {
        if (src !in sources) return null
        val comic = slug(src, id) ?: return null
        val label = c.ch.trim().takeIf { LABEL.matches(it) && ".." !in it }.orEmpty()
        // id chapter hanya ikut bila nomornya tidak cukup (kosong, tidak biasa, atau dipakai lebih dari satu chapter), supaya tautannya tetap pendek
        val chId = if (label.isNotEmpty() && (c.id.isEmpty() || all.count { same(it.ch.trim(), label) } <= 1)) "" else c.id
        if ((label.isEmpty() && chId.isEmpty()) || !clean(chId)) return null
        return ComicShare(src, comic, label, chId)
    }

    /** Tautan bertoken: panjang, tetapi bisa dibuat tanpa internet. */
    fun tokenUrl(s: ComicShare): String? = "${OwnDomain.SITE}/c/${encode(listOf(CODES[s.src] ?: s.src, s.slug, s.num, s.chapterId).joinToString("\n"))}".takeIf { it.length <= MAX }
    /** Tautan berkode pendek; null bila [code] dari server tidak berbentuk kode. */
    fun codeUrl(code: String?): String? = code?.takeIf { CODE.matches(it) }?.let { "${OwnDomain.SITE}/c/$it" }

    /** Teks yang dibagikan: judul dan chapter, lalu tautannya di baris kedua. */
    fun text(title: String, label: String, url: String?): String =
        listOfNotNull(listOf(title.trim(), if (label.isBlank()) "" else "Ch. ${label.trim()}").filter { it.isNotEmpty() }.joinToString(" · ").ifEmpty { null }, url).joinToString("\n")

    /** Apakah [url] memang tautan chapter (sah maupun rusak). */
    fun isLink(url: String?): Boolean = url != null && HEAD.containsMatchIn(url)

    private fun body(url: String?): String? = url?.takeIf { it.length <= MAX }?.let { u ->
        HEAD.find(u)?.let { u.substring(it.range.last + 1).substringBefore('?').substringBefore('#').trimEnd('/', '.', ',', ')') }
    }

    /** Kode pendek di [url]; null bila isinya bukan kode (token, atau rusak). */
    fun code(url: String?): String? = body(url)?.takeIf { CODE.matches(it) }

    /** Isi tautan bertoken; null = rusak, diubah, atau menunjuk ke yang tidak boleh dibuka dari luar. */
    fun parse(url: String?, sources: Set<String>): ComicTarget? {
        val f = body(url)?.takeIf { TOKEN.matches(it) }?.let(::decode)?.split('\n')?.takeIf { it.size == 4 } ?: return null
        return target(ComicShare(CODES.entries.firstOrNull { it.value == f[0] }?.key ?: f[0], f[1], f[2], f[3]), sources)
    }

    /** Pemeriksaan isi, sama untuk token dan jawaban server: siapa pun bisa membuat keduanya. */
    fun target(s: ComicShare, sources: Set<String>): ComicTarget? {
        val src = s.src; val label = s.num; val chId = s.chapterId
        if (src !in sources) return null
        val slug = s.slug.takeIf { SLUG.matches(it) }?.let { slug(src, it) } ?: return null
        if (label.isNotEmpty() && (!LABEL.matches(label) || ".." in label)) return null
        if ((label.isEmpty() && chId.isBlank()) || !clean(chId)) return null
        return ComicTarget(src, if (src == "komiku") KomikuParser.id(slug) else slug, ChapterRef(label, chId))
    }

    /** Chapter yang dimaksud di daftar [all]: id yang sama, lalu nomornya persis, lalu nomor yang senilai ("01" = "1"). null = tidak ada. */
    fun find(all: List<KomikChapter>, ref: ChapterRef): KomikChapter? =
        (if (ref.id.isEmpty()) null else all.firstOrNull { it.id == ref.id })
            ?: ref.label.takeIf { it.isNotEmpty() }?.let { l -> all.firstOrNull { it.ch.trim() == l } ?: all.firstOrNull { same(it.ch, l) } }

    /** Hanya untuk uji: token sah dengan isi sembarang, seperti yang bisa dibuat orang yang membaca kode ini. */
    internal fun forge(vararg field: String): String = "${OwnDomain.SITE}/c/${encode(field.joinToString("\n"))}"
}
