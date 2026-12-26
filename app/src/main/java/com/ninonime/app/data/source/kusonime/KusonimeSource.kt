package com.ninonime.app.data.source.kusonime

import com.ninonime.app.data.Anime
import com.ninonime.app.data.ApiError
import com.ninonime.app.data.source.SourceHttp
import com.ninonime.app.data.source.TitleNorm
import com.ninonime.app.data.source.alqanime.AlqanimeHosters
import com.ninonime.app.data.source.alqanime.AlqanimeParser
import com.ninonime.app.data.source.alqanime.AlqanimeSource
import com.ninonime.app.data.source.alqanime.extractArchiveDirect
import com.ninonime.app.data.source.alqanime.parsePixelDrainList
import com.ninonime.app.data.source.unpackJs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Kusonime (`https://kusonime.com`) sebagai sumber **Unduh Batch Offline** pendamping NinoNime 5 (Alqanime).
 * Bukan katalog streaming: hanya mencari halaman batch menurut judul anime lalu membaca tautan hoster yang didukung
 * (Google Drive, PixelDrain, AceFile) untuk diunduh [com.ninonime.app.data.download.BatchDownload].
 *
 * Pencarian lewat WP REST API (`/wp-json/wp/v2/posts?search=`) dengan cadangan `/?s=`; detail dari HTML `div#dl`.
 * Tidak ada shortlink/safelink yang perlu dibuka untuk tautan unduhan.
 */
object KusonimeSource {
    const val SOURCE_ID = "kusonime"
    const val DEFAULT_BASE_URL = "https://kusonime.com"
    const val BASE_URL = DEFAULT_BASE_URL

    private const val DETAIL_CACHE_MS = 10 * 60 * 1000L
    private const val IO_TIMEOUT_MS = 10_000L
    private const val ACE_TIMEOUT_MS = 8_000L
    private const val PIXELDRAIN_LIST_API = "https://pixeldrain.com/api/list/"

    @Volatile private var baseUrl = DEFAULT_BASE_URL
    @Volatile private var enabled = true

    private class CachedDetail(val at: Long, val detail: KusonimeParser.Detail)

    private val detailCache = ConcurrentHashMap<String, CachedDetail>()

    private val pageHeaders get() = mapOf("User-Agent" to AlqanimeHosters.DESKTOP_UA, "Referer" to "$baseUrl/")
    private val pixelDrainHeaders = mapOf(
        "User-Agent" to SourceHttp.UA,
        "Referer" to "https://pixeldrain.com/",
        "Origin" to "https://pixeldrain.com",
    )

    fun useBaseUrl(url: String) {
        val clean = url.trim().trimEnd('/')
        if (clean.startsWith("https://", true)) baseUrl = clean
        else if (clean.isEmpty()) baseUrl = DEFAULT_BASE_URL
    }

    fun useEnabled(on: Boolean) {
        enabled = on
    }

    fun isEnabled(): Boolean = enabled

    private fun requireEnabled() {
        if (!enabled) throw ApiError("Sumber Kusonime sedang dimatikan.")
    }

    private suspend fun fetchText(
        url: String,
        headers: Map<String, String> = pageHeaders,
        timeoutMs: Long = IO_TIMEOUT_MS,
    ): String? = try {
        withTimeoutOrNull(timeoutMs) { SourceHttp.get(url, headers) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    private fun cacheKey(a: Anime): String {
        val title = a.title.ifBlank { a.alt }
        val base = TitleNorm.matchKey(title, a.type)
        val fmt = if (TitleNorm.isBd(a.title) || TitleNorm.isBd(a.type)) "bd" else "tv"
        return if (base.isEmpty()) "id:${a.id}:$fmt" else "$base|$fmt"
    }

    /** Cari kandidat judul: WP REST API JSON dulu, cadangan HTML `/?s=` bila JSON kosong/gagal. */
    private suspend fun search(query: String): List<KusonimeParser.SearchHit> {
        val q = enc(query)
        var anyOk = false
        val jsonText = fetchText("$baseUrl/wp-json/wp/v2/posts?search=$q&per_page=10&_fields=id,slug,link,title")
        if (jsonText != null) {
            anyOk = true
            val hits = KusonimeParser.parseSearchJson(jsonText)
            if (hits.isNotEmpty()) return hits
        }
        val html = fetchText("$baseUrl/?s=$q")
        if (html != null) {
            anyOk = true
            val hits = KusonimeParser.parseSearchHtml(html, baseUrl)
            if (hits.isNotEmpty()) return hits
        }
        if (!anyOk) throw ApiError("Kusonime tidak bisa dihubungi.")
        return emptyList()
    }

    private suspend fun loadDetail(a: Anime): KusonimeParser.Detail {
        requireEnabled()
        val key = cacheKey(a)
        val now = System.currentTimeMillis()
        detailCache[key]?.takeIf { now - it.at < DETAIL_CACHE_MS }?.let { return it.detail }

        val queries = listOf(a.title.trim(), a.alt.trim()).filter { it.isNotEmpty() }.distinct()
        var lastErr: String? = null
        var anySearchOk = false
        var matchedNoBatch: KusonimeParser.Detail? = null
        for (q in queries) {
            val hits = try {
                anySearchOk = true
                search(q)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                anySearchOk = false
                lastErr = e.message ?: "Kusonime tidak bisa dihubungi."
                continue
            }
            val ranked = KusonimeParser.rankCandidates(q, a.type, hits)
            for (hit in ranked.take(4)) {
                val html = fetchText(hit.link) ?: continue
                val detail = KusonimeParser.parseDetail(html, baseUrl, hit.link)
                if (detail.batch.isNotEmpty()) {
                    detailCache[key] = CachedDetail(System.currentTimeMillis(), detail)
                    return detail
                }
                if (matchedNoBatch == null) matchedNoBatch = detail
            }
            if (matchedNoBatch != null) {
                detailCache[key] = CachedDetail(System.currentTimeMillis(), matchedNoBatch)
                return matchedNoBatch
            }
        }
        if (!anySearchOk && matchedNoBatch == null && lastErr != null) throw ApiError(lastErr)
        val empty = matchedNoBatch ?: KusonimeParser.Detail(link = "", title = a.title, batch = emptyList())
        detailCache[key] = CachedDetail(System.currentTimeMillis(), empty)
        return empty
    }

    /** Resolusi batch Kusonime untuk judul [a] (mis. 1080p/720p/480p/360p), tinggi dulu. Kosong bila tidak ada halaman cocok. */
    suspend fun batchQualities(a: Anime): List<String> = KusonimeParser.batchQualities(loadDetail(a))

    private fun isVideoName(name: String): Boolean {
        val ext = name.substringBefore('?').substringAfterLast('.', "").lowercase(Locale.ROOT)
        return ext in setOf("mp4", "mkv", "webm", "m4v", "mov")
    }

    private fun hostRank(hoster: AlqanimeHosters.Hoster): Int = when (hoster) {
        AlqanimeHosters.Hoster.GDRIVE -> 0
        AlqanimeHosters.Hoster.PIXELDRAIN -> 1
        AlqanimeHosters.Hoster.ACEFILE -> 2
        else -> 9
    }

    private suspend fun pixelDrainListFiles(listId: String, quality: String): List<AlqanimeSource.BatchFile> {
        val json = fetchText("$PIXELDRAIN_LIST_API$listId", pixelDrainHeaders) ?: return emptyList()
        val remote = parsePixelDrainList(json).filter { AlqanimeHosters.isArchiveName(it.name) || isVideoName(it.name) }
        if (remote.isEmpty()) return emptyList()
        val q = quality.trim()
        val same = if (q.isEmpty()) emptyList() else remote.filter { AlqanimeParser.qualityOfName(it.name).equals(q, true) }
        val chosen = when {
            same.isNotEmpty() -> same
            remote.size == 1 -> remote
            else -> remote.filter { AlqanimeParser.qualityOfName(it.name).isEmpty() }
        }
        return chosen.map { f ->
            AlqanimeSource.BatchFile(
                quality = AlqanimeParser.qualityOfName(f.name).ifEmpty { quality.ifBlank { "Batch" } },
                hoster = AlqanimeHosters.Hoster.PIXELDRAIN,
                name = f.name,
                url = f.url,
                headers = pixelDrainHeaders,
                size = f.size,
            )
        }
    }

    private suspend fun resolveAceFile(t: AlqanimeParser.Target, quality: String): AlqanimeSource.BatchFile? {
        val headers = mapOf(
            "User-Agent" to AlqanimeHosters.DESKTOP_UA,
            "Referer" to "$baseUrl/",
        )
        val html = fetchText(t.url, headers, ACE_TIMEOUT_MS) ?: return null
        val texts = listOfNotNull(runCatching { unpackJs(html) }.getOrNull(), html)
        val raw = texts.firstNotNullOfOrNull { text -> extractArchiveDirect(text) } ?: return null
        val full = if (raw.startsWith("http://", true) || raw.startsWith("https://", true)) raw
        else if (raw.startsWith("//")) "https:$raw" else return null
        val name = AlqanimeParser.fileNameFromUrl(full).ifBlank { "acefile-${t.id}.rar" }
        return AlqanimeSource.BatchFile(
            quality = quality,
            hoster = AlqanimeHosters.Hoster.ACEFILE,
            name = name,
            url = full,
            headers = mapOf("User-Agent" to AlqanimeHosters.DESKTOP_UA, "Referer" to t.url),
        )
    }

    /**
     * Berkas arsip batch Kusonime untuk satu resolusi [quality], diurutkan menurut hoster hidup lebih dulu
     * (Google Drive → PixelDrain → AceFile). Melempar [ApiError] bila tidak ada tautan yang bisa dipakai.
     */
    suspend fun batchFiles(a: Anime, quality: String): List<AlqanimeSource.BatchFile> {
        requireEnabled()
        val detail = loadDetail(a)
        val q = quality.trim().ifEmpty { "Batch" }
        val targets = KusonimeParser.targetsFor(detail, q)
        if (targets.isEmpty()) throw ApiError("Batch ${quality.ifBlank { "" }} belum tersedia di Kusonime.")
        val out = ArrayList<AlqanimeSource.BatchFile>()
        val errors = ArrayList<String>()
        // Tiap blok (mis. Episode 01-12 dan 13-24) = satu arsip; pilih hoster paling hidup yang ada di blok itu.
        val perBlock = targets.groupBy { it.block }.toSortedMap().values.mapNotNull { group ->
            val best = group.minByOrNull { hostRank(it.hoster ?: AlqanimeHosters.Hoster.ACEFILE) } ?: return@mapNotNull null
            best
        }
        for (t in perBlock) {
            val hoster = t.hoster ?: continue
            val tq = t.quality.ifBlank { q }
            when (hoster) {
                AlqanimeHosters.Hoster.GDRIVE -> {
                    val id = t.id.ifEmpty { AlqanimeHosters.gdriveId(t.url).orEmpty() }
                    out += AlqanimeSource.BatchFile(
                        quality = tq, hoster = hoster,
                        name = if (id.isNotEmpty()) "gdrive-$id.rar" else "gdrive-batch.rar",
                        url = t.url, headers = AlqanimeHosters.gdriveHeaders,
                    )
                }
                AlqanimeHosters.Hoster.PIXELDRAIN -> {
                    val listId = AlqanimeHosters.pixelDrainListId(t.url)
                    if (listId != null) {
                        val files = pixelDrainListFiles(listId, tq)
                        if (files.isNotEmpty()) out += files
                        else errors += "Daftar PixelDrain $listId kosong atau gagal dimuat."
                    } else {
                        val fileId = t.id.ifEmpty { AlqanimeHosters.pixelDrainFileId(t.url).orEmpty() }
                        out += AlqanimeSource.BatchFile(
                            quality = tq, hoster = hoster,
                            name = if (fileId.isNotEmpty()) "pixeldrain-$fileId.rar" else "pixeldrain-batch.rar",
                            url = t.url, headers = pixelDrainHeaders,
                        )
                    }
                }
                AlqanimeHosters.Hoster.ACEFILE -> {
                    val bf = resolveAceFile(t, tq)
                    if (bf != null) out += bf else errors += "AceFile ${t.id} tidak bisa dibuka."
                }
                else -> Unit
            }
        }
        if (out.isEmpty()) {
            val detailMsg = errors.distinct().joinToString(" ").ifEmpty { "Tautan batch $q di Kusonime memakai hoster yang belum didukung." }
            throw ApiError(detailMsg)
        }
        return out.distinctBy { "${it.hoster}|${it.url}" }
            .sortedBy { hostRank(it.hoster) }
    }
}
