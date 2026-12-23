package com.ninonime.desktop.ui.account

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.app.data.Exp
import com.ninonime.app.data.Level
import com.ninonime.app.ui.screens.RankPlate
import com.ninonime.desktop.boot.Boot
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.common.MainButton
import com.ninonime.desktop.ui.common.SettingGroup
import com.ninonime.desktop.ui.common.SettingRow
import com.ninonime.desktop.ui.common.SettingsPage
import com.ninonime.desktop.ui.common.Toasts
import kotlinx.coroutines.launch

/** Level, login harian, tangga rank, dan dari mana EXP-nya datang. */
@Composable
internal fun LevelPage() {
    LaunchedEffect(Unit) { runCatching { Exp.refresh() }; runCatching { Exp.history() }; runCatching { Account.refreshProfile() } }
    LevelContent { Boot.scope.launch { runCatching { Exp.claim() }.onSuccess { Toasts.show(if (it.already) "Login hari ini sudah diklaim" else "+${it.gained} EXP" + if (it.coins > 0) " dan +${it.coins} koin" else "") }.onFailure { Toasts.show("Belum bisa diklaim. Coba lagi.") } } }
}

@Composable
internal fun LevelContent(onClaim: () -> Unit) = SettingsPage("Level dan rank", "Satu EXP untuk NinoNime dan Ninokuu, di HP maupun PC.", 900) {
    val p = Account.profile; val exp = p?.exp ?: 0
    val lv = Level.of(exp, p?.role.orEmpty())
    val left = Level.progress(exp, p?.role.orEmpty())
    val m = LocalMetrics.current
    Row(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(lv.color.copy(alpha = .2f), Nn.S1, Nn.S1)), RoundedCornerShape(24.dp)).padding(22.dp), Arrangement.spacedBy(24.dp), Alignment.CenterVertically) {
        Ring(lv.lv, left?.let { it.first.toFloat() / it.second } ?: 1f, lv.color, if (m.compact) 84f else 116f)
        Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
            RankLabel(lv, if (m.compact) 38f else 50f, withLevel = false)
            Text("${number(exp)} EXP", fontSize = (m.h2 * 1.15f).sp, fontWeight = FontWeight.Bold)
            Text(left?.let { "${number(it.second - it.first)} EXP lagi ke level ${lv.lv + 1}" } ?: "Level tertinggi", fontSize = 14.sp, color = Nn.Mu)
        }
    }
    Exp.daily?.let { Daily(it, onClaim) }
    Exp.today?.let { t ->
        SettingGroup("EXP hari ini") {
            Way("tv", "Menonton", t.watch, t.watchCap); Way("check", "Menyelesaikan episode", t.episode, t.episodeCap)
            Way("heart", "Menyukai episode", t.like, t.likeCap); Way("book", "Membaca chapter", t.read, t.readCap); Way("bookmark", "Menyimpan komik", t.library, t.libraryCap)
        }
    }
    SettingGroup("Tangga rank") {
        Level.ladder.forEachIndexed { i, s ->
            val now = lv.lv in s.from..s.to
            Row(Modifier.fillMaxWidth().background(if (now) s.color.copy(alpha = .12f) else Color.Transparent, RoundedCornerShape(15.dp)).padding(horizontal = 14.dp, vertical = 6.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { FxScope { RankPlate(s.name, i, animate = now, height = 46.dp) } }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Level ${s.from} sampai ${s.to}", fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                    Text(if (now) "Rank kamu sekarang" else if (lv.lv > s.to) "Sudah terlewati" else "${number(Level.total(s.from) - exp)} EXP lagi", fontSize = 12.5.sp, color = if (now) s.color else Nn.Mu)
                }
            }
        }
    }
    val past = Exp.historyCache.orEmpty().take(40)
    if (past.isNotEmpty()) SettingGroup("Riwayat EXP") {
        val time = remember { java.text.SimpleDateFormat("d MMM, HH.mm", java.util.Locale("id")) }
        past.forEach { e -> SettingRow(Exp.icon(e.kind), Exp.label(e.kind), listOf(e.note, time.format(java.util.Date(e.at))).filter { it.isNotBlank() }.joinToString(", ")) { Text("+${e.amount}", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Nn.Gold) } }
    }
}

@Composable
private fun Ring(level: Int, part: Float, color: Color, size: Float) {
    val at by animateFloatAsState(part.coerceIn(0f, 1f), tween(900))
    Box(Modifier.size(size.dp).drawBehind {
        val w = this.size.width * .09f; val box = Size(this.size.width - w, this.size.height - w); val from = Offset(w / 2, w / 2)
        drawArc(Nn.S2, 0f, 360f, false, from, box, style = Stroke(w))
        drawArc(color, -90f, 360f * at, false, from, box, style = Stroke(w, cap = StrokeCap.Round))
    }, Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) { Text("$level", fontSize = (size * .32f).sp, lineHeight = (size * .34f).sp, fontWeight = FontWeight.Bold); Text("Level", fontSize = 12.sp, color = Nn.Mu) }
    }
}

/** Login harian: tujuh hari seminggu, makin panjang streak-nya makin besar EXP-nya. */
@Composable
private fun Daily(d: Exp.Daily, onClaim: () -> Unit) = Column(Modifier.fillMaxWidth().background(Nn.S1, RoundedCornerShape(20.dp)).padding(18.dp), Arrangement.spacedBy(14.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
            Text("Login harian, hari ke-${d.day}", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(if (d.claimed) "Sudah diklaim. Kembali besok setelah pukul 00.00 WIB." else "${d.streak} hari beruntun, terbaik ${d.best} hari", fontSize = 13.5.sp, color = Nn.Mu)
        }
        if (!d.claimed) MainButton("Klaim +${Exp.loginExp(d.day)} EXP", onClick = onClaim) else Ic("check", "Sudah diklaim", 24.dp, Nn.Ok)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        val day = (d.day - 1) % 7 + 1
        for (i in 1..7) Box(Modifier.weight(1f).height(6.dp).background(if (i < day || i == day && d.claimed) Nn.Gold else Nn.S2, CircleShape))
    }
}

@Composable
private fun Way(icon: String, title: String, got: Int, cap: Int) = SettingRow(icon, title) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(110.dp).height(6.dp).clip(CircleShape).background(Nn.S2)) { Box(Modifier.fillMaxWidth((got.toFloat() / cap.coerceAtLeast(1)).coerceIn(0f, 1f)).fillMaxHeight().background(Nn.Gold)) }
        Text("$got / $cap", Modifier.widthIn(min = 64.dp), fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = if (got >= cap) Nn.Ok else Nn.Soft)
    }
}
