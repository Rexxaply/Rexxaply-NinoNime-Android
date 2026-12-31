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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.ninonime.app.data.GachaFace
import com.ninonime.app.data.source.GenreLogic
import com.ninonime.app.ui.player.PlayerHost
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive

/**
 * Gacha untuk yang bingung memilih: lima kartu dikocok selagi judul-judul lewat di bawahnya, satu diambil dari kipasnya dengan cara
 * yang selalu berganti ([GachaMotion.Take]), maju ke tengah, lalu berputar dan meletup menjadi sampul dengan rating dan sinopsisnya. [draw] mengundi satu
 * judul bergenre `want` dan melengkapi keterangannya ([GachaEmpty] = tidak ada yang cocok); kartunya terus mengacak sampai hasilnya siap. [pool] = judul
 * yang sudah dimuat, untuk nama yang lewat dan kartu samping. [genres] = daftar genre (id dan nama), diminta saat lembarnya dibuka. Jalannya di [GachaFlow], gambarnya di [GachaStage]. Animasi HP dimatikan = langsung terbuka.
 */
@Composable
fun <T : Any> GachaCard(
    state: GachaState<T>, prompt: String, play: String, playIcon: String,
    keyOf: (T) -> String, faceOf: (T) -> GachaFace, pool: () -> List<T>, draw: suspend (recent: List<String>, want: List<String>) -> T?,
    genreTitle: String, genres: suspend () -> List<Pair<String, String>>,
    art: @Composable (T, Modifier) -> Unit, onOpen: (T) -> Unit, onPlay: (T) -> Unit, modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current; val still = reduceMotion()
    // jamnya berhenti selagi halaman pemutar menutupi Beranda
    val flow = rememberGacha(state, !still && PlayerHost.mode != PlayerHost.Mode.FULL, still, keyOf, { faceOf(it).title }, pool, draw) { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
    var picking by remember { mutableStateOf(false) }
    if (picking) GachaGenres(state, genreTitle, genres) { picking = false }

    val shape = RoundedCornerShape(22.dp)
    BoxWithConstraints(
        modifier.fillMaxWidth().clip(shape).background(Brush.verticalGradient(listOf(Color(0xFF1A2338), Nn.S1))).border(1.dp, Nn.Line, shape).animateContentSize(IosSmooth),
    ) {
        val wide = maxWidth >= 560.dp
        val stage: @Composable (Modifier) -> Unit = { m ->
            val done = flow.done
            GachaStage(
                flow.hand, { flow.clock.floatValue }, flow.faces, art, if (done != null) "Buka ${faceOf(done).title}" else "Kartu tertutup",
                when { done != null -> ({ onOpen(done) }); state.phase == GachaState.Phase.IDLE -> ({ flow.spin() }); else -> null }, m,
            )
        }
        val body: @Composable (Modifier, Boolean) -> Unit = { m, center ->
            Column(m, horizontalAlignment = if (center) Alignment.CenterHorizontally else Alignment.Start) {
                val done = flow.done
                if (done != null) Result(faceOf(done), center, play, playIcon, fresh = flow.fresh, onAgain = { flow.spin() }, onPlay = { onPlay(done) }) { GenrePill(state.genres, true) { picking = true } }
                else {
                    Text(prompt, color = Nn.Mu, fontSize = 13.sp, lineHeight = 19.sp, textAlign = if (center) TextAlign.Center else TextAlign.Start)
                    Box(Modifier.padding(top = 14.dp)) { GenrePill(state.genres, state.phase == GachaState.Phase.IDLE) { picking = true } }
                    if (state.phase == GachaState.Phase.SPIN) Box(Modifier.fillMaxWidth().padding(top = 14.dp).heightIn(min = 52.dp), contentAlignment = if (center) Alignment.Center else Alignment.CenterStart) {
                        Text(state.name, color = Nn.Tx, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    } else {
                        if (state.failed.isNotEmpty()) Text(state.failed, color = Nn.RedT, fontSize = 12.5.sp, textAlign = if (center) TextAlign.Center else TextAlign.Start, modifier = Modifier.padding(top = 10.dp))
                        NnButton("Acak", { flow.spin() }, Modifier.padding(top = 14.dp).widthIn(max = 360.dp))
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
        onToggle = { id -> all?.firstOrNull { it.first == id }?.let { state.toggle(it) } },
        onClear = { state.genres = emptyList() }, onClose = onClose, note = note, onRetry = { tick++ },
    )
}
