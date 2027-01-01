package com.ninonime.desktop.ui.party

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.Account
import com.ninonime.app.data.Anime
import com.ninonime.app.data.Birthday
import com.ninonime.app.data.BirthdayPick
import com.ninonime.app.data.Chat
import com.ninonime.app.data.ChimeEvent
import com.ninonime.app.data.Chimes
import com.ninonime.app.data.Finish
import com.ninonime.app.data.FinishParty
import com.ninonime.app.data.Level
import com.ninonime.app.data.Mascot
import com.ninonime.app.ui.common.BirthdayCard
import com.ninonime.app.ui.common.BirthdayShelf
import com.ninonime.app.ui.common.FinishView
import com.ninonime.desktop.account.Looks
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.Route
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.common.DragRow
import com.ninonime.desktop.ui.common.MascotArt
import com.ninonime.desktop.ui.common.MascotLive
import com.ninonime.desktop.ui.common.Toasts
import kotlinx.coroutines.launch

/** Perayaan tamat di atas halaman yang sedang dibuka. */
@Composable
internal fun FinishHost(onInfo: (Anime) -> Unit) {
    val f = FinishParty.now ?: return
    key(f) { FinishContent(f, { FinishParty.close(); onInfo(f.anime) }) { FinishParty.close() } }
}

@Composable
internal fun FinishContent(f: Finish, onInfo: () -> Unit, onClose: () -> Unit) =
    FinishView(f.anime.title, f.line, !Looks.moving, null, onInfo, onClose, cover = { Cover(f.anime.cover, null, 158f, Modifier.fillMaxSize()) }) { MascotLive(Mascot.PARTY, 132.dp) }

/** Suara dan pemberitahuan yang mengikuti angka yang sudah dipantau aplikasi: naik level dan pesan chat baru. */
@Composable
internal fun ChimeWatch() {
    LaunchedEffect(Unit) { var last = -1; snapshotFlow { Chat.unread }.collect { n -> if (last in 0 until n) Chimes.ring(ChimeEvent.CHAT); last = n } }
    LaunchedEffect(Unit) {
        var last: Pair<String?, Int>? = null
        snapshotFlow { Account.profile?.let { it.name to Level.of(it.exp, it.role.orEmpty()).lv } }.collect { now ->
            val old = last; last = now
            if (old != null && now != null && old.first == now.first && now.second > old.second && Account.profile?.role != "developer") { Chimes.ring(ChimeEvent.LEVEL); Toasts.show("Selamat! Kamu naik ke Level ${now.second}") }
        }
    }
}

/** Karakter yang berulang tahun hari ini, di Beranda. */
@Composable
internal fun BirthdaySection(line: List<BirthdayPick>) {
    val m = LocalMetrics.current; val nav = LocalNavigator.current; val fit = m.posters
    val scope = rememberCoroutineScope(); var busy by remember { mutableStateOf(false) }
    BirthdayShelf(
        Birthday.title, Birthday.dayLine, Birthday.gift, busy,
        onTake = { scope.launch { busy = true; try { Toasts.show(Birthday.take()) } finally { busy = false } } },
        side = m.pad.dp, mascot = { MascotArt(Mascot.BIRTHDAY, Modifier.fillMaxSize()) },
    ) {
        DragRow("ultah", line, fit, { it.char.id }) { p, _ ->
            BirthdayCard(p.char.name, p.show, p.watched != null, { nav.go(Route.Person(false, p.char.id)) }) { Cover(p.char.image, null, fit.width, Modifier.fillMaxSize()) }
        }
    }
}
