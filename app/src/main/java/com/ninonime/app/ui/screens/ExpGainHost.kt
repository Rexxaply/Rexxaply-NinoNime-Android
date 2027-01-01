package com.ninonime.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.app.data.Level
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** [ver] naik tiap kali EXP bertambah saat pil masih tampil: pil yang sama diperpanjang (angka berguling), bukan diganti baru. */
private class Gain(val id: Int, val from: Long, val to: Long, val ver: Int = 0)

/**
 * Pil "+EXP" seperti di Ninokuu PWA: muncul tiap EXP profil bertambah (kanan bawah di atas bilah; di layar tanpa bilah, seperti pembaca, di kanan atas),
 * menampilkan jumlah, level + progres, dan bilah yang terisi dari posisi lama ke baru. Naik level: bilah mulai dari kosong, teks "Naik ke Lv N!" + toast.
 * Hilang sendiri setelah 3,2 dtk. Memantau `Account.profile.exp` (jadi cukup ada yang memuat ulang profil); akun developer tidak memunculkannya.
 */
@Composable
fun ExpGainHost(barHidden: Boolean) {
    var gain by remember { mutableStateOf<Gain?>(null) }
    LaunchedEffect(Unit) {
        var prev: Long? = null; var n = 0
        snapshotFlow { Account.profile?.let { it.exp to it.role.orEmpty() } }.collect { cur ->
            val before = prev
            prev = cur?.first
            if (cur == null || before == null || cur.first <= before || cur.second == "developer") return@collect
            val old = before
            val shown = gain
            gain = if (shown != null) Gain(shown.id, shown.from, cur.first, shown.ver + 1) else Gain(++n, old, cur.first)
            val role = cur.second
            val a = Level.of(old, role); val b = Level.of(cur.first, role)
            if (b.lv > a.lv) com.ninonime.app.data.Chimes.ring(com.ninonime.app.data.ChimeEvent.LEVEL)
            if (b.lv > a.lv) NnToast.show("Selamat! Kamu naik ke Level ${b.lv}" + if (b.rank != a.rank) " · rank ${b.rank}" else "")
        }
    }
    val g = gain ?: return
    androidx.compose.runtime.key(g.id) { ExpGainPill(g, barHidden) { if (gain?.id == g.id) gain = null } }
}

@Composable
private fun ExpGainPill(g: Gain, top: Boolean, onDone: () -> Unit) {
    val role = Account.profile?.role.orEmpty()
    val a = remember(g) { Level.of(g.from, role) }; val b = remember(g) { Level.of(g.to, role) }
    val up = b.lv > a.lv
    fun frac(exp: Long) = Level.progress(exp, role)?.let { (it.first.toFloat() / it.second).coerceIn(0f, 1f) } ?: 1f
    val enter = remember { Animatable(0f) }      // masuk: geser 20dp + membesar .96→1 dengan sedikit "membal" (cubic-bezier .2,.9,.3,1.2), 350 ms
    val fade = remember { Animatable(0f) }
    val bar = remember { Animatable(if (up) 0f else frac(g.from)) }
    var lastTo by remember { mutableStateOf(g.from) }
    // angka dihitung naik satu per satu (1, 2, 3, …) dengan getar tipis tiap langkah; selisih besar dilompati per beberapa angka agar ≤ ±0,7 dtk
    val amount = g.to - g.from
    var shown by remember { mutableStateOf(0L) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    LaunchedEffect(amount) {
        if (shown > amount) shown = amount
        val n = amount - shown
        if (n <= 0L) return@LaunchedEffect
        val step = ((n + 29L) / 30L).coerceAtLeast(1L)
        val gap = (700L / ((n + step - 1L) / step).coerceAtLeast(1L)).coerceIn(30L, 140L)
        while (shown < amount) {
            shown = minOf(amount, shown + step)
            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
            delay(gap)
        }
        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
    }
    // masuk sekali (per pil)
    LaunchedEffect(g.id) { enter.animateTo(1f, tween(350, easing = CubicBezierEasing(.2f, .9f, .3f, 1.2f))) }
    // tiap tambahan EXP (ver naik): bilah menyusul, pil ditampilkan lagi, dan hitung mundur 3,2 dtk dimulai ulang
    LaunchedEffect(g.ver) {
        val first = g.ver == 0
        if (!first && Level.of(g.to, role).lv > Level.of(lastTo, role).lv) bar.snapTo(0f)
        lastTo = g.to
        kotlinx.coroutines.coroutineScope {
            launch2 { fade.animateTo(1f, tween(if (first) 300 else 150)) }
            launch2 { delay(if (first) 200 else 0); bar.animateTo(frac(g.to), tween(1100, easing = CubicBezierEasing(.2f, .8f, .2f, 1f))) }
            launch2 { delay(3200); fade.animateTo(0f, tween(400)); onDone() }
        }
    }
    val shape = RoundedCornerShape(14.dp)
    Box(Modifier.fillMaxSize().then(if (top) Modifier.statusBarsPadding() else Modifier.navigationBarsPadding()), contentAlignment = if (top) Alignment.TopEnd else Alignment.BottomEnd) {
        Column(
            Modifier.padding(end = 12.dp, top = if (top) 70.dp else 0.dp, bottom = if (top) 0.dp else 96.dp)
                .graphicsLayer {
                    val e = enter.value
                    translationY = (1f - e) * 20.dp.toPx() * (if (top) -1f else 1f)
                    val sc = .96f + .04f * e; scaleX = sc; scaleY = sc
                    alpha = fade.value.coerceIn(0f, 1f)
                }
                .shadow(14.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
                // lebar mengikuti isi (bilah memakai fillMaxWidth, tanpa IntrinsicSize kartu ikut melebar selebar layar)
                .widthIn(min = 112.dp).width(IntrinsicSize.Max).clip(shape)
                .background(Color(0xE6141B28)).border(1.dp, Nn.Gold.copy(alpha = .4f), shape)
                .padding(start = 10.dp, end = 10.dp, top = 7.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    Modifier.size(18.dp).clip(RoundedCornerShape(6.dp)).background(Brush.linearGradient(listOf(Nn.Gold, Color(0xFFFF8A3D)))),
                    contentAlignment = Alignment.Center,
                ) { Icon(NnIcons.get("star", 2f), null, tint = Color(0xFF111111), modifier = Modifier.size(11.dp)) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("+", color = Nn.Gold, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
                    RollingNumber(fmtExp(shown), Nn.Gold, 13.sp, FontWeight.ExtraBold)
                    Text(" EXP", color = Nn.Gold, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
                }
            }
            val prog = Level.progress(g.to, role)
            Text(
                if (up) "Naik ke Lv ${b.lv}!" else if (prog != null) "Lv ${b.lv} · ${fmtExp(prog.first)} / ${fmtExp(prog.second)}" else "Lv ${b.lv} · maks",
                color = Nn.Soft, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false,
            )
            Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = .1f))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(bar.value.coerceIn(0f, 1f)).clip(CircleShape).background(Brush.horizontalGradient(listOf(Nn.Gold, Nn.Red))))
            }
        }
    }
}

/** Angka berguling (odometer): tiap digit berguling naik sendiri saat nilainya berubah; digit diposisikan dari kanan supaya satuan tetap segaris. */
@Composable
private fun RollingNumber(text: String, color: Color, size: androidx.compose.ui.unit.TextUnit, weight: FontWeight) {
    Row {
        text.forEachIndexed { i, ch ->
            androidx.compose.runtime.key(text.length - i) {
                AnimatedContent(
                    targetState = ch,
                    transitionSpec = {
                        // angka hanya naik: digit baru masuk dari bawah, digit lama keluar ke atas
                        (slideInVertically(tween(220, easing = CubicBezierEasing(.2f, .8f, .2f, 1f))) { it } + fadeIn(tween(140))) togetherWith
                            (slideOutVertically(tween(220, easing = CubicBezierEasing(.2f, .8f, .2f, 1f))) { -it } + fadeOut(tween(110)))
                    },
                    label = "roll",
                ) { c -> Text(c.toString(), color = color, fontSize = size, fontWeight = weight, maxLines = 1, softWrap = false) }
            }
        }
    }
}

private fun kotlinx.coroutines.CoroutineScope.launch2(block: suspend () -> Unit) { this.launch { block() } }
