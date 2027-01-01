package com.ninonime.desktop.ui.party

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.ninonime.app.data.ApiError
import com.ninonime.app.data.Chat
import com.ninonime.app.data.Exp
import com.ninonime.app.data.FlashbackLogic
import com.ninonime.app.data.Flashbacks
import com.ninonime.app.data.Mascot
import com.ninonime.app.data.MonthStats
import com.ninonime.app.data.RecapDuel
import com.ninonime.app.data.RecapDuels
import com.ninonime.app.data.RecapSync
import com.ninonime.app.data.Roadmap
import com.ninonime.app.data.ShareLink
import com.ninonime.app.data.Testers
import com.ninonime.app.data.UserHit
import com.ninonime.app.ui.common.DuelCard
import com.ninonime.app.ui.common.FlashCard
import com.ninonime.app.ui.common.MonthBar
import com.ninonime.app.ui.common.MonthTiles
import com.ninonime.app.ui.common.NameText
import com.ninonime.app.ui.common.QrCard
import com.ninonime.app.ui.common.RecapReadyCard
import com.ninonime.app.ui.common.RoadmapView
import com.ninonime.app.ui.common.qrColors
import com.ninonime.desktop.account.Person
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.Route
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.common.Field
import com.ninonime.desktop.ui.common.GhostButton
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.common.LinkText
import com.ninonime.desktop.ui.common.MascotArt
import com.ninonime.desktop.ui.common.SettingsPage
import com.ninonime.desktop.ui.common.Toasts
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

/* Paket 2 di PC: kartu QR, rekap bulanan dan bandingnya, peta jalan, dan kilas balik. Gambarnya ada di ui/common/SocialParts.kt milik aplikasi HP. */

/** Foto bulat tanpa bingkai; huruf pertama namanya bila belum ada foto. */
@Composable
internal fun RoundFace(name: String, url: String, size: Float, modifier: Modifier = Modifier) = Box(modifier.size(size.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Nn.Red, Color(0xFF7A1A20)))), Alignment.Center) {
    if (url.isEmpty()) Text(name.take(1).uppercase(), fontSize = (size * .41f).sp, fontWeight = FontWeight.Bold, color = Color.White) else Cover(url, null, size, Modifier.fillMaxSize())
}

/** Tepat di tengah jendela, dari mana pun dibuka. */
private object Middle : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) = IntOffset((windowSize.width - popupContentSize.width) / 2, (windowSize.height - popupContentSize.height) / 2)
}

/** Kartu QR profil [who]; dipindai dari HP teman. */
@Composable
internal fun QrWindow(who: Person, primary: Color?, accent: Color?, onClose: () -> Unit) {
    var link by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { link = ShareLink.code(who.uid)?.let(ShareLink::url); if (link == null) { Toasts.show("Kodenya belum bisa dibuat. Coba lagi."); onClose() } }
    Popup(Middle, onClose, PopupProperties(focusable = true)) { QrContent(who, link, primary, accent, onClose) }
}

@Composable
internal fun QrContent(who: Person, link: String?, primary: Color?, accent: Color?, onClose: () -> Unit) {
    val clip = LocalClipboardManager.current; val shape = RoundedCornerShape(34.dp)
    Column(Modifier.width(380.dp).background(Nn.S1, shape).border(1.dp, Nn.Line, shape).verticalScroll(rememberScrollState()).padding(14.dp), Arrangement.spacedBy(12.dp)) {
        QrCard(link, who.username, Testers.has(who.username), qrColors(primary, accent), face = { RoundFace(who.name, who.avatar, 76f) }, name = { NameText(who.name, who.look(), 21f, Color.White) }) { MascotArt(Mascot.WAVE, Modifier.fillMaxSize()) }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
            GhostButton("Salin link", Modifier.weight(1f), "copy", enabled = link != null) { link?.let { clip.setText(AnnotatedString(it)); Toasts.show("Link profil disalin.") } }
            GhostButton("Tutup", Modifier.weight(1f), onClick = onClose)
        }
    }
}

/** Rekap satu bulan, dan perbandingannya dengan seorang teman. [friend] = username yang langsung dibandingkan. */
@Composable
internal fun RecapScreen(friend: String) {
    val now = LocalDate.now(RecapSync.WIB)
    var month by remember { mutableStateOf(Flashbacks.wanted.also { Flashbacks.wanted = null } ?: FlashbackLogic.fresh(now)?.takeIf { it >= RecapDuels.FIRST } ?: YearMonth.from(now)) }
    var who by remember { mutableStateOf(friend) }; var tick by remember { mutableIntStateOf(0) }
    var mine by remember { mutableStateOf<Map<YearMonth, Exp.Recap>>(emptyMap()) }; var duels by remember { mutableStateOf<Map<Pair<String, YearMonth>, RecapDuel>>(emptyMap()) }
    var err by remember { mutableStateOf<String?>(null) }; var duelErr by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(month, tick) {
        err = null
        if (month !in mine) try { mine = mine + (month to (Exp.recapMonth(month) ?: throw ApiError("Belum ada rekap di bulan ini."))) } catch (e: CancellationException) { throw e } catch (e: Exception) { err = (e as? ApiError)?.message ?: "Rekapnya belum bisa dimuat. Cek internetmu." }
    }
    LaunchedEffect(who, month, tick) {
        duelErr = null
        if (who.isNotEmpty() && who to month !in duels) try { duels = duels + ((who to month) to RecapDuels.load(who, month)) } catch (e: CancellationException) { throw e } catch (e: Exception) { duelErr = (e as? ApiError)?.message ?: "Rekapnya belum bisa dimuat. Cek internetmu." }
    }
    RecapContent(month, YearMonth.from(now), { month = it }, mine[month], err, { tick++ }, who, duels[who to month], duelErr) { who = it }
}

@Composable
internal fun RecapContent(month: YearMonth, last: YearMonth, onMonth: (YearMonth) -> Unit, r: Exp.Recap?, err: String?, onRetry: () -> Unit, friend: String, duel: RecapDuel?, duelErr: String?, onFriend: (String) -> Unit) = SettingsPage("Rekap bulanan", "Tontonanmu selama sebulan, dari HP dan PC.", 820) {
    MonthBar(month, RecapDuels.FIRST, last = last, onPick = onMonth)
    when {
        r != null -> {
            MonthTiles(MonthStats(r.minutes, r.episodes, r.anime, r.active))
            if (r.top.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Paling lama ditonton", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp)) {
                    r.top.take(5).forEach { a ->
                        Column(Modifier.weight(1f)) {
                            Cover(a.cover, a.title, 160f, Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(16.dp)))
                            Text(a.title, Modifier.padding(top = 8.dp), fontSize = 13.5.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text("${a.eps} episode", fontSize = 12.5.sp, color = Nn.Mu, maxLines = 1)
                        }
                    }
                    repeat((5 - r.top.size).coerceAtLeast(0)) { Box(Modifier.weight(1f)) }
                }
            }
        }
        else -> Wait(err, onRetry)
    }
    Column(Modifier.padding(top = 10.dp), Arrangement.spacedBy(12.dp)) {
        Text("Bandingkan dengan teman", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        if (friend.isEmpty()) FriendPicker(onFriend)
        else {
            val me = Person.me()
            if (duel != null) DuelCard(duel, Modifier.widthIn(max = 560.dp), { RoundFace(me.name, me.avatar, 68f) }, { RoundFace(duel.name, duel.avatar, 68f) }) { url, t -> Cover(url, t, 110f, Modifier.fillMaxSize()) } else Wait(duelErr, onRetry)
            LinkText("Pilih teman lain", icon = "user") { onFriend("") }
        }
    }
}

@Composable
private fun Wait(err: String?, onRetry: () -> Unit) = Row(Modifier.fillMaxWidth().padding(vertical = 18.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
    Text(err ?: "Memuat rekap…", Modifier.weight(1f, fill = false), fontSize = 14.sp, lineHeight = 21.sp, color = Nn.Mu); if (err != null) LinkText("Coba lagi", icon = "refresh", onClick = onRetry)
}

@Composable
private fun FriendPicker(onPick: (String) -> Unit) {
    var q by remember { mutableStateOf("") }; var hits by remember { mutableStateOf<List<UserHit>?>(null) }
    LaunchedEffect(q) {
        if (q.trim().length < 2) { hits = null; return@LaunchedEffect }
        delay(260); hits = try { Chat.suggest(q.trim().removePrefix("@")) } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() }
    }
    Column(Modifier.widthIn(max = 560.dp), Arrangement.spacedBy(8.dp)) {
        Field("", q, { q = it.take(30) }, placeholder = "Cari nama atau username teman", icon = "search", hint = "Temanmu harus menampilkan riwayat tontonan di profilnya.")
        hits?.let { l ->
            if (l.isEmpty()) Text("Tidak ada pengguna dengan nama itu.", fontSize = 14.sp, color = Nn.Mu)
            l.forEach { u ->
                val src = remember { MutableInteractionSource() }; val shape = RoundedCornerShape(16.dp)
                Row(Modifier.fillMaxWidth().press(src, shape) { onPick(u.username) }.background(if (src.hovered()) Nn.S2 else Nn.S1, shape).padding(horizontal = 14.dp, vertical = 10.dp), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) {
                    RoundFace(u.name, u.avatar, 42f)
                    Column(Modifier.weight(1f)) { Text(u.name, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis); Text("@${u.username}", fontSize = 12.5.sp, color = Nn.Mu, maxLines = 1) }
                    Ic("chev", size = 17.dp, tint = Nn.Mu)
                }
            }
        }
    }
}

/** Peta jalan fitur; isinya diatur dari HP. */
@Composable
internal fun RoadmapScreen() {
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { Roadmap.load() }
    SettingsPage("Peta jalan", width = 760) {
        val l = Roadmap.items
        if (l == null) Row(Modifier.padding(vertical = 18.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Text(Roadmap.error ?: "Memuat peta jalan…", fontSize = 14.sp, color = Nn.Mu, textAlign = TextAlign.Start); if (Roadmap.error != null) LinkText("Coba lagi", icon = "refresh") { scope.launch { Roadmap.load() } } }
        else RoadmapView(l, { x -> scope.launch { Roadmap.vote(x)?.let { Toasts.show(it) } } }, null) { MascotArt(Mascot.POINT, Modifier.fillMaxSize()) }
    }
}

/** Kilas balik dan tawaran rekap bulan lalu di Beranda; berdampingan di jendela lebar. */
@Composable
internal fun FlashSection() {
    val m = LocalMetrics.current; val nav = LocalNavigator.current; val f = Flashbacks.now; val month = Flashbacks.ready
    Column(Modifier.fillMaxWidth().padding(horizontal = m.pad.dp), Arrangement.spacedBy(14.dp)) {
        if (month != null) RecapReadyCard(month, { Flashbacks.openReady(); nav.go(Route.Recap()) }, Modifier.widthIn(max = 620.dp)) { MascotArt(Mascot.POPCORN, Modifier.fillMaxSize()) }
        if (f != null) FlashCard(f, { nav.open(Flashbacks.anime(f)) }, Modifier.widthIn(max = 620.dp), mascot = { MascotArt(Mascot.READ, Modifier.fillMaxSize()) }) { Cover(f.cover, f.title, 62f, Modifier.fillMaxSize()) }
    }
}
