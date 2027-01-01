package com.ninonime.app.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import com.ninonime.app.ui.common.BannerLoading
import com.ninonime.app.ui.common.GreetingLine
import com.ninonime.app.ui.common.StatusBarShade
import com.ninonime.app.ui.common.edgeToEdge
import com.ninonime.app.ui.common.homeBannerHeight
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.ninonime.app.R
import com.ninonime.app.data.Account
import com.ninonime.app.ui.quotes.ANIME_QUOTES
import com.ninonime.app.ui.quotes.AnimeQuoteState
import com.ninonime.app.ui.quotes.QuoteLine
import kotlinx.coroutines.delay
import java.util.Calendar

/** Salam sesuai jam HP pengguna. */
fun greeting(hour: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) = when (hour) {
    in 0..3 -> "Belum tidur juga"
    in 4..10 -> "Selamat Pagi"
    in 11..14 -> "Selamat Siang"
    in 15..17 -> "Selamat Sore"
    else -> "Selamat Malam"
}

/** Beranda: banner rekomendasi (logo & salam menempel di atasnya), kutipan, lalu bagian-bagian [homeSections]. */
@Composable
fun HomeScreen() {
    var hour by rememberSaveable { mutableIntStateOf(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) }
    // salam ikut berganti bila aplikasi dibiarkan terbuka melewati pergantian waktu
    LaunchedEffect(Unit) { while (true) { delay(60_000); hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY) } }

    // posisi gulir diingat (juga di HomeStore): pindah ke Jadwal lalu kembali tetap di tempat yang sama
    val st = rememberLazyListState(com.ninonime.app.data.HomeStore.homeIndex, com.ninonime.app.data.HomeStore.homeOffset)
    LaunchedEffect(st) {
        snapshotFlow { st.firstVisibleItemIndex to st.firstVisibleItemScrollOffset }
            .collect { (i, o) -> com.ninonime.app.data.HomeStore.homeIndex = i; com.ninonime.app.data.HomeStore.homeOffset = o }
    }
    LaunchedEffect(st) { snapshotFlow { st.isScrollInProgress }.collect { com.ninonime.app.data.HomeStore.homeScrolling = it } }
    LaunchedEffect(Unit) { com.ninonime.app.data.WatchHistory.ensure() }
    LaunchedEffect(Unit) { prefetchShelves() }
    val banner = rememberBannerAnime()
    val bannerH = homeBannerHeight()
    // tanpa banner isi halaman langsung lewat di balik bilah status, jadi latarnya muncul begitu digulir
    val bannerPx = if (banner?.isEmpty() == true) 0f else with(LocalDensity.current) { (bannerH * 0.8f).toPx() }
    val shade by remember(bannerPx) { derivedStateOf { st.firstVisibleItemIndex > 0 || st.firstVisibleItemScrollOffset > bannerPx } }
    val brand: @Composable () -> Unit = {
        Column {
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.logo), contentDescription = "NinoNime", modifier = Modifier.height(34.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { com.ninonime.app.ui.komik.SwitchModeButton(toRead = true); ChatButton(); NotifBell() }
            }
            GreetingLine(greeting(hour), Account.displayName)
        }
    }
    val barPx = androidx.compose.foundation.layout.WindowInsets.statusBars.getTop(LocalDensity.current)
    // daftar lazy: hanya bagian yang dekat layar yang dibuat & digambar (lihat homeSections)
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = st, contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 120.dp)) {
            item(key = "head", contentType = "head") {
                Column(Modifier.padding(bottom = 10.dp)) {
                    when {
                        banner == null -> BannerLoading(Modifier.edgeToEdge(20.dp)) { brand() }
                        banner.isEmpty() -> Box(Modifier.statusBarsPadding()) { brand() }
                        else -> AnimeBanner(banner, Modifier.edgeToEdge(20.dp), brand)
                    }
                    QuoteLine(ANIME_QUOTES, AnimeQuoteState.index, Modifier.padding(top = 16.dp)) { AnimeQuoteState.index = it }
                }
            }
            homeSections(onFold = {
                val i = st.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "season" }?.index
                if (i != null) st.animateScrollToItem(i, -barPx)
            })
            item(key = "discuss", contentType = "discuss") { DiscussHomeSection() }
        }
        StatusBarShade(shade, Modifier.align(Alignment.TopCenter))
        com.ninonime.app.ui.common.HomeUpdateBar(st, Modifier.align(Alignment.TopCenter))
    }
    MatureGate()      // dialog 18+ selalu terpasang (di luar daftar lazy)
}
