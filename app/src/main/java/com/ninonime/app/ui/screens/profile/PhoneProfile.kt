package com.ninonime.app.ui.screens.profile

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.PublicProfile
import com.ninonime.app.ui.screens.EFFECT_ASPECT
import com.ninonime.app.ui.screens.EffectLayer
import com.ninonime.app.ui.screens.topOverlay

private val TABS = listOf("Profil", "Riwayat", "Aktivitas")

/** Profil di HP: satu kolom dengan tiga tab. Gradasinya diam, isinya yang bergulir. */
@Composable
internal fun PhoneProfile(d: ProfileData, me: PublicProfile, onBack: () -> Unit, onEdit: () -> Unit, onShare: () -> Unit) {
    var tab by rememberSaveable(me.uid) { mutableIntStateOf(0) }
    var past by rememberSaveable(me.uid) { mutableStateOf(ProfileList.WATCH) }
    var doing by rememberSaveable(me.uid) { mutableStateOf(ProfileList.SUMMARY) }
    val bar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Box(Modifier.fillMaxSize().background(LocalProfileSkin.current.page)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Box(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth()) {
                    BannerFace(me.banner, me.bannerVideo, 150.dp + bar, { m -> Face(me.name, me.avatar, d.frame, me.exp, me.role, d.equipped, m, hold = !d.dressed) }) { BannerBar(bar, onBack, onShare) }
                    Column(Modifier.padding(horizontal = 18.dp).padding(top = 8.dp), Arrangement.spacedBy(15.dp)) {
                        Identity(me.name, me.username, me.verified, me.role, d.level, me.mine)
                        Actions(me.mine, onEdit, onShare)
                        LineTabs(TABS, tab) { tab = it }
                        AnimatedContent(tab, transitionSpec = {
                            val side = if (targetState > initialState) 1 else -1
                            (fadeIn(tween(220)) + slideInHorizontally(tween(260)) { it / 12 * side }) togetherWith fadeOut(tween(90)) using SizeTransform(clip = false)
                        }, label = "profil") { t ->
                            when (t) {
                                0 -> About(d, me)
                                1 -> Column(verticalArrangement = Arrangement.spacedBy(14.dp)) { PickRow(listOf(ProfileList.WATCH, ProfileList.READ), past) { past = it }; ListBody(d, me, past) {} }
                                else -> Column(verticalArrangement = Arrangement.spacedBy(14.dp)) { PickRow(listOf(ProfileList.SUMMARY, ProfileList.LIKED, ProfileList.COMMENTS), doing) { doing = it }; ListBody(d, me, doing) { doing = it } }
                            }
                        }
                        Spacer(Modifier.navigationBarsPadding().height(90.dp))
                    }
                }
                // efek menutupi kartu dari atas dan ikut bergulir bersama isinya
                d.equipped.effect?.let { EffectLayer(it, Modifier.topOverlay(EFFECT_ASPECT)) }
            }
        }
    }
}

/** Kembali dan bagikan, di bawah bilah status; tepi atas digelapkan sedikit supaya jam tetap terbaca di banner terang. */
@Composable
private fun BannerBar(bar: Dp, onBack: () -> Unit, onShare: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(bar + 34.dp).background(Brush.verticalGradient(listOf(Color(0x66000000), Color.Transparent))))
    Row(Modifier.fillMaxWidth().padding(top = bar + 6.dp).padding(horizontal = 14.dp), Arrangement.SpaceBetween) {
        BannerButton("Kembali", onClick = onBack) { Ic("back", Color.White, 20.dp) }
        BannerButton("Bagikan profil", onClick = onShare) { ShareIcon(Color.White) }
    }
}
