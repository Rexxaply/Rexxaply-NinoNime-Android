package com.ninonime.desktop.ui.profile

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.ShareLink
import com.ninonime.app.data.WatchEntry
import com.ninonime.app.data.WatchHistory
import com.ninonime.app.data.komik.KomikHistItem
import com.ninonime.app.data.komik.KomikLibrary
import com.ninonime.desktop.account.FeedTab
import com.ninonime.desktop.account.ProfileFeed
import com.ninonime.desktop.account.ProfileInfo
import com.ninonime.desktop.account.Person
import com.ninonime.desktop.account.ProfileVisit
import com.ninonime.desktop.boot.Boot
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.Navigator
import com.ninonime.desktop.nav.Route
import com.ninonime.desktop.nav.SettingPage
import com.ninonime.desktop.ui.common.Toasts
import com.ninonime.desktop.ui.common.rememberSoft
import kotlinx.coroutines.launch

private val Shape = RoundedCornerShape(26.dp)

/** Jendela profil di atas halaman mana pun. Klik di luar atau Esc menutupnya. */
@Composable
fun ProfileWindow() {
    val nav = LocalNavigator.current
    val open = nav.profile
    // selagi memudar keluar, profil terakhir tetap digambar
    val last = remember { arrayOf("") }; if (open != null) last[0] = open
    AnimatedVisibility(open != null, enter = fadeIn(), exit = fadeOut()) {
        val uid = last[0]
        val visit = remember(uid) { ProfileVisit(uid) }
        LaunchedEffect(visit) { visit.load() }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .7f)).pointerInput(Unit) { detectTapGestures { nav.profile = null } }.padding(if (LocalMetrics.current.compact) 10.dp else 28.dp), Alignment.Center) {
            Box(Modifier.animateEnterExit(scaleIn(spring(dampingRatio = .72f, stiffness = 380f), .9f), scaleOut(targetScale = .95f)).pointerInput(Unit) { detectTapGestures {} }) {
                val who = visit.who
                if (who == null) Text(visit.error ?: "Memuat profil…", fontSize = 15.sp, color = Color.White)
                else ProfileView(who, visit.info, visit.feed, if (visit.mine) WatchHistory.shown else visit.feed.watched, if (visit.mine) KomikLibrary.hist else visit.feed.read, nav)
            }
        }
    }
}

/** Dua panel seperti di tablet: kartu di kiri, daftar di kanan, bannernya memudar di belakang keduanya. Jendela sempit memakai satu kolom. */
@Composable
internal fun ProfileView(who: Person, p: ProfileInfo, feed: ProfileFeed, watched: List<WatchEntry>?, read: List<KomikHistItem>?, nav: Navigator) {
    var tab by remember { mutableStateOf(FeedTab.WATCH) }
    LaunchedEffect(feed, tab) { feed.need(tab) }
    val k = rememberSkin(p.primary, p.accent, p.banner, who.avatar)
    val close = { nav.profile = null }
    CompositionLocalProvider(LocalSkin provides k) {
        val tabs = @Composable { SkinTabs(FeedTab.entries.map { it.label }, tab.ordinal) { tab = FeedTab.entries[it] } }
        val rows = @Composable { FeedList(tab, feed, watched, read, !who.mine && !p.historyPublic, nav) }
        if (LocalMetrics.current.width < 900) {
            Box(Modifier.widthIn(max = 460.dp).fillMaxWidth().clip(Shape).background(k.page).border(1.dp, k.line, Shape)) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    ProfileFront(who, p, last = false) { Actions(who, nav) }
                    Column(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 22.dp), Arrangement.spacedBy(14.dp)) { tabs(); rows() }
                }
                SkinIcon("x", "Tutup", Modifier.align(Alignment.TopEnd).padding(12.dp), close)
            }
        } else Box(Modifier.widthIn(max = 1080.dp).fillMaxWidth().heightIn(max = 780.dp).fillMaxHeight().clip(Shape).background(k.page).border(1.dp, k.line, Shape)) {
            Haze(p.banner.ifEmpty { who.avatar })
            Row(Modifier.fillMaxSize().padding(start = 28.dp, top = 28.dp, end = 28.dp), Arrangement.spacedBy(30.dp)) {
                val card = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
                Box(Modifier.width(390.dp).fillMaxHeight().shadow(22.dp, card).background(k.page, card).border(1.dp, k.line, card).clip(card)) {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { ProfileFront(who, p, last = false) { Actions(who, nav) } }
                }
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    Box(Modifier.fillMaxWidth(), Alignment.TopEnd) { SkinIcon("x", "Tutup", onClick = close) }
                    tabs()
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 14.dp, bottom = 26.dp)) { rows() }
                }
            }
        }
    }
}

@Composable
private fun Actions(who: Person, nav: Navigator) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
    val clip = LocalClipboardManager.current
    if (who.mine) SkinButton("Edit Profile", "pen", Modifier.weight(1f), main = true) { nav.profile = null; nav.go(Route.Settings(SettingPage.PROFILE)) }
    SkinButton("Copy Link", "copy", Modifier.weight(1f), main = !who.mine) {
        Boot.scope.launch {
            val code = who.uid.takeIf { it.isNotEmpty() }?.let { ShareLink.code(it) }
            if (code != null) clip.setText(AnnotatedString(ShareLink.url(code)))
            Toasts.show(if (code != null) "Link profil disalin." else "Link profil belum bisa dibuat. Coba lagi.")
        }
    }
}

/** Banner versi buram di balik kedua panel, memudar ke warna kartu. */
@Composable
private fun Haze(url: String) {
    val img by rememberSoft(url)
    // gambarnya sendiri yang memudar sampai habis, jadi menyatu dengan gradasi kartu tanpa garis patah
    Box(Modifier.fillMaxWidth().height(330.dp).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent { drawContent(); drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = .45f), .6f to Color.Black.copy(alpha = .10f), 1f to Color.Transparent), blendMode = BlendMode.DstIn) }) {
        img?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High) }
    }
}
