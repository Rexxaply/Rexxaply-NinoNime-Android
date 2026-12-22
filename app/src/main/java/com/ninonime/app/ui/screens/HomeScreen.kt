package com.ninonime.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import com.ninonime.app.ui.common.StatusBarShade
import com.ninonime.app.ui.common.edgeToEdge
import com.ninonime.app.ui.common.homeBannerHeight
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.ninonime.app.R
import com.ninonime.app.data.Account
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.delay
import java.util.Calendar

/** Salam sesuai jam HP pengguna. */
fun greeting(hour: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) = when (hour) {
    in 4..10 -> "Selamat Pagi"
    in 11..14 -> "Selamat Siang"
    in 15..17 -> "Selamat Sore"
    else -> "Selamat Malam"
}

/** Kalimat kecil bertema anime di bawah salam (dipilih acak tiap aplikasi dibuka). Tambah sesukanya. */
val ANIME_LINES = listOf(
    "Satu episode lagi… katanya.",
    "Opening-nya jangan di-skip, lagunya bagus.",
    "Hari ini plot armor-mu sedang aktif.",
    "Tokoh utama selalu telat, tapi tetap datang.",
    "Filler juga punya hati.",
    "Kekuatan persahabatan: terbukti ampuh sejak dulu.",
    "Cliffhanger minggu lalu masih bikin penasaran?",
    "Arc baru, semangat baru.",
    "Siapkan camilan, episode baru menanti.",
    "Mode maraton: aktif.",
    "Jangan lupa minum air di antara episode.",
    "Episode terakhir musim ini selalu paling deg-degan.",
    "Kalau ragu, tonton ulang episode favoritmu.",
    "Power-up dimulai setelah iklan ini.",
    "Rival terbaik adalah dirimu yang kemarin.",
    "Ending song juga layak didengar sampai habis.",
    "Waktunya istirahat dari dunia nyata sebentar.",
    "Season 2 dikonfirmasi? Semoga saja.",
)

/**
 * Beranda (sementara): salam "Selamat Pagi, Nama" + kalimat acak bertema anime (miring).
 * Isi Beranda (Terakhir Ditonton, 10 Hot Anime, Musim ini) menyusul di tahap 2.
 */
@Composable
fun HomeScreen() {
    var line by rememberSaveable { mutableIntStateOf(ANIME_LINES.indices.random()) }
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
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.logo), contentDescription = "NinoNime", modifier = Modifier.height(34.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { com.ninonime.app.ui.komik.SwitchModeButton(toRead = true); ChatButton(); NotifBell() }
        }
    }
    // daftar lazy: hanya bagian yang dekat layar yang dibuat & digambar (lihat homeSections)
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = st, contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 120.dp)) {
            item(key = "head", contentType = "head") {
                Column {
                    when {
                        banner == null -> Box(Modifier.edgeToEdge(20.dp).fillMaxWidth().height(bannerH).background(Nn.S1)) {
                            Box(Modifier.statusBarsPadding().padding(horizontal = 20.dp)) { brand() }
                        }
                        banner.isEmpty() -> Box(Modifier.statusBarsPadding()) { brand() }
                        else -> AnimeBanner(banner, Modifier.edgeToEdge(20.dp), brand)
                    }
                    Spacer(Modifier.height(18.dp))
                    Text(
                        buildAnnotatedString {
                            append(greeting(hour)); append(", ")
                            withStyle(SpanStyle(color = Nn.Gold)) { append(Account.displayName) }
                        },
                        style = MaterialTheme.typography.displaySmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        ANIME_LINES[line], style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic), color = Nn.Mu,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    Spacer(Modifier.height(24.dp))
                }
            }
            homeSections()
            item(key = "discuss", contentType = "discuss") { DiscussHomeSection() }
        }
        StatusBarShade(shade, Modifier.align(Alignment.TopCenter))
    }
    MatureGate()      // dialog 18+ selalu terpasang (di luar daftar lazy)
}
