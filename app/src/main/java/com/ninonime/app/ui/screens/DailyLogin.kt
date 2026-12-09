package com.ninonime.app.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.ninonime.app.data.Account
import com.ninonime.app.data.Exp
import com.ninonime.app.data.Supa
import com.ninonime.app.ui.player.PlayerHost
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

private val WIB = ZoneId.of("Asia/Jakarta")
private val Orange = Color(0xFFFF8A3D)
/** Hari terakhir popup otomatis ditampilkan (di memori; dibuka ulang aplikasi = boleh tampil lagi bila belum diklaim). */
private var autoShownFor: LocalDate? = null

/**
 * Login harian: cek status tiap aplikasi tampil dan tepat setelah 00.00 WIB. Bila hari ini belum diklaim (di NinoNime maupun Ninokuu),
 * popup muncul otomatis. Tidak mengganggu saat halaman pemutar terbuka.
 */
@Composable
fun DailyLoginHost(ready: Boolean) {
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val uid = Supa.session?.userId
    LaunchedEffect(owner, uid) {
        if (uid == null) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                runCatching { Exp.refresh() }
                val d = Exp.daily
                val today = LocalDate.now(WIB)
                if (d != null && !d.claimed && autoShownFor != today) { autoShownFor = today; Exp.lastClaim = null; Exp.loginPopup = true }
                val now = ZonedDateTime.now(WIB)
                val next = now.toLocalDate().plusDays(1).atStartOfDay(WIB).plusSeconds(3)
                delay(Duration.between(now, next).toMillis().coerceAtLeast(5_000))
            }
        }
    }
    val show = Exp.loginPopup && ready && Account.access == true && PlayerHost.mode != PlayerHost.Mode.FULL
    AnimatedVisibility(show, enter = fadeIn(), exit = fadeOut()) { LoginPopup { Exp.loginPopup = false } }
}

@Composable
private fun LoginPopup(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val d = Exp.daily
    val c = Exp.lastClaim
    val claimed = d?.claimed == true
    val day = c?.day?.takeIf { it > 0 } ?: d?.day ?: 1
    val streak = if (claimed) d?.streak ?: day else (d?.streak ?: 0)
    val week = (day - 1) / 7 + 1
    val first = (week - 1) * 7 + 1
    val gained = if (c != null && !c.already) c.gained + c.bonus else 0
    val compact = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 520
    var enter by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { enter = true }
    val pop by animateFloatAsState(if (enter) 1f else .86f, spring(dampingRatio = .6f, stiffness = Spring.StiffnessMediumLow), label = "pop")

    Box(
        Modifier.fillMaxSize().background(Color(0xB803050A)).clickable(remember { MutableInteractionSource() }, null) { if (!busy) onClose() }
            .statusBarsPadding().navigationBarsPadding().padding(if (compact) 8.dp else 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 460.dp).fillMaxWidth().graphicsLayer { scaleX = pop; scaleY = pop }
                .shadow(30.dp, RoundedCornerShape(30.dp)).clip(RoundedCornerShape(30.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF2A2420), Color(0xFF1A1C26), Color(0xFF2B1620))))
                .border(1.dp, Color.White.copy(alpha = .08f), RoundedCornerShape(30.dp))
                .clickable(remember { MutableInteractionSource() }, null) { }
                .verticalScroll(rememberScrollState()).padding(if (compact) 14.dp else 22.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 14.dp),
        ) {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(
                    Modifier.size(64.dp).shadow(18.dp, RoundedCornerShape(18.dp), spotColor = Orange).clip(RoundedCornerShape(18.dp))
                        .background(Brush.linearGradient(listOf(Nn.Gold, Orange))),
                    contentAlignment = Alignment.Center,
                ) { Icon(NnIcons.get("cal", 2.4f), null, tint = Color(0xFF1A1200), modifier = Modifier.size(30.dp)) }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(if (claimed) "Sudah diklaim hari ini" else "Login harian", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Tx, lineHeight = 25.sp)
                    Text("Day $day · Minggu ke-$week", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Nn.Gold)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Icon(NnIcons.get("flame", 2.2f), null, tint = Nn.Gold, modifier = Modifier.size(14.dp))
                        Text("Total streak: $streak hari", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Nn.Gold)
                    }
                }
                Box(Modifier.size(38.dp).clip(CircleShape).background(Color.White.copy(alpha = .08f)).clickable(enabled = !busy, onClick = onClose), contentAlignment = Alignment.Center) {
                    Icon(NnIcons.get("x", 2.2f), "Tutup", tint = Nn.Tx, modifier = Modifier.size(17.dp))
                }
            }
            Text(
                if (claimed) "+$gained EXP" + if ((c?.coins ?: 0) > 0) " · +${c!!.coins} koin" else "" else "+${Exp.loginExp(day)} EXP" + if (day % 7 == 0) " · bonus +50" else "",
                fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF1A1200), textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.CenterHorizontally).clip(CircleShape).background(Brush.horizontalGradient(listOf(Nn.Gold, Orange))).padding(horizontal = 22.dp, vertical = 9.dp),
            )
            // tujuh hari minggu ini: 2 kolom, hari ke-7 (bonus) selebar penuh
            for (row in 0 until 3) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (col in 0..1) {
                    val n = first + row * 2 + col
                    DayTile(n, done = n < day || (n == day && claimed), today = n == day, Modifier.weight(1f))
                }
            }
            DayTile(first + 6, done = first + 6 < day || (first + 6 == day && claimed), today = first + 6 == day, Modifier.fillMaxWidth(), bonus = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(NnIcons.get("clock", 2f), null, tint = Nn.Mu, modifier = Modifier.size(16.dp).padding(top = 2.dp))
                Text(
                    "Reset setiap pukul 00.00 WIB. Tiap minggu EXP setiap hari naik +10 (sampai minggu ke-4). Lewat sehari tanpa klaim, streak mulai lagi dari Day 1. " +
                        "Satu klaim berlaku untuk NinoNime & Ninokuu.", fontSize = 12.sp, color = Nn.Mu, lineHeight = 17.sp,
                )
            }
            Box(
                Modifier.fillMaxWidth().clip(CircleShape).background(Nn.Red).clickable(enabled = !busy) {
                    if (claimed) { onClose(); return@clickable }
                    busy = true
                    scope.launch {
                        runCatching { Exp.claim() }
                            .onSuccess { if (it.already) com.ninonime.app.ui.common.NnToast.show("Sudah diklaim hari ini (lewat Ninokuu).") }
                            .onFailure { com.ninonime.app.ui.common.NnToast.show(it.message ?: "Klaim gagal.") }
                        busy = false
                    }
                }.padding(vertical = 15.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (busy) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                else Text(if (claimed) "Siap!" else "Klaim sekarang", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
            }
        }
    }
}

@Composable
private fun DayTile(n: Int, done: Boolean, today: Boolean, modifier: Modifier, bonus: Boolean = false) {
    val shape = RoundedCornerShape(18.dp)
    var go by remember { mutableStateOf(false) }
    LaunchedEffect(done) { go = done }
    val check by animateFloatAsState(if (go) 1f else 0f, spring(dampingRatio = .45f), label = "chk")
    Row(
        modifier.clip(shape)
            .background(
                when {
                    bonus -> Brush.horizontalGradient(listOf(Color(0xFF3A1A22), Color(0xFF2C2418)))
                    done || today -> Brush.horizontalGradient(listOf(Color(0xFF2E2920), Color(0xFF2A2620)))
                    else -> Brush.horizontalGradient(listOf(Nn.S2, Nn.S2))
                },
            )
            .border(if (today) 1.6.dp else 1.dp, if (today) Nn.Gold else if (done) Nn.Gold.copy(alpha = .3f) else Nn.Line, shape)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(if (done) Nn.Gold else Color.White.copy(alpha = .07f)),
            contentAlignment = Alignment.Center,
        ) {
            when {
                done -> Icon(NnIcons.get("check", 3f), null, tint = Color(0xFF1A1200), modifier = Modifier.size(20.dp).graphicsLayer { scaleX = check; scaleY = check })
                bonus -> Icon(NnIcons.get("gift", 2.2f), null, tint = Nn.Soft, modifier = Modifier.size(20.dp))
                else -> Text("$n", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Soft)
            }
        }
        Column {
            Text("Day $n", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Tx)
            Text("+${Exp.loginExp(n)} EXP" + if (bonus) " · bonus +50" else "", fontSize = 12.5.sp, color = Nn.Soft)
        }
    }
}

