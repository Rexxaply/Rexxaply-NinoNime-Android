package com.ninonime.app.ui.common

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.GachaDeck
import com.ninonime.app.data.GachaEmpty
import com.ninonime.app.data.GachaLogic
import com.ninonime.app.data.GachaMotion
import com.ninonime.app.data.source.GenreLogic
import com.ninonime.app.ui.player.PlayerHost
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.ceil
import kotlin.random.Random

/** Yang ditulis di bawah sampul hasil gacha. [score] dan [synopsis] boleh kosong. */
class GachaFace(val title: String, val score: String, val line: String, val synopsis: String)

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
 * Gacha untuk yang bingung memilih: lima kartu dikocok selagi judul-judul lewat di bawahnya, satu diambil dari kipasnya dengan cara
 * yang selalu berganti ([GachaMotion.Take]), maju ke tengah, lalu berputar dan meletup menjadi sampul dengan rating dan sinopsisnya. [draw] mengundi satu
 * judul bergenre `want` dan melengkapi keterangannya ([GachaEmpty] = tidak ada yang cocok); kartunya terus mengacak sampai hasilnya siap. [pool] = judul
 * yang sudah dimuat, untuk nama yang lewat dan kartu samping. [genres] = daftar genre (id dan nama), diminta saat lembarnya dibuka. Gambarnya di [GachaStage]. Animasi HP dimatikan = langsung terbuka.
 */
@Composable
fun <T : Any> GachaCard(
    state: GachaState<T>, prompt: String, play: String, playIcon: String,
    keyOf: (T) -> String, faceOf: (T) -> GachaFace, pool: () -> List<T>, draw: suspend (recent: List<String>, want: List<String>) -> T?,
    genreTitle: String, genres: suspend () -> List<Pair<String, String>>,
    art: @Composable (T, Modifier) -> Unit, onOpen: (T) -> Unit, onPlay: (T) -> Unit, modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val still = reduceMotion()
    val haptic = LocalHapticFeedback.current
    val clock = remember { mutableFloatStateOf(0f) }
    var hand by remember {
        val open = state.phase == GachaState.Phase.SHOW
        mutableStateOf(GachaHand(if (open) GachaScene.REVEAL else GachaScene.BACK, if (open) -100f else 0f, intArrayOf(0, 1, 2, 3, 4)))
    }
    var faces by remember { mutableStateOf<List<T?>>(List(GachaMotion.CARDS) { i -> state.pick.takeIf { i == GachaMotion.MID } }) }
    var fresh by remember { mutableStateOf(false) }       // dibuka selagi layar ini tampil, bukan sisa kunjungan sebelumnya
    DisposableEffect(state) { onDispose { if (state.phase == GachaState.Phase.SPIN) { state.phase = GachaState.Phase.IDLE; state.pick = null } } }
    // sampul kartu samping; rak Beranda bisa saja belum terisi saat kartunya pertama tampil
    LaunchedEffect(Unit) {
        while (faces.count { it == null } > 1) {
            val more = pool().shuffled()
            if (state.phase != GachaState.Phase.SPIN) faces = faces.mapIndexed { i, t -> t ?: more.getOrNull(i) }
            delay(1_500)
        }
    }
    // jam animasi: penuh selama mengacak dan membuka, separuhnya saat menunggu, berhenti selagi halaman pemutar menutupi Beranda
    val live = !still && PlayerHost.mode != PlayerHost.Mode.FULL
    LaunchedEffect(live) {
        if (!live) return@LaunchedEffect
        val from = clock.floatValue; val start = withFrameNanos { it }
        while (true) {
            val now = from + (withFrameNanos { it } - start) / 1e9f
            val busy = hand.scene == GachaScene.SPIN || hand.scene == GachaScene.PICK || hand.scene == GachaScene.REVEAL && now - hand.at < 3.5f
            if (busy || now - clock.floatValue >= .03f) clock.floatValue = now
        }
    }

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
            val all = pool(); val names = all.map { faceOf(it).title }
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
                delay((GachaMotion.POP * 1000).toLong()); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                delay(((GachaMotion.TEXT_AT - GachaMotion.POP) * 1000).toLong())
            }
            fresh = !still; state.pick = hit; state.phase = GachaState.Phase.SHOW
        }
    }

    var picking by remember { mutableStateOf(false) }
    if (picking) GachaGenres(state, genreTitle, genres) { picking = false }

    val shape = RoundedCornerShape(22.dp)
    BoxWithConstraints(
        modifier.fillMaxWidth().clip(shape).background(Brush.verticalGradient(listOf(Color(0xFF1A2338), Nn.S1))).border(1.dp, Nn.Line, shape).animateContentSize(IosSmooth),
    ) {
        val wide = maxWidth >= 560.dp
        val stage: @Composable (Modifier) -> Unit = { m ->
            val done = state.pick?.takeIf { state.phase == GachaState.Phase.SHOW }
            GachaStage(
                hand, { clock.floatValue }, faces, art, if (done != null) "Buka ${faceOf(done).title}" else "Kartu tertutup",
                when { done != null -> ({ onOpen(done) }); state.phase == GachaState.Phase.IDLE -> ({ spin() }); else -> null }, m,
            )
        }
        val body: @Composable (Modifier, Boolean) -> Unit = { m, center ->
            Column(m, horizontalAlignment = if (center) Alignment.CenterHorizontally else Alignment.Start) {
                val done = state.pick?.takeIf { state.phase == GachaState.Phase.SHOW }
                if (done != null) Result(faceOf(done), center, play, playIcon, fresh = fresh, onAgain = { spin() }, onPlay = { onPlay(done) }) { GenrePill(state.genres, true) { picking = true } }
                else {
                    Text(prompt, color = Nn.Mu, fontSize = 13.sp, lineHeight = 19.sp, textAlign = if (center) TextAlign.Center else TextAlign.Start)
                    Box(Modifier.padding(top = 14.dp)) { GenrePill(state.genres, state.phase == GachaState.Phase.IDLE) { picking = true } }
                    if (state.phase == GachaState.Phase.SPIN) Box(Modifier.fillMaxWidth().padding(top = 14.dp).heightIn(min = 52.dp), contentAlignment = if (center) Alignment.Center else Alignment.CenterStart) {
                        Text(state.name, color = Nn.Tx, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    } else {
                        if (state.failed.isNotEmpty()) Text(state.failed, color = Nn.RedT, fontSize = 12.5.sp, textAlign = if (center) TextAlign.Center else TextAlign.Start, modifier = Modifier.padding(top = 10.dp))
                        NnButton("Acak", { spin() }, Modifier.padding(top = 14.dp).widthIn(max = 360.dp))
                    }
                }
            }
        }
        if (wide) Row(Modifier.padding(end = 34.dp), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) { stage(Modifier.width(360.dp).height(320.dp)); body(Modifier.weight(1f).padding(vertical = 26.dp), false) }
        else Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            stage(Modifier.fillMaxWidth().height(300.dp)); body(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 2.dp, bottom = 18.dp), true)
        }
    }
}

/** Judul, rating, sinopsis, dan tombol hasilnya. [fresh] = kartunya baru saja terbuka: isinya ikut melompat masuk. */
@Composable
private fun Result(f: GachaFace, center: Boolean, play: String, playIcon: String, fresh: Boolean, onAgain: () -> Unit, onPlay: () -> Unit, genre: @Composable () -> Unit) {
    val pop = remember(f.title) { Animatable(if (fresh) 0f else 1f) }
    LaunchedEffect(f.title) { pop.animateTo(1f, spring(dampingRatio = .55f, stiffness = 380f)) }
    val enter = Modifier.graphicsLayer { val v = pop.value; alpha = v.coerceIn(0f, 1f); val k = .82f + .18f * v; scaleX = k; scaleY = k; translationY = (1f - v) * 22.dp.toPx() }
    val align = if (center) TextAlign.Center else TextAlign.Start
    var open by remember(f.title) { mutableStateOf(false) }
    Text(f.title, color = Nn.Tx, fontSize = 18.sp, lineHeight = 23.sp, fontWeight = FontWeight.ExtraBold, textAlign = align, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = enter.semantics { liveRegion = LiveRegionMode.Polite })
    if (f.score.isNotEmpty() || f.line.isNotEmpty()) Text(
        buildAnnotatedString {
            if (f.score.isNotEmpty()) withStyle(SpanStyle(color = Nn.Gold, fontWeight = FontWeight.Bold)) { append("★ ${f.score}") }
            if (f.line.isNotEmpty()) append((if (f.score.isNotEmpty()) "  ·  " else "") + f.line)
        },
        color = Nn.Mu, fontSize = 12.5.sp, lineHeight = 17.sp, textAlign = align, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = enter.padding(top = 6.dp),
    )
    Text(
        f.synopsis.ifEmpty { "Sinopsisnya belum ada." }, color = if (f.synopsis.isEmpty()) Nn.Mu else Nn.Soft, fontSize = 13.sp, lineHeight = 19.5.sp, textAlign = align,
        maxLines = if (open) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis,
        modifier = enter.padding(top = 12.dp).clickable(remember { MutableInteractionSource() }, null, enabled = f.synopsis.isNotEmpty()) { open = !open },
    )
    Box(enter.padding(top = 16.dp)) { genre() }
    Row(enter.padding(top = 14.dp).widthIn(max = 420.dp), Arrangement.spacedBy(10.dp)) {
        NnButton("Acak lagi", onAgain, Modifier.weight(1f), primary = false)
        NnButton(play, onPlay, Modifier.weight(1f), icon = playIcon)
    }
}

/** Tombol genre di kartu: "Semua genre", atau nama yang dipilih. */
@Composable
private fun GenrePill(sel: List<Pair<String, String>>, enabled: Boolean, onClick: () -> Unit) {
    val on = sel.isNotEmpty()
    Row(
        Modifier.clip(CircleShape).background(if (on) Nn.Red.copy(alpha = .16f) else Color.White.copy(alpha = .05f)).border(1.dp, if (on) Nn.Red.copy(alpha = .6f) else Nn.Line, CircleShape)
            .clickable(enabled = enabled, onClickLabel = "Pilih genre", onClick = onClick).heightIn(min = 44.dp).padding(horizontal = 16.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        Icon(NnIcons.get("filter", 2f), null, tint = if (on) Nn.RedT else Nn.Soft, modifier = Modifier.size(16.dp))
        Text(if (on) sel.joinToString(" · ") { it.second } else "Semua genre", color = if (on) Nn.Tx else Nn.Soft, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Lembar genre untuk Gacha. Pilihan yang tidak ada di daftarnya (sumber sudah diganti) dilepas, supaya tidak memakan jatah tanpa terlihat. */
@Composable
private fun <T : Any> GachaGenres(state: GachaState<T>, title: String, load: suspend () -> List<Pair<String, String>>, onClose: () -> Unit) {
    var all by remember { mutableStateOf<List<Pair<String, String>>?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(tick) {
        note = null
        val l = try { load() } catch (e: CancellationException) { ensureActive(); emptyList() } catch (_: Exception) { emptyList() }
        if (l.isEmpty()) note = "Genre belum bisa dimuat." else { all = l; state.genres = state.genres.filter { it in l } }
    }
    GenreSheet(
        title, all, state.genres.map { it.first }, GenreLogic.MAX,
        onToggle = { id -> all?.firstOrNull { it.first == id }?.let { state.genres = GachaLogic.toggle(state.genres, it, GenreLogic.MAX) } },
        onClear = { state.genres = emptyList() }, onClose = onClose, note = note, onRetry = { tick++ },
    )
}
