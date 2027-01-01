package com.ninonime.app.ui.screens.profile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Testers
import com.ninonime.app.ui.screens.ComparePage
import com.ninonime.app.ui.screens.ProfileShareDialog
import com.ninonime.app.ui.screens.QrPage
import com.ninonime.app.ui.screens.daysSince
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.launch

/** Mulai lebar ini profil tampil dua panel (tablet), sama dengan NinoNime PC. */
private const val WIDE = 700

/**
 * Halaman profil: [uid] null = milik sendiri (ada tombol Edit Profile), selain itu profil orang lain.
 * HP memakai [PhoneProfile], tablet memakai [WideProfile]; warnanya mengikuti pilihan pemilik atau bannernya.
 */
@Composable
fun ProfileScreen(uid: String?, onBack: () -> Unit, onEdit: () -> Unit) {
    BackHandler(onBack = onBack)
    val d = rememberProfileData(uid)
    val me = d.me
    if (me == null) { Waiting(d, onBack); return }
    var share by remember(me.uid) { mutableStateOf(false) }
    var page by rememberSaveable(me.uid) { mutableStateOf("") }
    LaunchedEffect(Unit) { Testers.load() }
    if (page == "qr") { QrPage(me) { page = "" }; return }
    if (page == "banding") { ComparePage(me.username, { page = "" }); return }
    val skin = rememberProfileSkin(me.primaryColor, me.accentColor, me.banner, me.bannerVideo, me.avatar)
    val compare = if (!me.mine && me.historyPublic && me.username.isNotBlank()) ({ page = "banding" }) else null
    val more: @Composable (Modifier) -> Unit = { m -> MoreButton(me.mine, onEdit, { share = true }, { page = "qr" }, compare, m) }
    CompositionLocalProvider(LocalProfileSkin provides skin) {
        if (LocalConfiguration.current.screenWidthDp >= WIDE) WideProfile(d, me, onBack, more)
        else PhoneProfile(d, me, onBack, more)
        if (share) ProfileShareDialog(me, d.frame, d.level, d.streak, daysSince(me.joined), d.equipped) { share = false }
    }
}

@Composable
private fun Waiting(d: ProfileData, onBack: () -> Unit) = Box(Modifier.fillMaxSize().background(Nn.Bg).statusBarsPadding(), Alignment.Center) {
    val scope = rememberCoroutineScope()
    val why = d.error
    if (why == null) CircularProgressIndicator(Modifier.size(30.dp), color = Nn.Gold, strokeWidth = 2.5.dp)
    else Column(Modifier.padding(24.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
        Text(why, color = Nn.Mu, fontSize = 14.sp, textAlign = TextAlign.Center)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Kembali", Modifier.clickable(onClick = onBack).padding(12.dp), color = Nn.Soft, fontWeight = FontWeight.Bold)
            Text("Coba lagi", Modifier.clickable { scope.launch { d.load() } }.padding(12.dp), color = Nn.Gold, fontWeight = FontWeight.Bold)
        }
    }
}
