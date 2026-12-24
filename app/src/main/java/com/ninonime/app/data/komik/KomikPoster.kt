package com.ninonime.app.data.komik

import android.graphics.BitmapFactory
import androidx.compose.runtime.mutableStateMapOf
import com.ninonime.app.data.Supa
import com.ninonime.app.data.source.SourceHttp
import com.ninonime.app.data.source.hdCoverUrl
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import java.net.URI

/**
 * Poster tegak yang cukup tajam untuk banner Beranda Ninokuu. Gambar di DAFTAR komik dibuat untuk kartu kecil dan tidak layak dibesarkan:
 * Komiku memberi gambar MENDATAR selebar 300 px (Black Clover: 300×113, digambar di layar 1080×1360), BacaKomik poster 146×208.
 * Urutannya: poster dari sumbernya sendiri bila lebarnya memadai → AniList bila judulnya persis sama → yang terbesar dari keduanya.
 * Judul 18+ tidak pernah memakai sampul AniList: di Komiku genrenya diperiksa dulu sehingga tidak dicari sama sekali, di sumber lain ditolak
 * bila AniList menandainya 18+. Folder 18+ tidak pernah masuk ke sini.
 * Semua lewat jaringan HP (tidak memakai kuota Supabase); hasilnya disimpan di HP.
 */
object KomikPoster {
    private const val ENOUGH = 450                     // lebar poster yang sudah layak memenuhi layar HP
    private const val TINY = 320                       // di bawah ini poster tidak dibesarkan memenuhi banner
    private const val KEEP_MS = 30L * 86_400_000       // hasil yang bagus
    private const val RETRY_MS = 2L * 86_400_000       // tidak menemukan yang memadai: dicari lagi
    private const val PREF = "nk_poster_v1"

    /** [kind]: "1" memadai · "0" seadanya · "2" kecil. */
    private class Found(val url: String, val at: Long, val kind: String) { val good get() = kind == "1" }
    private class Size(val w: Int, val h: Int) { val tall get() = h > w }

    /** "sumber|id" → alamat poster yang siap dipakai. Dipantau layar (state Compose). */
    val urls = mutableStateMapOf<String, String>()
    /** Yang hanya punya gambar kecil: ditampilkan utuh di atas latar buram, tidak dibesarkan memenuhi banner. */
    val small = mutableStateMapOf<String, Boolean>()
    private val saved = HashMap<String, Found>()
    private var restored = false
    private fun keyOf(c: KomikItem) = "${c.src}|${c.id}"

    private fun restore() {
        if (restored) return
        restored = true
        runCatching {
            val o = Supa.json.parseToJsonElement(Supa.prefs().getString(PREF, null) ?: return) as JsonObject
            for ((k, v) in o) {
                val p = (v as? JsonPrimitive)?.contentOrNull?.split('|', limit = 3) ?: continue
                saved[k] = Found(p[2], p[0].toLong(), p[1])
            }
        }
    }
    private fun store() {
        val now = System.currentTimeMillis()
        val keep = saved.entries.filter { now - it.value.at < KEEP_MS }.sortedByDescending { it.value.at }.take(120)
        Supa.prefs().edit().putString(PREF, buildJsonObject { keep.forEach { (k, v) -> put(k, "${v.at}|${v.kind}|${v.url}") } }.toString()).apply()
    }

    private fun show(c: KomikItem, f: Found) { if (f.kind == "2") small[keyOf(c)] = true else small.remove(keyOf(c)); urls[keyOf(c)] = f.url }

    /** Siapkan poster untuk [items]; hasilnya masuk ke [urls]. Aman dipanggil berulang. */
    suspend fun prepare(items: List<KomikItem>) {
        restore()
        val now = System.currentTimeMillis()
        val need = items.filter { c ->
            val f = saved[keyOf(c)]
            if (f != null) show(c, f)
            f == null || now - f.at > if (f.good) KEEP_MS else RETRY_MS
        }
        if (need.isEmpty()) return
        coroutineScope {
            need.map { c ->
                async {
                    // batas waktu: situs yang lambat tidak menahan banner; gambar aslinya dipakai dulu dan pencarian diulang lain kali
                    val f = withTimeoutOrNull(9_000) { find(c) }
                    if (f != null) { saved[keyOf(c)] = f; show(c, f) } else if (urls[keyOf(c)] == null) urls[keyOf(c)] = plain(c)
                }
            }.awaitAll()
        }
        store()
    }

    /** Gambar dari daftar tanpa pengecilan (lihat [sharp]). */
    fun plain(c: KomikItem): String = hdCoverUrl(KomikImg.direct(c.cover))

    /** null = belum bisa dipastikan (halaman infonya gagal dibaca): dicari lagi lain kali. */
    private suspend fun find(c: KomikItem): Found? {
        val page = if (c.src == "komiku") komiku(c.id) ?: return null else null
        val own = page?.url ?: plain(c)
        val a = size(own, referer(c.src, c.cover))
        val now = System.currentTimeMillis()
        if (a != null && a.tall && a.w >= ENOUGH) return Found(own, now, "1")
        val other = if (page?.adult == true || KOMIK_SOURCES.none { it.id == c.src }) null else aniList(c.title)
        val b = other?.let { size(it, null) }
        if (other != null && b != null && b.tall && (a == null || !a.tall || b.w > a.w)) return Found(other, now, if (b.w >= TINY) "1" else "2")
        return Found(own, now, if (a != null && a.w < TINY) "2" else "0")
    }

    /** Referer yang diminta situs gambar [src] (null = Referer bawaan klien gambar). [cover] = alamat dari daftar, bisa berupa alamat proxy. */
    fun referer(src: String, cover: String): String? = when (src) {
        "shinigami" -> KomikDirect.REFERER
        "westmanga" -> KomikWestDirect.referer
        // sampul Kiryuu & BacaKomik sering menolak permintaan tanpa Referer situsnya
        "kiryuu", "bacakomik" -> KomikImg.parts(cover).second.ifEmpty { KomikSourceConfig.site(src, KomikSourceConfig.DEFS.first { it.id == src }.site) + "/" }
        else -> null
    }

    /** Poster tegak dan genre di halaman detail Komiku (daftarnya hanya memuat gambar mendatar, tanpa genre). */
    private class Page(val url: String?, val adult: Boolean)
    private val ADULT = setOf("adult", "mature", "smut", "hentai", "dewasa", "18+")
    private suspend fun komiku(id: String): Page? = quiet {
        val host = URI(id).host.orEmpty()
        if (!Regex("(^|\\.)komiku\\.(org|to|id)$").containsMatchIn(host)) return@quiet null
        val d = SourceHttp.doc(id, mapOf("Referer" to "https://$host/"))
        val im = d.selectFirst(".ims img") ?: d.selectFirst("img[itemprop=image]")
        val u = im?.let { i -> listOf("data-src", "src").map { i.absUrl(it) }.firstOrNull { it.startsWith("https://") } }
        val adult = d.select("ul.genre li.genre").any { it.text().trim().lowercase() in ADULT }
        Page(u?.let { KomikImg.liveThumb(it.substringBefore('?')) }, adult)
    }

    private const val Q = "query(\$s:String){Page(perPage:10){media(search:\$s,type:MANGA,format:MANGA){isAdult popularity title{romaji english} synonyms coverImage{extraLarge}}}}"
    private fun norm(s: String) = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFKD).lowercase().filter { it.isLetterOrDigit() }

    /**
     * Sampul AniList, hanya bila salah satu judul resminya persis sama; beberapa yang sama → yang paling populer (bukan one-shot atau cerita
     * sampingan). Bila salah satunya bertanda 18+ di sana, tidak ada yang dipakai.
     */
    private suspend fun aniList(title: String): String? = quiet {
        val want = norm(title)
        if (want.length < 3) return@quiet null
        val o = Supa.json.parseToJsonElement(SourceHttp.postJson("https://graphql.anilist.co", buildJsonObject { put("query", Q); put("variables", buildJsonObject { put("s", title) }) }.toString())) as JsonObject
        val media = ((o["data"] as? JsonObject)?.get("Page") as? JsonObject)?.get("media") as? JsonArray ?: return@quiet null
        fun JsonObject.text(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
        media.mapNotNull { it as? JsonObject }.filter { m ->
            val t = m["title"] as? JsonObject
            (listOf(t?.text("romaji").orEmpty(), t?.text("english").orEmpty()) + (m["synonyms"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }).any { it.isNotEmpty() && norm(it) == want }
        }.takeIf { l -> l.none { it.text("isAdult") == "true" } }?.maxByOrNull { (it["popularity"] as? JsonPrimitive)?.intOrNull ?: 0 }?.let { (it["coverImage"] as? JsonObject)?.text("extraLarge") }?.takeIf { it.startsWith("https://") }
    }

    /** Ukuran asli gambar; cukup membaca awal berkasnya. null = tidak bisa dimuat. */
    private suspend fun size(url: String, referer: String?): Size? = quiet {
        withContext(Dispatchers.IO) {
            val req = okhttp3.Request.Builder().url(url).apply { if (referer != null) header("Referer", referer) }.build()
            SourceHttp.await(SourceHttp.imageClient.newCall(req)) { r ->
                if (!r.isSuccessful) return@await null
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                r.body?.byteStream()?.let { BitmapFactory.decodeStream(it, null, o) }
                if (o.outWidth > 0 && o.outHeight > 0) Size(o.outWidth, o.outHeight) else null
            }
        }
    }

    private suspend fun <T> quiet(block: suspend () -> T?): T? = try { block() } catch (e: CancellationException) { throw e } catch (e: Exception) { null }

    private val KOMIKU_WIDE = Regex("""^(https://thumbnail\.komiku\.[a-z]+/.*manga_img_horizontal[^?]*)\?w=\d+$""", RegexOption.IGNORE_CASE)

    /**
     * Sampul daftar untuk kartu selebar ±[w] px. Gambar mendatar Komiku diminta lebih lebar supaya TINGGINYA cukup untuk kartu tegak, dan
     * pengecilan milik CDN WordPress (BacaKomik) dibuang. Sumber lain apa adanya.
     */
    fun sharp(url: String, w: Int): String {
        KOMIKU_WIDE.find(url)?.let { return "${it.groupValues[1]}?w=${(w * 2).coerceIn(300, 1200)}" }
        return if (Regex("""^https://i\d\.wp\.com/""").containsMatchIn(url)) hdCoverUrl(url) else url
    }
}
