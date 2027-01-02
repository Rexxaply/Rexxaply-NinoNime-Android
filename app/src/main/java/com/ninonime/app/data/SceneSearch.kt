package com.ninonime.app.data

import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Mencari anime dari tangkapan layar lewat trace.moe. Dikirim langsung dari perangkat, bukan lewat server NinoNime: jatahnya 100 pencarian sebulan per
 * alamat internet, jadi tiap orang punya jatah sendiri. Gambarnya tidak disimpan di server NinoNime.
 */
object SceneSearch {
    private const val URL = "https://api.trace.moe/search?cutBorders&anilistInfo"

    /** [jpeg] = gambar yang sudah dikecilkan. Kembaliannya kosong bila tidak ada yang mirip. */
    suspend fun find(jpeg: ByteArray): List<Scene> = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(URL).header("User-Agent", "NinoNime").post(jpeg.toRequestBody("image/jpeg".toMediaType())).build()
        try {
            Supa.http.newCall(req).execute().use { r ->
                SceneLogic.trouble(r.code)?.let { throw ApiError(it) }
                SceneLogic.parse(r.body?.string().orEmpty())
            }
        } catch (e: CancellationException) { throw e } catch (e: ApiError) { throw e } catch (e: Exception) { throw ApiError("Pencariannya belum bisa dihubungi. Cek internetmu, lalu coba lagi.") }
    }

    /** Judul yang sama di sumber aplikasi; null = tidak ada yang persis sama. */
    suspend fun locate(s: Scene): Anime? = TitleFind.find(s.names, listOf(ContentCategory.ANIME, ContentCategory.DONGHUA))
}
