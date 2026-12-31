package com.ninonime.app.data.komik

import com.ninonime.app.BuildConfig
import com.ninonime.app.data.Supa
import com.ninonime.app.data.config.DomainProbe
import com.ninonime.app.data.config.ProbeResult
import com.ninonime.app.data.config.ProbeStatus
import com.ninonime.app.data.source.SourceHttp
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** Sumber komik yang tersedia di Mode Baca (Tahap 1). WestManga menyusul di Tahap 2. */
data class KomikSource(val id: String, val name: String, val viaPhone: Boolean = false, val ready: Boolean = true)

val KOMIK_SOURCES = listOf(
    KomikSource("komiku", "Komiku"),          // API situs barunya lewat HP ([KomikuDirect]); cadangan lewat server
    KomikSource("kiryuu", "Kiryuu"),          // lewat HP ([KiryuuDirect]); cadangan lewat server
    KomikSource("shinigami", "Shinigami", viaPhone = true),
    KomikSource("westmanga", "WestManga"),                      // token kunjungan lewat HP ([KomikWestDirect]); cadangan lewat server
    KomikSource("bacakomik", "BacaKomik"),
)
/** Id sumber yang bisa dibuka dari luar aplikasi (tautan chapter); 18+ dan berkas di HP tidak termasuk. */
val KOMIK_OPEN_IDS: Set<String> = KOMIK_SOURCES.filter { it.ready }.mapTo(HashSet()) { it.id }

/**
 * Pintu data komik: Edge Function `ninokuu-api` (global, sama dengan web Ninokuu) untuk BacaKomik, dan jaringan HP untuk Komiku,
 * Kiryuu, dan WestManga (server jadi cadangan ketiganya), serta Shinigami ([KomikDirect]) yang menolak server (Cloudflare).
 * Gambar tidak pernah lewat Supabase (lihat [KomikImg]).
 */
object KomikApi {
    private val JSON = "application/json".toMediaType()
    private val parser = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun call(body: JsonObject): JsonObject = withContext(Dispatchers.IO) {
        val token = Supa.accessToken()
        val req = Request.Builder().url(BuildConfig.SUPABASE_URL + "/functions/v1/ninokuu-api")
            .header("apikey", BuildConfig.SUPABASE_ANON_KEY)
            .header("Authorization", "Bearer " + (token ?: BuildConfig.SUPABASE_ANON_KEY))
            .post(body.toString().toRequestBody(JSON)).build()
        try {
            Supa.http.newCall(req).execute().use { r ->
                val text = r.body?.string().orEmpty()
                val o = runCatching { parser.parseToJsonElement(text).jsonObject }.getOrNull()
                if (!r.isSuccessful || o == null) {
                    val msg = o?.get("error")?.let { (it as? JsonPrimitive)?.content }
                    val blocked = (o?.get("blocked") as? JsonPrimitive)?.content == "true"
                    throw KomikError(msg ?: "Server komik tidak menjawab (${r.code})", blocked)
                }
                o
            }
        } catch (e: IOException) { throw KomikError("Jaringan bermasalah. Coba lagi.").apply { initCause(e) } }
    }

    // cara ambil data per sumber (Panel developer → Domain Ninokuu): "auto" = bawaan (Shinigami lewat HP; Komiku, Kiryuu, dan WestManga
    // lewat HP dengan cadangan server), "app" = selalu langsung dari HP, "server" = selalu lewat server
    // (cadangan HP dimatikan). BacaKomik selalu lewat server.
    private fun isDirect(src: String) = when (KomikSourceConfig.mode(src)) {
        "app" -> src == "shinigami"
        "server" -> false
        else -> KOMIK_SOURCES.firstOrNull { it.id == src }?.viaPhone == true
    }

    /**
     * WestManga, Komiku, dan Kiryuu: Otomatis = lewat jaringan HP lalu server bila HP gagal; Langsung dari HP = hanya HP;
     * Lewat server = hanya server. Dipakai bersama panel Developer → Ninokuu.
     */
    private suspend fun <T> phoneFirst(src: String, phone: suspend () -> T, server: suspend () -> T): T = when (KomikSourceConfig.mode(src)) {
        "app" -> phone()
        "server" -> server()
        else -> try { phone() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: KomikError) {
            if (!e.blocked) throw e
            // dua-duanya gagal: tampilkan alasan keduanya supaya kelihatan jalur mana yang ditolak
            try { server() } catch (e2: KomikError) { throw KomikError("${e.message} · ${e2.message}", blocked = true) }
        }
    }

    /** Pilih jalur data [src]: jaringan HP, server, atau salah satunya dengan cadangan. */
    private suspend fun <T> route(src: String, phone: suspend () -> T, server: suspend () -> T): T = when {
        src == "westmanga" || src == "komiku" || src == "kiryuu" -> phoneFirst(src, phone, server)
        else -> server()
    }

    /**
     * Daftar/pencarian komik. Dengan kueri, hasil sumber disaring AND di aplikasi ([com.ninonime.app.data.source.SearchFilter]):
     * Shinigami/WestManga/BacaKomik mencari longgar (OR) dan mengembalikan semua judul yang hanya memuat satu kata.
     * [strict] = false → hasil mentah sumber (pencocokan cadangan Backup BK punya pencocok judul sendiri).
     */
    suspend fun browse(src: String, q: String = "", type: String = "", status: String = "", sort: String = "update", page: Int = 1, limit: Int = 24, genres: List<String> = emptyList(), strict: Boolean = true): KomikPageList {
        val r = KomikSourceConfig.retry(src) { browseRaw(src, q, type, status, sort, page, limit, genres) }
        if (!strict || q.isBlank()) return r
        val f = com.ninonime.app.data.source.SearchFilter.filter(q, r.items, { it.title }, { listOf(it.alt, com.ninonime.app.data.source.SearchFilter.slugText(it.id)) })
        // halaman tanpa satu pun hasil yang cocok → berhenti (layar langsung menampilkan "Tidak ditemukan", tidak memuat halaman OR lain)
        return KomikPageList(f, r.hasNext && f.isNotEmpty())
    }

    private suspend fun browseRaw(src: String, q: String, type: String, status: String, sort: String, page: Int, limit: Int, genres: List<String>): KomikPageList {
        if (isDirect(src)) return KomikDirect.browse(q, type, status, sort, page, limit, genres)
        return route(src, {
            when (src) {
                "komiku" -> KomikuDirect.browse(q, type, status, sort, page, limit, genres)
                "kiryuu" -> KiryuuDirect.browse(q, type, status, sort, page, genres)
                else -> KomikWestDirect.browse(q, type, status, sort, page, limit, genres)
            }
        // genre Komiku bisa berupa beberapa slug sekaligus ("romance,romance-2"); server hanya mengenal satu
        }, { serverBrowse(src, q, type, status, sort, page, limit, genres.map { it.substringBefore(',') }) })
    }

    private suspend fun serverBrowse(src: String, q: String, type: String, status: String, sort: String, page: Int, limit: Int, genres: List<String>): KomikPageList {
        val o = call(buildJsonObject {
            put("action", "browse"); put("source", src); put("q", q); put("type", type); put("status", status)
            put("genres", JsonArray(genres.map { JsonPrimitive(it) })); put("sort", sort); put("page", page); put("limit", limit)
        })
        return KomikModels.parseBrowse(src, o)
    }

    // cache detail 5 menit (halaman Unduh membuka detail yang sama; hemat egress Supabase)
    private val dcache = HashMap<String, Pair<Long, KomikDetail>>()

    /** [fresh] = lewati cache (sampul yang tersimpan sudah tidak berlaku). */
    suspend fun detail(src: String, id: String, fresh: Boolean = false): KomikDetail {
        val k = "$src|$id"
        if (!fresh) dcache[k]?.let { (t, d) -> if (System.currentTimeMillis() - t < 300_000) return d }
        val serverDetail: suspend () -> KomikDetail = { KomikModels.parseDetail(src, id, call(buildJsonObject { put("action", "detail"); put("source", src); put("comic_id", id) })) }
        val d = KomikSourceConfig.retry(src) { if (isDirect(src)) KomikDirect.detail(id) else route(src, {
            when (src) { "komiku" -> KomikuDirect.detail(id); "kiryuu" -> KiryuuDirect.detail(id); else -> KomikWestDirect.detail(id) }
        }, {
            serverDetail().also {
                // server masih membaca tampilan situs lama: daftar kosong berarti tidak terbaca, bukan komik tanpa chapter
                if (src == "komiku" && it.chapters.isEmpty()) throw KomikError("Server belum bisa membaca daftar chapter Komiku yang baru.")
            }
        }) }
        if (dcache.size > 30) dcache.clear()
        dcache[k] = System.currentTimeMillis() to d
        return d
    }

    /** Daftar halaman chapter, lewat jalur yang sama seperti detail. */
    suspend fun pages(src: String, chapterId: String): KomikPageSet {
        val server: suspend () -> KomikPageSet = {
            val o = call(buildJsonObject { put("action", "pages"); put("source", src); put("chapter_id", chapterId) })
            KomikModels.checkError(o)
            val imgs = o["images"].arr().mapNotNull { e -> (e as? JsonObject)?.get("u").str().ifEmpty { null } ?: e.str().ifEmpty { null } }
            // cadangan lewat server bila HP gagal memuat langsung (lihat KomikImg.proxyFor)
            for (e in o["images"].arr()) {
                val j = e as? JsonObject ?: continue
                val u = j["u"].str(); val p = j["p"].str()
                if (u.startsWith("https://") && p.startsWith("img=") && "&sig=" in p) KomikImg.rememberProxy(u, BuildConfig.SUPABASE_URL + "/functions/v1/ninokuu-api?" + p)
            }
            if (imgs.isEmpty()) throw KomikError("Tidak menemukan gambar di chapter ini. Mungkin chapter terkunci atau situsnya berubah.")
            KomikPageSet(o["ref"].str(), imgs)
        }
        return KomikSourceConfig.retry(src) { if (isDirect(src)) KomikDirect.pages(chapterId)
        else route(src, {
            when (src) { "komiku" -> KomikuDirect.pages(chapterId); "kiryuu" -> KiryuuDirect.pages(chapterId); else -> KomikWestDirect.pages(chapterId) }
        }, server) }
    }

    /**
     * Uji isi satu sumber (Panel developer): katalog → daftar chapter → halaman → satu gambar, dengan cara muat yang sama seperti pembaca.
     * Domain yang hidup belum tentu bisa dibaca, jadi tahap yang gagal disebutkan. Hasilnya ringkasan untuk ditampilkan.
     */
    suspend fun check(src: String): String {
        val list = browse(src, limit = 5).items
        val first = list.firstOrNull() ?: throw KomikError("katalog kosong")
        val chapters = try { detail(src, first.id, fresh = true).chapters } catch (e: KomikError) { throw KomikError("info ${first.title}: ${e.message}") }
        val ch = chapters.firstOrNull() ?: throw KomikError("daftar chapter ${first.title} kosong")
        val set = try { pages(src, ch.id) } catch (e: KomikError) { throw KomikError("chapter ${ch.ch} ${first.title}: ${e.message}") }
        val url = set.images.firstOrNull() ?: throw KomikError("chapter ${ch.ch} ${first.title} tanpa gambar")
        val direct = KomikImg.direct(url); val pref = KomikImg.prefersNoRef(url)
        var code = 0
        for (noRef in listOf(pref, !pref)) {
            val req = Request.Builder().url(direct).apply { if (noRef) header(KomikImg.NO_REF_HEADER, "1") else header("Referer", KomikImg.parts(url).second.ifEmpty { set.ref }) }.build()
            code = try { SourceHttp.await(SourceHttp.imageClient.newCall(req)) { it.code } } catch (e: IOException) { 0 }
            if (code in 200..299) break
        }
        if (code !in 200..299) throw KomikError("gambar di ${KomikImg.hostOf(url)} ${if (code == 0) "tidak terjangkau" else "ditolak (HTTP $code)"}")
        return "${list.size} komik · ${chapters.size} chapter · ${set.images.size} halaman"
    }

    /**
     * Lanjutan tombol "Uji" di Panel developer: [home] = hasil uji domainnya. Domain yang hidup diperiksa apakah benar situs bacanya; bila hanya
     * portal, situs bacanya dicari di tautan halaman itu dan ditawarkan sebagai domain baru.
     */
    suspend fun probe(src: String, url: String, home: ProbeResult): ProbeResult {
        val path = KomikProbe.path(src)
        if (path == null || home.status != ProbeStatus.OK) return home
        suspend fun ask(u: String) = withTimeoutOrNull(6_000L) {
            try { SourceHttp.probe(u, DomainProbe.MAX_REDIRECTS) } catch (e: IOException) { null }
        }
        suspend fun reads(site: String) = ask(site + path)?.let { KomikProbe.readable(it.code, it.body) }
        if (reads(url) != false) return home
        for (u in KomikProbe.links(src, url, ask(url)?.body.orEmpty())) if (reads(u) == true) return home.copy(status = ProbeStatus.MOVED, detectedUrl = u)
        return home.copy(status = ProbeStatus.ERROR, reason = "Domainnya hidup, tapi bukan situs baca")
    }

    /** Sambungan daftar chapter untuk seri yang chapternya dipotong server (offset dari [KomikDetail.moreOffset]). */
    suspend fun moreChapters(src: String, id: String, offset: Int): Pair<List<KomikChapter>, Int?> {
        val o = call(buildJsonObject { put("action", "more_chapters"); put("source", src); put("comic_id", id); put("offset", offset) })
        return KomikModels.parseMore(o)
    }

    // daftar genre per sumber: disimpan sehari di HP (jarang berubah; hemat egress)
    private val fmem = HashMap<String, KomikFilterData>()
    suspend fun filters(src: String): KomikFilterData {
        fmem[src]?.let { return it }
        val sp = Supa.prefs(); val k = "nk_flt3_$src"          // 3: genre Komiku dan Kiryuu dari situs barunya
        runCatching {
            val c = parser.parseToJsonElement(sp.getString(k, null) ?: "").jsonObject
            if (System.currentTimeMillis() - (c["at"] as JsonPrimitive).content.toLong() < 86_400_000) return KomikFilters.parse(c["d"]!!.jsonObject).also { fmem[src] = it }
        }
        val server: suspend () -> KomikFilterData = { KomikFilters.parse(call(buildJsonObject { put("action", "filters"); put("source", src) })) }
        val d = KomikSourceConfig.retry(src) { when (src) {
            "westmanga" -> phoneFirst(src, { KomikWestDirect.filters() }, server)
            "komiku" -> phoneFirst(src, { KomikuDirect.filters() }, server)
            "kiryuu" -> phoneFirst(src, { KiryuuDirect.filters() }, server)
            else -> server()
        } }
        val o = buildJsonObject { put("genres", JsonArray(d.genres.map { g -> buildJsonObject { put("id", g.id); put("name", g.name) } })); put("status", JsonArray(d.status.map { JsonPrimitive(it) })); put("maxGenres", d.maxGenres) }
        fmem[src] = d
        sp.edit().putString(k, buildJsonObject { put("at", System.currentTimeMillis()); put("d", o) }.toString()).apply()
        return d
    }

    /** Bacaan terakhir (tabel history Ninokuu; hanya baca). */
    suspend fun lastReads(limit: Int): List<KomikHistItem> {
        val a = Supa.rest("history?select=source,comic_id,title,cover,chapter,page,read_at&order=read_at.desc&limit=$limit") as? JsonArray ?: return emptyList()
        return a.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            KomikHistItem(o["source"].str(), o["comic_id"].str(), o["title"].str(), KomikImg.direct(o["cover"].str()), o["chapter"].str(), o["page"].str().toIntOrNull() ?: 1, o["read_at"].str())
        }
    }

    /** Waktu baca chapter (read_log Ninokuu; hanya baca) sejak [sinceIso], untuk Rekap bacaan. */
    data class ReadLog(val src: String, val id: String, val at: String)
    suspend fun readLog(sinceIso: String, maxPages: Int = 5): List<ReadLog> {
        val out = ArrayList<ReadLog>()
        val pageSize = 1000
        for (page in 0 until maxPages) {
            val off = page * pageSize
            val a = Supa.rest("read_log?select=source,comic_id,read_at&read_at=gte.$sinceIso&order=read_at.desc&limit=$pageSize&offset=$off") as? JsonArray ?: break
            for (e in a) {
                (e as? JsonObject)?.let { out.add(ReadLog(it["source"].str(), it["comic_id"].str(), it["read_at"].str())) }
            }
            if (a.size < pageSize) break
        }
        return out
    }

    /** Judul + sampul tiap komik di riwayat ("source|comic_id" -> judul to sampul), untuk daftar "paling sering dibaca" di rekap. */
    suspend fun historyMeta(): Map<String, Pair<String, String>> {
        val a = Supa.rest("history?select=source,comic_id,title,cover&order=read_at.desc&limit=500") as? JsonArray ?: return emptyMap()
        return a.mapNotNull { e -> (e as? JsonObject)?.let { (it["source"].str() + "|" + it["comic_id"].str()) to (it["title"].str() to KomikImg.direct(it["cover"].str())) } }.toMap()
    }

    /** Status & jumlah like komik/chapter (RPC `like_info` milik Ninokuu; `chapter = ""` untuk like seri komik). */
    data class LikeInfo(val count: Int, val liked: Boolean)
    suspend fun likeInfo(src: String, id: String, chapter: String = ""): LikeInfo {
        val o = Supa.rpc("like_info", buildJsonObject {
            put("p_source", src)
            put("p_comic", id)
            put("p_chapter", chapter.take(40))
        }) as? JsonObject ?: return LikeInfo(0, false)
        val n = o["n"].str().toIntOrNull() ?: 0
        val liked = o["liked"].str().equals("true", ignoreCase = true)
        return LikeInfo(n, liked)
    }

    /**
     * Toggle like seri komik (`chapter = ""` → trigger DB `likes_award` memberi +5 EXP `like_comic`, maks 20/hari)
     * atau like chapter (`chapter != ""` → +3 EXP `like_chapter`, maks 30/hari). Sama persis dengan web Ninokuu (`store.js`).
     */
    suspend fun setLike(src: String, id: String, chapter: String = "", title: String = "", on: Boolean) {
        if (Supa.session == null) throw IllegalStateException("Masuk dulu untuk memberi like.")
        val ch = chapter.take(40)
        if (on) {
            Supa.upsert(
                "likes",
                buildJsonObject {
                    put("source", src)
                    put("comic_id", id)
                    put("chapter", ch)
                    put("title", title.take(300))
                },
                "user_id,source,comic_id,chapter",
                ignoreDuplicates = true,
            )
        } else {
            fun enc(v: String) = java.net.URLEncoder.encode(v, "UTF-8").replace("+", "%20")
            Supa.delete("likes?source=eq.${enc(src)}&comic_id=eq.${enc(id)}&chapter=eq.${enc(ch)}")
        }
    }
}
