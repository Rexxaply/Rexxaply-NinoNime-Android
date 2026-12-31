package com.ninonime.app.data.komik

import java.net.URLDecoder
import java.util.Base64
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Satu komik di daftar (Beranda / Cari). [src] = id sumber (komiku, kiryuu, bacakomik, shinigami, …). */
data class KomikItem(val src: String, val id: String, val title: String, val cover: String, val type: String, val score: String, val alt: String,
    /** Nomor chapter terbaru dan genre bila daftarnya memuat itu. [rating] = skor yang baru dipakai rak HP tegak (Shinigami). */
    val chapter: String = "", val genres: List<String> = emptyList(), val rating: String = "",
)

data class KomikPageList(val items: List<KomikItem>, val hasNext: Boolean)

data class KomikChapter(val id: String, val ch: String, val title: String, val at: String, val url: String)

data class KomikDetail(
    val src: String, val id: String, val title: String, val cover: String, val desc: String, val status: String,
    val tags: List<String>, val author: String, val score: String, val views: String, val url: String,
    val chapters: List<KomikChapter>, val moreOffset: Int?, val type: String = "", val publisher: String = "",
)

/** Halaman satu chapter: [ref] = Referer untuk gambar, [images] = alamat gambar berurutan. */
data class KomikPageSet(val ref: String, val images: List<String>)

/** Galat dari server/sumber. [blocked] = sumber menolak server (Cloudflare) → coba lewat jaringan HP. */
class KomikError(message: String, val blocked: Boolean = false) : Exception(message)

/** Pembaca JSON longgar: nilai bisa string/angka/null atau tidak ada. */
internal fun JsonElement?.str(): String = (this as? JsonPrimitive)?.contentOrNull.orEmpty()
internal fun JsonElement?.obj(): JsonObject? = this as? JsonObject
internal fun JsonElement?.arr(): JsonArray = this as? JsonArray ?: JsonArray(emptyList())
/** Nama-nama di daftar `[{"name":…}]`. */
internal fun JsonElement?.names(): List<String> = arr().map { it.obj()?.get("name").str() }.filter { it.isNotEmpty() }

object KomikModels {
    /** Jika respons berisi {error, blocked} lempar [KomikError]. */
    fun checkError(o: JsonObject) {
        val e = o["error"].str()
        if (e.isNotEmpty()) throw KomikError(e, (o["blocked"] as? JsonPrimitive)?.contentOrNull == "true")
    }

    private fun item(src: String, o: JsonObject): KomikItem? {
        val id = o["id"].str()
        if (id.isEmpty()) return null
        return KomikItem(src, id, o["title"].str(), KomikImg.direct(o["cover"].str()), o["type"].str(), o["score"].str(), o["alt"].str())
    }

    fun parseBrowse(src: String, o: JsonObject): KomikPageList {
        checkError(o)
        val items = o["items"].arr().mapNotNull { (it as? JsonObject)?.let { x -> item(src, x) } }
        val next = (o["hasNext"] as? JsonPrimitive)?.contentOrNull
        return KomikPageList(items, next == "true")
    }

    fun parseChapters(a: JsonArray): List<KomikChapter> = a.mapNotNull {
        val c = it as? JsonObject ?: return@mapNotNull null
        val id = c["id"].str()
        if (id.isEmpty()) null else KomikChapter(id, c["ch"].str(), c["title"].str(), c["at"].str(), c["url"].str())
    }.distinctBy { it.id }   // id ganda membuat LazyColumn crash ("Key … was already used")

    fun parseDetail(src: String, id: String, o: JsonObject): KomikDetail {
        checkError(o)
        val m = o["manga"].obj() ?: throw KomikError("Komik tidak ditemukan")
        val tags = m["tags"].arr().mapNotNull { t -> (t as? JsonObject)?.get("name").str().ifEmpty { t.str() }.ifEmpty { null } }
        return KomikDetail(
            src, id, m["title"].str(), KomikImg.direct(m["cover"].str()), m["desc"].str(), m["status"].str(), tags,
            m["author"].str(), m["score"].str(), m["views"].str(), m["url"].str(),
            parseChapters(o["chapters"].arr()), o["more"].obj()?.get("offset").str().toIntOrNull(),
            type = m["type"].str().ifEmpty { tags.firstOrNull { it.lowercase() in KomikFilters.TYPES }.orEmpty() }.lowercase(),
            publisher = m["publisher"].str(),
        )
    }

    /** Sambungan daftar chapter ("more_chapters"): {chapters:[…], more?:{offset}} */
    fun parseMore(o: JsonObject): Pair<List<KomikChapter>, Int?> {
        checkError(o)
        return parseChapters(o["chapters"].arr()) to o["more"].obj()?.get("offset").str().toIntOrNull()
    }

    /**
     * Pratinjau daftar chapter di Detail Komik (urut menurun: terbaru di atas, terlama di bawah):
     * 3 chapter terbaru di atas, lalu chapter [lastChId] (TERAKHIR DIBACA) di paling bawah bila belum termasuk 3 terbaru.
     * Bila [lastChId] sudah masuk 3 terbaru atau kosong, tampilkan maksimal 4 chapter terbaru tanpa duplikat.
     */
    fun previewChapters(chapters: List<KomikChapter>, lastChId: String?): List<KomikChapter> {
        val newest = chapters.take(3)
        val cur = lastChId?.let { id -> chapters.firstOrNull { it.id == id } }
        return if (cur != null && newest.none { it.id == cur.id }) newest + cur else chapters.take(4)
    }
}

/** Gambar: alamat proxy server (…/functions/v1/ninokuu-api?img=…&ref=…) dibuka kembali jadi alamat asli (hemat egress Supabase). */
object KomikImg {
    private val PROXY = Regex("/functions/v1/ninokuu-api(-dev)?\\?")

    /**
     * Alamat proxy server (bertanda tangan, dari respons "pages") per alamat asli halaman. Dipakai hanya sebagai cadangan
     * bila gambar gagal dimuat langsung dari situs (diblokir/menolak HP), sama seperti web Ninokuu. Tidak dipakai lebih dulu
     * supaya kuota server tetap hemat.
     */
    private val proxyOf = java.util.concurrent.ConcurrentHashMap<String, String>()
    fun rememberProxy(direct: String, proxy: String) {
        if (liveMirror(direct) != direct) return          // tanda tangannya untuk cermin yang sudah mati: percuma dicoba
        if (proxyOf.size > 3000) proxyOf.clear(); proxyOf[direct] = proxy
    }
    fun proxyFor(url: String): String? = proxyOf[url] ?: proxyOf[direct(url)]

    /**
     * Cara muat langsung yang terbukti berhasil per host gambar: true = TANPA Referer (seperti <img referrerpolicy="no-referrer">
     * di Ninokuu), false = dengan Referer situs. Belum diketahui → dengan Referer (perilaku lama), kecuali host di [NO_REF_HOST]. Dipelajari saat salah satu
     * cara berhasil, supaya halaman berikutnya tidak perlu menunggu cara yang gagal dulu.
     */
    private val noRefHost = java.util.concurrent.ConcurrentHashMap<String, Boolean>()
    fun hostOf(url: String): String = runCatching { java.net.URI(direct(url)).host.orEmpty().lowercase() }.getOrDefault("")
    /** Penyimpanan gambar chapter Kiryuu dan Komiku: menolak (403) permintaan yang membawa Referer situsnya. */
    private val NO_REF_HOST = Regex("(^|\\.)berkasdrive\\.com$|^image\\d+\\.komiku\\.to$")
    fun prefersNoRef(url: String): Boolean = hostOf(url).let { noRefHost[it] ?: NO_REF_HOST.containsMatchIn(it) }
    fun learn(url: String, noRef: Boolean) { val h = hostOf(url); if (h.isNotEmpty() && noRefHost[h] != noRef) { if (noRefHost.size > 200) noRefHost.clear(); noRefHost[h] = noRef } }

    /** Header penanda untuk klien gambar: kirim permintaan tanpa Referer (penanda dibuang sebelum dikirim). */
    const val NO_REF_HEADER = "X-NN-No-Referer"

    /** Alamat asli bila [url] adalah alamat proxy; selain itu apa adanya. */
    fun direct(url: String): String = parts(url).first

    private val DEAD_THUMB = Regex("^https://thumbnail\\.komiku\\.(?!to/)[a-z]+/", RegexOption.IGNORE_CASE)

    /** thumbnail.komiku.org (dan domain lama lain) sudah tidak ada di DNS → thumbnail.komiku.to. Berlaku juga untuk sampul lama yang tersimpan (riwayat/koleksi). */
    /** Domain sampul Komiku bisa diganti lewat Panel developer → Domain Ninokuu (kosong = thumbnail.komiku.to). */
    /** Diisi [KomikSourceConfig] (berkas ini murni supaya bisa diuji di JVM). */
    @Volatile var coverHost: String = ""
    private val ANY_THUMB = Regex("^https://thumbnail\\.komiku\\.[a-z]+/", RegexOption.IGNORE_CASE)
    fun liveThumb(u: String): String {
        val h = coverHost
        return if (h.isNotEmpty()) ANY_THUMB.replaceFirst(u, "https://$h/") else DEAD_THUMB.replaceFirst(u, "https://thumbnail.komiku.to/")
    }

    /** (alamat asli, Referer yang diminta proxy atau ""). */
    fun parts(url: String): Pair<String, String> {
        val (a, r) = rawParts(url)
        return liveMirror(liveKiryuu(liveThumb(a))) to liveKiryuu(r)
    }

    private val DEAD_MIRROR = Regex("^https://[a-z0-9-]+\\.edgerelay\\.cc/komikdesu/images/baca/", RegexOption.IGNORE_CASE)

    /**
     * Cermin gambar chapter Kiryuu `*.edgerelay.cc` ditutup Cloudflare (semua permintaan 403, dari mana pun). Berkas yang sama ada di
     * penyimpanan asalnya dengan jalur yang sama; situs Kiryuu sendiri pindah ke sana saat cerminnya gagal.
     */
    fun liveMirror(u: String): String = DEAD_MIRROR.replaceFirst(u, "https://direct-stor.berkasdrive.com/komikcast_info/gambar_komik/")

    private val ANY_KIRYUU = Regex("^https://(?:v\\d+\\.kiryuu\\.to|kiryuu\\.(?:net|io))(?=/|$)", RegexOption.IGNORE_CASE)
    /** Situs baca Kiryuu yang berlaku. Diisi [KomikSourceConfig]. */
    @Volatile var kiryuuSite: String = "https://v8.kiryuu.to"

    /** Kiryuu berganti domain dengan jalur gambar yang sama (v7 → v8.kiryuu.to): sampul & Referer lama yang tersimpan (riwayat/koleksi) dialihkan ke domain yang berlaku. */
    fun liveKiryuu(u: String): String = ANY_KIRYUU.replaceFirst(u, java.util.regex.Matcher.quoteReplacement(kiryuuSite))

    private fun rawParts(url: String): Pair<String, String> {
        val m = PROXY.find(url) ?: return url to ""
        val q = url.substring(m.range.last + 1).split('&').mapNotNull {
            val i = it.indexOf('='); if (i < 0) null else it.substring(0, i) to runCatching { URLDecoder.decode(it.substring(i + 1), "UTF-8") }.getOrDefault("")
        }.toMap()
        val d = q["img"].orEmpty()
        return if (d.startsWith("https://", ignoreCase = true)) d to q["ref"].orEmpty() else url to ""
    }

    /** Referer bawaan untuk sampul: asal (scheme://host/) situs gambar. */
    fun originOf(url: String): String {
        val i = url.indexOf("://"); if (i < 0) return ""
        val j = url.indexOf('/', i + 3)
        return (if (j < 0) url else url.substring(0, j)) + "/"
    }
}

/** Id rute: sumber + id komik dijadikan satu bagian rute aman (id Komiku berupa URL penuh, mengandung '/'). */
object KomikRoute {
    fun enc(src: String, id: String): String = Base64.getUrlEncoder().withoutPadding().encodeToString("$src\n$id".toByteArray(Charsets.UTF_8))
    fun dec(s: String): Pair<String, String>? = runCatching {
        val t = String(Base64.getUrlDecoder().decode(s), Charsets.UTF_8)
        val i = t.indexOf('\n'); if (i <= 0) null else t.substring(0, i) to t.substring(i + 1)
    }.getOrNull()?.takeIf { it.second.isNotEmpty() }
}

/** Waktu relatif ("4 mnt lalu") dari stempel ISO-8601 dan jam sekarang (ms). Kosong bila tidak terbaca. Murni supaya bisa diuji. */
object KomikTime {
    fun epochMs(iso: String): Long? = runCatching { java.time.Instant.parse(iso).toEpochMilli() }.getOrNull()
        ?: runCatching { java.time.OffsetDateTime.parse(iso).toInstant().toEpochMilli() }.getOrNull()      // Android lama menolak "+07:00" di atas
        ?: runCatching { java.time.LocalDate.parse(iso.take(10)).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrNull()

    fun ago(iso: String, nowMs: Long): String {
        val t = epochMs(iso) ?: return ""
        val m = ((nowMs - t) / 60_000).coerceAtLeast(0)
        return when {
            m < 1 -> "baru saja"
            m < 60 -> "$m mnt lalu"
            m < 60 * 24 -> "${m / 60} jam lalu"
            m < 60 * 24 * 30 -> "${m / (60 * 24)} hari lalu"
            m < 60 * 24 * 365 -> "${m / (60 * 24 * 30)} bln lalu"
            else -> "${m / (60 * 24 * 365)} thn lalu"
        }
    }

    /** "BARU" bila chapter dirilis dalam 7 hari terakhir. */
    fun isNew(iso: String, nowMs: Long): Boolean = epochMs(iso)?.let { nowMs - it in 0..7L * 24 * 3_600_000 } ?: false
}

/** Satu komik di Koleksi akun (tabel `library` Ninokuu). [shelf] = nama rak (kosong = tanpa rak). */
data class KomikLibItem(val src: String, val id: String, val title: String, val cover: String, val notify: Boolean, val shelf: String, val addedAt: String)

/**
 * Chapter terbaru + jenis komik yang diketahui dari sumber (disimpan di perangkat; server tidak menyimpannya per akun).
 * [at] = waktu RILIS chapter itu menurut sumbernya, kosong bila belum diketahui. [wait] = server sudah melihat chapter ini, tetapi waktu
 * rilisnya belum diambil; selama itu [at] masih milik chapter sebelumnya.
 */
data class KomikLatest(val ch: String, val at: String, val type: String, val wait: Boolean = false)

/** Aturan "NEW UPDATE" dan urutan "Update terbaru" di Koleksi: hanya waktu rilis chapter dari sumbernya, bukan kapan server atau aplikasi mengeceknya. */
object KomikFresh {
    const val DAY_MS = 24 * 3_600_000L
    /** Jam HP atau situs yang meleset sedikit membuat rilis barusan tampak di masa depan. */
    private const val SKEW_MS = 3_600_000L

    /** Rilis kurang dari 24 jam yang lalu; tepat 24 jam sudah tidak termasuk. */
    fun isNew(l: KomikLatest?, nowMs: Long): Boolean {
        val age = nowMs - (l?.let { KomikTime.epochMs(it.at) } ?: return false)
        return age >= -SKEW_MS && age < DAY_MS
    }

    /** Rilis terbaru dulu. Yang waktu rilisnya belum diketahui di belakang semuanya, yang terakhir ditambahkan dulu. */
    fun <T> order(items: List<T>, latest: (T) -> KomikLatest?, addedAt: (T) -> String, title: (T) -> String): List<T> {
        class Row(val item: T, val at: Long, val added: Long)
        return items.map { Row(it, latest(it)?.let { l -> KomikTime.epochMs(l.at) } ?: Long.MIN_VALUE, KomikTime.epochMs(addedAt(it)) ?: 0L) }
            .sortedWith(compareByDescending<Row> { it.at }.thenByDescending { if (it.at == Long.MIN_VALUE) it.added else 0L }.thenBy(String.CASE_INSENSITIVE_ORDER) { title(it.item) })
            .map { it.item }
    }

    /**
     * Kabar dari server bahwa chapter [ch] sudah ada. Server hanya tahu kapan ia mengecek, jadi waktu rilisnya harus diambil dari sumber
     * ([KomikLatest.wait]). null = tidak ada yang berubah; nomor chapter tidak pernah diturunkan.
     */
    fun fromServer(cur: KomikLatest?, ch: String, num: Double?): KomikLatest? {
        val new = num ?: ch.toDoubleOrNull(); val old = cur?.ch?.toDoubleOrNull()
        if (ch.isEmpty() || cur != null && (cur.ch == ch || new == null || old != null && new <= old)) return null
        return KomikLatest(ch, cur?.at.orEmpty(), cur?.type.orEmpty(), wait = true)
    }

    /** Chapter terbaru menurut sumbernya, lengkap dengan waktu rilisnya. */
    fun fromSource(cur: KomikLatest?, ch: String, at: String, type: String): KomikLatest {
        val kind = type.ifEmpty { cur?.type.orEmpty() }
        val new = ch.toDoubleOrNull(); val old = cur?.ch?.toDoubleOrNull()
        // sumbernya masih menampilkan chapter sebelum yang dilihat server (halamannya tersimpan): ditunggu, jangan dimundurkan
        if (cur != null && cur.wait && new != null && old != null && new < old) return cur.copy(type = kind)
        return KomikLatest(ch, at.ifEmpty { cur?.at.orEmpty() }, kind)
    }

    /** Satu baris simpanan di perangkat; simpanan versi lama tidak punya kolom terakhir. */
    fun line(key: String, l: KomikLatest) = "$key\t${l.ch}\t${l.at}\t${l.type}" + if (l.wait) "\t1" else ""
    fun parse(line: String): Pair<String, KomikLatest>? = line.split('\t').let { p -> if (p.size < 4) null else p[0] to KomikLatest(p[1], p[2], p[3], p.getOrNull(4) == "1") }
}

/**
 * Membaca daftar panjang sepotong demi sepotong sampai habis: server memotong satu jawaban di 1.000 baris tanpa memberi tahu.
 * [load] melempar galat = seluruhnya gagal, supaya daftar yang baru sebagian tidak dianggap lengkap.
 */
suspend fun <T> readAllPages(size: Int, max: Int, load: suspend (offset: Int) -> List<T>): List<T> {
    val out = ArrayList<T>()
    while (out.size < max) { val l = load(out.size); out += l; if (l.size < size) break }
    return out
}

/** Satu genre dari penyedia (id dipakai saat browse, name untuk tampilan). */
data class KomikGenre(val id: String, val name: String)
data class KomikFilterData(val genres: List<KomikGenre>, val status: List<String>, val maxGenres: Int)

/** Pengelompokan genre seperti filters.js Ninokuu: Genre / Demografis / Tema / Konten (label format disembunyikan). */
object KomikFilters {
    val TYPES = setOf("manga", "manhwa", "manhua")
    private fun norm(n: String) = n.lowercase().replace(Regex("[-_]"), " ").replace(Regex("\\s+"), " ").trim()
    private val DEMO = setOf("shounen", "shonen", "shoujo", "shojo", "seinen", "josei", "kodomo")
    private val KONTEN = setOf("ecchi", "gore", "sexual violence", "smut", "mature", "adult", "hentai", "violence", "shotacon", "lolicon", "trauma", "yaoi", "yuri", "shounen ai", "shoujo ai", "doujinshi")
    private val TEMA = setOf("fantasy", "dark fantasy", "isekai", "harem", "reverse harem", "reincarnation", "regression", "mc rebirth", "time travel", "magic", "magical girls",
        "martial art", "martial arts", "murim", "wuxia", "xianxia", "xuanhuan", "cultivation", "system", "game", "video games", "survival", "apocalypse", "post apocalyptic",
        "monster", "monsters", "monster girls", "demon", "demons", "ghosts", "vampire", "zombies", "villainess", "revenge", "military", "police", "medical", "cooking", "music",
        "office workers", "academy", "school", "school life", "sport", "sports", "super power", "supernatural", "supranatural", "mecha", "gender bender", "genderswap",
        "crossdressing", "beasts", "knight", "sword fight", "sword master", "swormanship", "blacksmith", "genius", "strategy", "slow life", "gyaru", "fight")
    private val HIDE = setOf("comic", "manga", "manhwa", "manhua", "webtoon", "webtoons", "web comic", "long strip", "mangatoon", "latest", "dra", "shoujo(g)", "entertainment")

    /** Nama genre yang layak ditampilkan: tanpa label format dan tanpa kembaran. */
    fun shown(names: List<String>): List<String> = names.map { it.trim() }.filter { it.isNotEmpty() && norm(it) !in HIDE }.distinctBy { norm(it) }

    /** Kunci grup: "genre", "demo", "tema", "konten". */
    fun group(list: List<KomikGenre>): Map<String, List<KomikGenre>> {
        val g = linkedMapOf("genre" to mutableListOf<KomikGenre>(), "demo" to mutableListOf(), "tema" to mutableListOf(), "konten" to mutableListOf())
        for (x in list) {
            val n = norm(x.name)
            if (n in HIDE) continue
            g.getValue(when (n) { in DEMO -> "demo"; in KONTEN -> "konten"; in TEMA -> "tema"; else -> "genre" }) += x
        }
        return g
    }

    fun parse(o: JsonObject): KomikFilterData {
        KomikModels.checkError(o)
        val genres = o["genres"].arr().mapNotNull { e ->
            val x = e as? JsonObject ?: return@mapNotNull null
            val id = x["id"].str(); if (id.isEmpty()) null else KomikGenre(id, x["name"].str().ifEmpty { id })
        }
        val st = o["status"].arr().map { it.str() }.filter { it.isNotEmpty() }.ifEmpty { listOf("ongoing", "completed") }
        return KomikFilterData(genres, st, o["maxGenres"].str().toIntOrNull() ?: 10)
    }
}
