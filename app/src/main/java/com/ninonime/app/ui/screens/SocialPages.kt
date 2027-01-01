package com.ninonime.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.app.data.ApiError
import com.ninonime.app.data.Chat
import com.ninonime.app.data.FlashbackLogic
import com.ninonime.app.data.Flashbacks
import com.ninonime.app.data.Mascot
import com.ninonime.app.data.PcLogin
import com.ninonime.app.data.ProfileLink
import com.ninonime.app.data.ProfileThemeMath
import com.ninonime.app.data.PublicProfile
import com.ninonime.app.data.PublicProfiles
import com.ninonime.app.data.RecapDuel
import com.ninonime.app.data.RecapDuels
import com.ninonime.app.data.RecapSync
import com.ninonime.app.data.RoadItem
import com.ninonime.app.data.RoadState
import com.ninonime.app.data.Roadmap
import com.ninonime.app.data.ShareLink
import com.ninonime.app.data.Social
import com.ninonime.app.data.Testers
import com.ninonime.app.data.UserHit
import com.ninonime.app.ui.common.CoverImage
import com.ninonime.app.ui.common.DuelCard
import com.ninonime.app.ui.common.FlashCard
import com.ninonime.app.ui.common.LocalOpenAnime
import com.ninonime.app.ui.common.LocalOpenTab
import com.ninonime.app.ui.common.MascotArt
import com.ninonime.app.ui.common.MascotLive
import com.ninonime.app.ui.common.MonthBar
import com.ninonime.app.ui.common.NameText
import com.ninonime.app.ui.common.NnAlert
import com.ninonime.app.ui.common.NnField
import com.ninonime.app.ui.common.NnTextButton
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.common.QrCard
import com.ninonime.app.ui.common.RecapReadyCard
import com.ninonime.app.ui.common.RoadmapView
import com.ninonime.app.ui.common.lookOf
import com.ninonime.app.ui.common.qrColors
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

/* Paket 2 di HP: kartu QR, banding rekap, peta jalan, dan kilas balik. Gambarnya sendiri ada di ui/common/SocialParts.kt yang dipakai bersama PC. */

@Composable
private fun Waiting(text: String?, onRetry: () -> Unit) = Column(Modifier.fillMaxWidth().padding(vertical = 60.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
    if (text == null) CircularProgressIndicator(Modifier.size(28.dp), color = Nn.Gold, strokeWidth = 2.5.dp)
    else {
        Text(text, color = Nn.Mu, fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center)
        Text("Coba lagi", Modifier.clip(CircleShape).clickable(onClick = onRetry).padding(horizontal = 18.dp, vertical = 12.dp), color = Nn.Gold, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

/** Rekam isinya ke [layer] supaya yang dibagikan persis seperti di layar. */
private fun Modifier.recorded(layer: GraphicsLayer) = drawWithContent { layer.record { this@drawWithContent.drawContent() }; drawLayer(layer) }

/** Kartu QR sebuah profil; [given] null = milik sendiri. Dari sini juga memindai kartu teman. */
@Composable
internal fun QrPage(given: PublicProfile?, onBack: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); val open = LocalOpenTab.current; val layer = rememberGraphicsLayer()
    var me by remember { mutableStateOf(given) }; var link by remember { mutableStateOf<String?>(null) }
    var err by remember { mutableStateOf<String?>(null) }; var tick by remember { mutableIntStateOf(0) }; var busy by remember { mutableStateOf(false) }
    LaunchedEffect(tick) {
        err = null; Testers.load()
        try {
            val p = me ?: PublicProfiles.load(null).also { me = it }
            link = ShareLink.code(p.uid)?.let(ShareLink::url) ?: throw ApiError("Kodenya belum bisa dibuat. Coba lagi.")
        } catch (e: CancellationException) { throw e } catch (e: Exception) { err = (e as? ApiError)?.message ?: "Kartunya belum bisa dimuat. Cek internetmu." }
    }
    fun run(block: suspend () -> Unit) { if (busy) return; busy = true; scope.launch { try { block() } catch (e: CancellationException) { throw e } catch (e: Exception) { NnToast.show(e.message ?: "Belum berhasil. Coba lagi.") } finally { busy = false } } }
    PageFrameFixed("Kartu QR", onBack) {
        val p = me
        if (p == null || err != null) { Waiting(err) { tick++ }; return@PageFrameFixed }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            fun tone(h: String?) = ProfileThemeMath.parse(h)?.let { Color(0xFF000000.toInt() or it) }
            Box(Modifier.recorded(layer)) {
                QrCard(link, p.username, Testers.has(p.username), qrColors(tone(p.primaryColor), tone(p.accentColor)), face = { Avatar(p.name, p.avatar, 76) }, name = { NameText(p.name, lookOf("name", p.username, p.mine), 21f, Color.White) }) { MascotArt(Mascot.WAVE, Modifier.fillMaxSize()) }
            }
            RecapButton("Bagikan", "send", true, busy || link == null, Modifier.fillMaxWidth()) { run { shareImage(ctx, storyBitmap(captureCard(layer)), "Profil ${p.name} di NinoNime\n$link", "kartu-ninonime.png", "Bagikan kartu QR") } }
            RecapButton("Pindai kartu teman", "search", false, busy, Modifier.fillMaxWidth()) {
                run {
                    when (val r = PcLogin.read(ctx)) {
                        is PcLogin.Read.Text -> {
                            val code = ProfileLink.code(r.text)
                            if (code == null) NnToast.show("Itu bukan kartu QR NinoNime.") else ShareLink.resolve(code)?.let { open("profile/$it") } ?: NnToast.show("Profilnya tidak ditemukan.")
                        }
                        PcLogin.Read.Unavailable -> NnToast.show("Pemindai belum siap di HP ini. Coba sebentar lagi.")
                        PcLogin.Read.Cancelled -> Unit
                    }
                }
            }
        }
    }
}

/** Bulan yang pertama ditampilkan: bulan lalu selama lima hari pertama, selain itu bulan ini. */
internal fun startMonth(): YearMonth { val now = LocalDate.now(RecapSync.WIB); return FlashbackLogic.fresh(now)?.takeIf { it >= RecapDuels.FIRST } ?: YearMonth.from(now) }

/** Rekapku di samping rekap teman. [username] null = pilih temannya dulu. */
@Composable
internal fun ComparePage(username: String?, onBack: () -> Unit, start: YearMonth = startMonth()) {
    var who by remember { mutableStateOf(username) }
    val pick = who
    PageFrameFixed("Bandingkan rekap", { if (username == null && who != null) who = null else onBack() }) { if (pick == null) FriendPicker { who = it } else Duel(pick, start) }
}

@Composable
private fun Duel(username: String, start: YearMonth) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); val layer = rememberGraphicsLayer()
    var month by remember { mutableStateOf(start) }; var got by remember { mutableStateOf<Map<YearMonth, RecapDuel>>(emptyMap()) }
    var err by remember { mutableStateOf<String?>(null) }; var tick by remember { mutableIntStateOf(0) }; var busy by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (Social.myAvatar.isEmpty()) runCatching { Social.refreshMyAvatar() } }
    LaunchedEffect(month, tick) {
        err = null
        if (month !in got) try { got = got + (month to RecapDuels.load(username, month)) } catch (e: CancellationException) { throw e } catch (e: Exception) { err = (e as? ApiError)?.message ?: "Rekapnya belum bisa dimuat. Cek internetmu." }
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        MonthBar(month, RecapDuels.FIRST, last = YearMonth.now(RecapSync.WIB)) { month = it }
        val d = got[month]
        if (d == null) Waiting(err) { tick++ }
        else {
            Box(Modifier.recorded(layer)) { DuelCard(d, me = { Avatar(Account.displayName, Social.myAvatar, 68) }, them = { Avatar(d.name, d.avatar, 68) }) { url, title -> CoverImage(url, title, Modifier.fillMaxSize()) } }
            RecapButton("Bagikan", "send", true, busy, Modifier.fillMaxWidth()) {
                if (!busy) { busy = true; scope.launch { runCatching { shareImage(ctx, storyBitmap(captureCard(layer)), "Rekapku dan ${d.name} di NinoNime", "banding-ninonime.png", "Bagikan rekap") }.onFailure { NnToast.show(it.message ?: "Gambarnya belum bisa dibuat.") }; busy = false } }
            }
        }
    }
}

@Composable
private fun FriendPicker(onPick: (String) -> Unit) {
    var q by remember { mutableStateOf("") }; var hits by remember { mutableStateOf<List<UserHit>?>(null) }
    LaunchedEffect(q) {
        if (q.trim().length < 2) { hits = null; return@LaunchedEffect }
        delay(260); hits = try { Chat.suggest(q.trim().removePrefix("@")) } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        NnField("", q, { q = it.take(30) }, placeholder = "Cari nama atau username teman", leading = "search")
        val l = hits
        if (l == null) Column(Modifier.fillMaxWidth().padding(top = 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            MascotLive(Mascot.SEARCH, 120.dp)
            Text("Siapa yang mau kamu bandingkan? Temanmu harus menampilkan riwayat tontonan di profilnya.", color = Nn.Mu, fontSize = 13.5.sp, lineHeight = 20.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
        } else if (l.isEmpty()) Text("Tidak ada pengguna dengan nama itu.", color = Nn.Mu, fontSize = 13.5.sp, modifier = Modifier.padding(vertical = 14.dp, horizontal = 4.dp))
        else l.forEach { u ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1).clickable { onPick(u.username) }.padding(12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Avatar(u.name, u.avatar, 44)
                Column(Modifier.weight(1f)) {
                    Text(u.name, color = Nn.Tx, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("@${u.username}", color = Nn.Mu, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(NnIcons.get("chev", 2f), null, tint = Nn.Mu, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** Peta jalan fitur. Developer bisa menambah, mengubah, dan menghapus isinya. */
@Composable
internal fun RoadmapPage(onBack: () -> Unit) {
    val scope = rememberCoroutineScope(); val dev = Account.profile?.role == "developer"
    var edit by remember { mutableStateOf<RoadItem?>(null) }; var editing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { Roadmap.load() }
    PageFrameFixed("Peta jalan", onBack) {
        val l = Roadmap.items
        if (l == null) Waiting(Roadmap.error) { scope.launch { Roadmap.load() } }
        else RoadmapView(l, { x -> scope.launch { Roadmap.vote(x)?.let { NnToast.show(it) } } }, if (dev) ({ edit = it; editing = true }) else null) { MascotArt(Mascot.POINT, Modifier.fillMaxSize()) }
    }
    if (editing) RoadEditor(edit) { editing = false }
}

@Composable
private fun RoadEditor(x: RoadItem?, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf(x?.title.orEmpty()) }; var note by remember { mutableStateOf(x?.note.orEmpty()) }; var state by remember { mutableStateOf(x?.state ?: RoadState.PLAN) }; var busy by remember { mutableStateOf(false) }
    fun save(s: RoadState?) { if (busy) return; busy = true; scope.launch { val e = Roadmap.save(x?.id, title, note, s); busy = false; if (e == null) onClose() else NnToast.show(e) } }
    NnAlert(
        onClose, title = { Text(if (x == null) "Tambah rencana" else "Ubah rencana") }, kicker = "DEVELOPER",
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                NnField("Judul", title, { title = it.take(60) }); NnField("Keterangan", note, { note = it.take(160) })
                LvTabs(listOf("Dikerjakan", "Berikutnya", "Selesai"), state.ordinal) { state = RoadState.entries[it] }
                if (x != null) Text("Hapus rencana ini", Modifier.clip(RoundedCornerShape(10.dp)).clickable { save(null) }.padding(horizontal = 4.dp, vertical = 10.dp), color = Nn.RedT, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
            }
        },
        confirmButton = { NnTextButton({ save(state) }, enabled = !busy) { Text("Simpan") } }, dismissButton = { NnTextButton(onClose) { Text("Batal") } },
    )
}

/** Kilas balik dan tawaran rekap bulan lalu di Beranda; tidak memakan tempat bila tidak ada. */
@Composable
internal fun FlashSection(divider: @Composable () -> Unit) {
    LaunchedEffect(Unit) { Flashbacks.load() }
    val f = Flashbacks.now; val m = Flashbacks.ready
    if (f == null && m == null) return
    val openAnime = LocalOpenAnime.current; val openTab = LocalOpenTab.current
    Column(Modifier.padding(top = 16.dp)) {
        if (m != null) RecapReadyCard(m, { Flashbacks.openReady(); AkunStore.recapBack = null; AkunStore.page = "recap"; openTab("akun") }) { MascotArt(Mascot.POPCORN, Modifier.fillMaxSize()) }
        if (f != null) FlashCard(f, { openAnime(Flashbacks.anime(f), "rel") }, Modifier.padding(top = if (m != null) 12.dp else 0.dp), mascot = { MascotArt(Mascot.READ, Modifier.fillMaxSize()) }) { CoverImage(f.cover, f.title, Modifier.fillMaxSize()) }
        divider()
    }
}
