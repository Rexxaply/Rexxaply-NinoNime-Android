package com.ninonime.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.Birthday
import com.ninonime.app.data.Chat
import com.ninonime.app.data.ChimeEvent
import com.ninonime.app.data.Chimes
import com.ninonime.app.data.FinishParty
import com.ninonime.app.data.Mascot
import com.ninonime.app.data.PeopleLogic
import com.ninonime.app.data.TitleShare
import com.ninonime.app.ui.common.BirthdayCard
import com.ninonime.app.ui.common.BirthdayShelf
import com.ninonime.app.ui.common.Cover
import com.ninonime.app.ui.common.CoverImage
import com.ninonime.app.ui.common.FinishView
import com.ninonime.app.ui.common.LocalOpenTab
import com.ninonime.app.ui.common.MascotArt
import com.ninonime.app.ui.common.MascotLive
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.common.reduceMotion
import com.ninonime.app.ui.player.PlayerHost
import kotlinx.coroutines.launch

/** Perayaan tamat di atas semua layar, termasuk pemutar. Ditahan selama jendela kecil (PiP). */
@Composable
internal fun FinishHost(onInfo: (Anime) -> Unit) {
    val f = FinishParty.now ?: return
    if (PlayerHost.inPip) return
    key(f) {
        val haptic = LocalHapticFeedback.current; val a = f.anime
        val (_, share) = rememberShare(remember(f) { TitleShare.of(a) }, a.title, a.cover)
        LaunchedEffect(Unit) { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
        BackHandler { FinishParty.close() }
        FinishView(a.title, f.line, reduceMotion(), if (TitleShare.of(a) != null) share else null, { FinishParty.close(); onInfo(a) }, { FinishParty.close() }, cover = { Cover(a.cover, a.title, Modifier.fillMaxSize()) }) { MascotLive(Mascot.PARTY, 132.dp) }
    }
}

/** Bunyi pesan baru di Chat Publik selama chatnya tidak dibuka. Angkanya dari pemeriksaan yang sudah ada, tanpa permintaan tambahan. */
@Composable
internal fun ChatChime() = LaunchedEffect(Unit) {
    var last = -1
    snapshotFlow { Chat.unread }.collect { n -> if (last in 0 until n) Chimes.ring(ChimeEvent.CHAT); last = n }
}

/** Karakter yang berulang tahun hari ini, di Beranda. Tidak memakan tempat bila tidak ada. */
@Composable
internal fun BirthdaySection() {
    LaunchedEffect(Unit) { Birthday.load() }
    val line = Birthday.line
    if (line.isEmpty()) return
    val go = LocalOpenTab.current; val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    BirthdayShelf(
        if (Birthday.today()) "Ulang tahun hari ini" else "Ulang tahun karakter", Birthday.date?.let { (m, d) -> PeopleLogic.date(0, m, d) }.orEmpty(), Birthday.gift, busy,
        onTake = { scope.launch { busy = true; try { NnToast.show(Birthday.take()) } finally { busy = false } } }, onClose = { Birthday.hide() },
        modifier = Modifier.padding(top = 10.dp), mascot = { MascotArt(Mascot.BIRTHDAY, Modifier.fillMaxSize()) },
    ) {
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            items(line, key = { it.char.id }) { p ->
                BirthdayCard(p.char.name, p.show, p.watched != null, { go("person/c/${p.char.id}") }, Modifier.width(112.dp)) { CoverImage(p.char.image, p.char.name, Modifier.fillMaxSize()) }
            }
        }
    }
}
