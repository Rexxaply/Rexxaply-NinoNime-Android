package com.ninonime.app.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.ninonime.app.data.GachaDeck
import com.ninonime.app.data.GachaEmpty
import com.ninonime.app.data.GachaLogic
import com.ninonime.app.data.GachaMotion
import com.ninonime.app.data.source.GenreLogic
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.ceil
import kotlin.random.Random

/** Isi satu Gacha selama aplikasi terbuka: digulir jauh lalu kembali, hasil terakhirnya masih di tempatnya. */
@Stable
class GachaState<T : Any> {
    enum class Phase { IDLE, SPIN, SHOW }

    var phase by mutableStateOf(Phase.IDLE)
    var pick by mutableStateOf<T?>(null)
    var name by mutableStateOf("")
    /** Pesan bila tidak dapat judul; kosong = tidak ada masalah. */
    var failed by mutableStateOf("")
    /** Genre pilihan (id dan nama), paling banyak [GenreLogic.MAX]. Kosong = semua genre. */
    var genres by mutableStateOf<List<Pair<String, String>>>(emptyList())
    /** Hasil yang belum lama keluar, supaya tidak langsung keluar lagi. */
    val recent = ArrayDeque<String>()
    /** Pilih atau lepas satu genre. */
    fun toggle(g: Pair<String, String>) { genres = GachaLogic.toggle(genres, g, GenreLogic.MAX) }
    fun note(key: String) { recent.remove(key); recent.addLast(key); while (recent.size > 30) recent.removeFirst() }
}

/** Gerakan yang baru dipakai di Gacha mana pun, supaya yang berikutnya terlihat berbeda. */
private object Moves {
    private val takes = ArrayDeque<GachaMotion.Take>()
    /** Letak kartu yang terakhir diambil di kipasnya. */
    var slot = -1
    fun take(): GachaMotion.Take = GachaLogic.other(GachaMotion.Take.entries, takes) { Random.nextInt(it) }.also { takes.addLast(it); if (takes.size > 2) takes.removeFirst() }
}

private const val DRAW_MS = 24_000L

/**
 * Jalannya satu Gacha, dipakai HP dan PC: kartu dikocok sampai [draw] mendapat judul, satu diambil, lalu dibuka. Tampilannya milik masing-masing
 * aplikasi, panggungnya [GachaStage]. [clock] = detik animasi, [hand] = susunan kartunya, [faces] = isi tiap kartu.
 */
@Stable
internal class GachaFlow<T : Any>(private val state: GachaState<T>, private val scope: CoroutineScope) {
    val clock = mutableFloatStateOf(0f)
    var hand by mutableStateOf((state.phase == GachaState.Phase.SHOW).let { open -> GachaHand(if (open) GachaScene.REVEAL else GachaScene.BACK, if (open) -100f else 0f, intArrayOf(0, 1, 2, 3, 4)) })
    var faces by mutableStateOf<List<T?>>(List(GachaMotion.CARDS) { i -> state.pick.takeIf { i == GachaMotion.MID } })
    /** Dibuka selagi layar ini tampil, bukan sisa kunjungan sebelumnya. */
    var fresh by mutableStateOf(false)
    val done: T? get() = state.pick?.takeIf { state.phase == GachaState.Phase.SHOW }

    lateinit var keyOf: (T) -> String
    lateinit var titleOf: (T) -> String
    lateinit var pool: () -> List<T>
    lateinit var draw: suspend (recent: List<String>, want: List<String>) -> T?
    /** Dipanggil tepat saat sampulnya terbuka. */
    var onPop: () -> Unit = {}
    /** Tanpa animasi: langsung terbuka. */
    var still = false

    fun spin() {
        if (state.phase == GachaState.Phase.SPIN) return
        state.phase = GachaState.Phase.SPIN; state.failed = ""; state.name = "Mengacak…"
        scope.launch {
            var why = "Belum dapat judul. Periksa internet, lalu coba lagi."
            val want = state.genres.map { it.first }
            val got = async {
                // batas waktu di dalam sumbernya juga berupa pembatalan; yang benar-benar dibatalkan hanya bila kartunya sudah tidak tampil
                try { withTimeoutOrNull(DRAW_MS) { draw(state.recent.toList(), want) } } catch (e: CancellationException) { ensureActive(); null } catch (e: GachaEmpty) { why = e.message.orEmpty(); null } catch (e: Exception) { null }
            }
            val all = pool(); val names = all.map { titleOf(it) }
            val deck = GachaDeck(GachaDeck.gather(hand.to)) { Random.nextInt(it) }; val chosen = Random.nextInt(GachaMotion.CARDS)
            hand = GachaHand(GachaScene.SPIN, clock.floatValue, hand.to, deck = deck, open = hand.scene == GachaScene.REVEAL)
            launch {
                // isinya baru diganti setelah semua kartunya tertutup
                if (!still) delay((GachaMotion.GATHER * 1000).toLong() + 60)
                state.pick = null
                if (all.size >= GachaMotion.CARDS) faces = all.shuffled().take(GachaMotion.CARDS)
                val hit = got.await()
                if (hit != null) faces = faces.mapIndexed { i, t -> if (i == chosen) hit else t }
            }
            val turns = GachaLogic.turns { Random.nextInt(it) }; var i = 0
            while (i < (if (still) 1 else turns) || !got.isCompleted) {
                state.name = GachaLogic.next(names, state.name) { Random.nextInt(it) }
                delay(if (still) 260L else GachaLogic.pace(i)); i++
            }
            val hit = got.await()
            // kocokannya diselesaikan dulu sampai satu pertukaran penuh; kartu yang diambil selalu dari samping, bukan dari tengah
            val past = (clock.floatValue - hand.at - GachaMotion.GATHER) / GachaMotion.STEP
            val n = deck.side(ceil(past.coerceAtLeast(0f)).toInt(), chosen, Moves.slot)
            hand = hand.stopAt(n)
            if (!still) delay(((n - past) * GachaMotion.STEP * 1000).toLong().coerceIn(0L, 6_000L))
            val fan = deck.slots(n); Moves.slot = fan[chosen]; val rest = GachaDeck.settle(fan, chosen)
            if (hit == null) {
                hand = GachaHand(GachaScene.BACK, clock.floatValue, rest); state.name = ""; state.failed = why; state.phase = GachaState.Phase.IDLE
                return@launch
            }
            state.note(keyOf(hit))
            if (!still) {
                state.name = "Dapat satu!"
                val take = Moves.take()
                hand = GachaHand(GachaScene.PICK, clock.floatValue, rest, chosen, fan, take = take, dir = if (Random.nextBoolean()) 1 else -1)
                delay((GachaMotion.takeTime(take) * 1000).toLong())
            }
            hand = GachaHand(GachaScene.REVEAL, if (still) -100f else clock.floatValue, rest, flip = if (Random.nextBoolean()) 1f else -1f)
            if (!still) {
                delay((GachaMotion.POP * 1000).toLong()); onPop()
                delay(((GachaMotion.TEXT_AT - GachaMotion.POP) * 1000).toLong())
            }
            fresh = !still; state.pick = hit; state.phase = GachaState.Phase.SHOW
        }
    }
}

/** [live] = jam animasinya berjalan. [awake] ditunggu tiap langkah; PC memakainya untuk berhenti selagi jendelanya tidak terlihat. */
@Composable
internal fun <T : Any> rememberGacha(
    state: GachaState<T>, live: Boolean, still: Boolean, keyOf: (T) -> String, titleOf: (T) -> String, pool: () -> List<T>,
    draw: suspend (recent: List<String>, want: List<String>) -> T?, awake: suspend () -> Unit = {}, onPop: () -> Unit = {},
): GachaFlow<T> {
    val scope = rememberCoroutineScope()
    val f = remember(state) { GachaFlow(state, scope) }
    f.keyOf = keyOf; f.titleOf = titleOf; f.pool = pool; f.draw = draw; f.onPop = onPop; f.still = still
    val rest by rememberUpdatedState(awake)
    DisposableEffect(state) { onDispose { if (state.phase == GachaState.Phase.SPIN) { state.phase = GachaState.Phase.IDLE; state.pick = null } } }
    // sampul kartu samping; rak Beranda bisa saja belum terisi saat kartunya pertama tampil
    LaunchedEffect(f) {
        while (f.faces.count { it == null } > 1) {
            val more = f.pool().shuffled()
            if (state.phase != GachaState.Phase.SPIN) f.faces = f.faces.mapIndexed { i, t -> t ?: more.getOrNull(i) }
            delay(1_500)
        }
    }
    // jam animasi: tiap bingkai selama mengacak dan membuka, lebih jarang saat menunggu
    LaunchedEffect(f, live) {
        if (!live) return@LaunchedEffect
        val clock = f.clock; val from = clock.floatValue; val start = withFrameNanos { it }
        while (true) {
            rest()
            val now = from + (withFrameNanos { it } - start) / 1e9f
            clock.floatValue = now
            val h = f.hand
            if (h.scene == GachaScene.BACK || h.scene == GachaScene.REVEAL && now - h.at > 3.5f) delay(24)
        }
    }
    return f
}
