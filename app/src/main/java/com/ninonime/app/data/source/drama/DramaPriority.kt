package com.ninonime.app.data.source.drama

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull

/** Penyedia Drama & Film. [servers] = awalan nama server miliknya di daftar "Pilih Server" (VIP film dan VIP Series memakai nama yang sama). */
enum class DramaProvider(vararg val servers: String) {
    MOVIEBOX("NinoNime 1"),
    TAP2PLAY("NinoNime Play"),
    KISSKH("NinoNime DK"),
    VIP("NinoNime VIP"),
    VIP_SERIES("NinoNime VIP"),
    IDLIX("NinoNime 2"),
    BLURAY("NinoNime HD", "BlurayUFR"),
}

/**
 * Satu-satunya tempat urutan prioritas Drama & Film ditulis (murni, diuji di jvm-tests): katalog, server pemutar, dan sampul.
 * Mengubah urutan cukup di sini; [DramaSource], `ServerPolicy`, dan [DramaCovers] semuanya membaca dari berkas ini.
 */
object DramaPriority {
    /**
     * Beranda, daftar, dan pencarian: yang pertama utama. Berikutnya menggantikannya bila kosong, gagal, atau lewat waktu; selebihnya hanya
     * melengkapi di belakang (judul yang belum ada di sumber utama).
     */
    val CATALOG = listOf(DramaProvider.IDLIX, DramaProvider.TAP2PLAY)

    /** Server pemutar. BlurayUFR di ujung karena rantai pencariannya paling panjang. */
    val STREAMS = listOf(
        DramaProvider.MOVIEBOX, DramaProvider.TAP2PLAY, DramaProvider.KISSKH, DramaProvider.VIP, DramaProvider.VIP_SERIES,
        DramaProvider.IDLIX, DramaProvider.BLURAY,
    )

    /** Sampul pengganti dicari satu per satu menurut urutan ini, berhenti di yang pertama cocok. */
    val COVERS = listOf(
        DramaProvider.IDLIX, DramaProvider.TAP2PLAY, DramaProvider.MOVIEBOX, DramaProvider.KISSKH, DramaProvider.VIP, DramaProvider.VIP_SERIES,
    )

    /** Awalan nama server menurut [STREAMS], untuk memilih server awal. */
    val SERVERS: List<String> = STREAMS.flatMap { it.servers.toList() }.distinct()

    /** Kunci episode milik MovieBox (termasuk pilihan audio), dari sumber mana pun judulnya dibuka. */
    fun isMovieBoxKey(key: String): Boolean = key.startsWith("mb") && key.contains('|')

    /** Posisi server [name] di [STREAMS]; nama yang tidak dikenal di belakang semuanya. */
    fun rank(name: String): Int = STREAMS.indexOfFirst { p -> p.servers.any { owns(it, name) } }.let { if (it < 0) STREAMS.size else it }

    /** "NinoNime 1" memiliki "NinoNime 1 (HLS)", tetapi bukan "NinoNime 10". */
    private fun owns(prefix: String, name: String): Boolean =
        name.startsWith(prefix, true) && name.getOrNull(prefix.length)?.isLetterOrDigit() != true

    /** Server web Tap2Play: hanya cadangan bila tidak ada satu pun server langsung. */
    fun isSpareWeb(name: String, web: Boolean): Boolean = web && rank(name) == STREAMS.indexOf(DramaProvider.TAP2PLAY)

    /** Ada minimal satu server langsung dari sumber mana pun → server web Tap2Play dibuang; server web sumber lain tetap. */
    fun <T> dropSpareWeb(items: List<T>, nameOf: (T) -> String, webOf: (T) -> Boolean): List<T> =
        if (items.all(webOf)) items else items.filterNot { isSpareWeb(nameOf(it), webOf(it)) }

    /** MovieBox selalu pertama, lalu server langsung menurut [STREAMS], lalu halaman web menurut urutan yang sama. Urutan asli dipertahankan bila setara. */
    fun <T> order(items: List<T>, nameOf: (T) -> String, webOf: (T) -> Boolean): List<T> =
        items.sortedWith(compareBy({ rank(nameOf(it)) != 0 }, { webOf(it) }, { rank(nameOf(it)) }))

    /**
     * Hasil katalog: [primary] bila berisi dan selesai dalam [timeoutMs]; kosong, gagal, atau terlambat = [backup] (galatnya diteruskan).
     * [backup] tidak dipanggil sama sekali selama [primary] berhasil.
     */
    suspend fun <T> catalog(timeoutMs: Long, isEmpty: (T) -> Boolean, primary: suspend () -> T, backup: suspend () -> T): T {
        val t = withTimeoutOrNull(timeoutMs) { quiet { primary() } }
        return if (t != null && !isEmpty(t)) t else backup()
    }

    /**
     * Seperti [catalog], tetapi [complement] dimulai bersamaan: sumber utama berisi → [join] dengan pelengkap yang selesai paling lambat [graceMs]
     * sesudahnya (terlambat, kosong, atau gagal = hasil utama apa adanya); sumber utama bermasalah → pelengkap menggantikannya tanpa mulai dari
     * nol. Keduanya gagal = galat pelengkap.
     */
    suspend fun <T> complemented(
        timeoutMs: Long, graceMs: Long, isEmpty: (T) -> Boolean, primary: suspend () -> T, complement: suspend () -> T, join: (T, T) -> T,
    ): T = coroutineScope {
        val c = async { attempt { complement() } }
        var replaced = false
        val p = catalog(timeoutMs, isEmpty, primary) { replaced = true; c.await().getOrThrow() }
        val extra = if (replaced) null else withTimeoutOrNull(graceMs) { c.await() }?.getOrNull()
        c.cancel()
        if (extra == null || isEmpty(extra)) p else join(p, extra)
    }

    /**
     * Daftar server pertama untuk satu episode. [movieBox] dan [own] (server sumber judulnya) dimulai bersamaan:
     * - MovieBox berisi → ia di depan, dan [own] hanya ditunggu [ownGraceMs] lagi (yang terlambat menyusul lewat server cadangan);
     * - MovieBox kosong, gagal, atau lewat [movieBoxMs] → [own]; galat [own] diteruskan ke pemanggil.
     */
    suspend fun <T> firstStreams(movieBoxMs: Long, ownGraceMs: Long, movieBox: suspend () -> List<T>, own: suspend () -> List<T>): List<T> = coroutineScope {
        val m = async { withTimeoutOrNull(movieBoxMs) { quiet { movieBox() } }.orEmpty() }
        val o = async { attempt { own() } }
        val first = m.await()
        if (first.isEmpty()) return@coroutineScope o.await().getOrThrow()
        val rest = withTimeoutOrNull(ownGraceMs) { o.await().getOrNull() }.orEmpty()
        o.cancel()
        first + rest
    }

    /** Seperti `runCatching`, tetapi pembatalan milik pemanggil tetap diteruskan. */
    internal suspend fun <T> attempt(block: suspend () -> T): Result<T> = try { Result.success(block()) } catch (e: CancellationException) {
        currentCoroutineContext().ensureActive()
        Result.failure(e)
    } catch (e: Exception) { Result.failure(e) }

    internal suspend fun <T> quiet(block: suspend () -> T): T? = attempt(block).getOrNull()
}
