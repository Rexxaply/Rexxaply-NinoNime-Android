package com.ninonime.app.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.ninonime.app.data.PublicProfile
import com.ninonime.app.ui.screens.EFFECT_ASPECT
import com.ninonime.app.ui.screens.EffectLayer
import com.ninonime.app.ui.screens.topOverlay

private val LISTS = listOf(ProfileList.WATCH, ProfileList.READ, ProfileList.LIKED, ProfileList.COMMENTS, ProfileList.SUMMARY)
private val CardShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)

/** Profil di tablet: kartunya di kiri, daftar aktivitas di kanan, dan bannernya memudar di belakang keduanya. */
@Composable
internal fun WideProfile(d: ProfileData, me: PublicProfile, onBack: () -> Unit, onEdit: () -> Unit, onShare: () -> Unit) {
    var list by rememberSaveable(me.uid) { mutableStateOf(ProfileList.WATCH) }
    val k = LocalProfileSkin.current
    val roomy = LocalConfiguration.current.screenWidthDp >= 900
    Box(Modifier.fillMaxSize().background(k.page), Alignment.TopCenter) {
        Haze(me.banner.ifBlank { me.avatar })
        Row(Modifier.widthIn(max = 1180.dp).fillMaxSize().statusBarsPadding().padding(horizontal = if (roomy) 28.dp else 18.dp).padding(top = 20.dp), Arrangement.spacedBy(if (roomy) 30.dp else 18.dp)) {
            Box(Modifier.width(if (roomy) 390.dp else 340.dp).fillMaxHeight().clip(CardShape).background(k.page).border(1.dp, k.line, CardShape)) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    Box(Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth()) {
                            BannerFace(me.banner, me.bannerVideo, 150.dp) { m -> Face(me.name, me.avatar, d.frame, me.exp, me.role, d.equipped, m, hold = !d.dressed) }
                            Column(Modifier.padding(horizontal = 18.dp), Arrangement.spacedBy(15.dp)) {
                                Identity(me.name, me.username, me.verified, me.role, d.level, me.mine, me.bio)
                                About(d, me, last = false)
                                Spacer(Modifier.navigationBarsPadding().height(30.dp))
                            }
                        }
                        d.equipped.effect?.let { EffectLayer(it, Modifier.topOverlay(EFFECT_ASPECT)) }
                        MoreButton(me.mine, onEdit, onShare, Modifier.align(Alignment.TopEnd).padding(12.dp))
                    }
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Row(Modifier.fillMaxWidth(), Arrangement.End) {
                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(k.panel).clickable(onClick = onBack), Alignment.Center) { Ic("x", k.text, 19.dp, "Tutup profil") }
                }
                LineTabs(LISTS.map { it.label }, LISTS.indexOf(list)) { list = LISTS[it] }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 14.dp)) {
                    ListBody(d, me, list) { list = it }
                    Spacer(Modifier.navigationBarsPadding().height(30.dp))
                }
            }
        }
    }
}

/** Banner yang sangat diburamkan. Gambarnya dimuat kecil lalu direntangkan, jadi tetap halus di Android lama yang tidak punya efek buram. */
@Composable
private fun Haze(image: String) {
    if (image.isBlank()) return
    // gambarnya sendiri yang memudar sampai habis, jadi menyatu dengan gradasi halaman tanpa garis patah
    Box(Modifier.fillMaxWidth().height(320.dp).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent { drawContent(); drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = .45f), .6f to Color.Black.copy(alpha = .10f), 1f to Color.Transparent), blendMode = BlendMode.DstIn) }) {
        AsyncImage(ImageRequest.Builder(LocalContext.current).data(image).size(24, 14).build(), null, Modifier.fillMaxSize().blur(40.dp), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
    }
}
