package com.ninonime.app.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Equipped
import com.ninonime.app.data.Level
import com.ninonime.app.ui.screens.EffectLayer
import com.ninonime.app.ui.screens.StatCardBody

/** Isi kartu pratinjau, dari formulir Edit Profil yang sedang dibuka. */
internal class PreviewData(
    val name: String, val username: String, val avatar: String, val banner: String, val exp: Long, val role: String, val skin: ProfileSkin,
    val oldFrame: String, val streak: Int? = null, val bannerVideo: String = "", val verified: Boolean = false,
)

private val Shape = RoundedCornerShape(24.dp)

/** Kartu profil kecil yang langsung berubah selagi diedit. [onBanner] dan [onFace] = pensil di banner dan foto; [busy] = keterangan selagi mengunggah. */
@Composable
internal fun ProfilePreviewCard(d: PreviewData, eq: Equipped, modifier: Modifier = Modifier, busy: String? = null, onBanner: (() -> Unit)? = null, onFace: (() -> Unit)? = null) {
    val lv = remember(d.exp, d.role) { Level.of(d.exp, d.role) }
    CompositionLocalProvider(LocalProfileSkin provides d.skin) {
        Box(modifier.fillMaxWidth().clip(Shape).background(d.skin.page).border(1.dp, d.skin.line, Shape)) {
            Column {
                BannerFace(d.banner, d.bannerVideo, 126.dp, { m ->
                    Box(m) {
                        Face(d.name, d.avatar, d.oldFrame, d.exp, d.role, eq)
                        if (onFace != null) Pencil("Ganti foto profil", Modifier.align(Alignment.TopEnd), onFace)
                    }
                }) {
                    if (onBanner != null) {
                        Box(Modifier.fillMaxWidth().height(70.dp).clickable(onClick = onBanner))
                        Box(Modifier.fillMaxWidth().padding(10.dp)) { Pencil("Ganti banner", Modifier.align(Alignment.TopEnd), onBanner) }
                    }
                    if (busy != null) Text(busy, Modifier.align(Alignment.TopCenter).padding(12.dp).clip(CircleShape).background(Color(0xB3000000)).padding(horizontal = 12.dp, vertical = 5.dp), color = Color.White, fontSize = 12.sp)
                }
                Column(Modifier.padding(horizontal = 16.dp).padding(top = 6.dp, bottom = 16.dp), Arrangement.spacedBy(13.dp)) {
                    Identity(d.name.ifBlank { "Nama tampilan" }, d.username, d.verified, d.role, lv, mine = false)
                    Box(Modifier.fillMaxWidth().clip(PanelShape).background(d.skin.panel)) { StatCardBody(lv.lv, d.exp, d.skin.tint, d.streak, eq.nameplate, d.role) }
                }
            }
            eq.effect?.let { EffectLayer(it, Modifier.matchParentSize()) }
        }
    }
}

@Composable
private fun Pencil(label: String, modifier: Modifier, onClick: () -> Unit) = Box(modifier) { BannerButton(label, Modifier.size(32.dp), onClick) { Ic("pen", Color.White, 16.dp) } }

/** Kartu statistik saja, berlatar warna profil atau nameplate (lembar Dekorasi). */
@Composable
internal fun StatBar(d: PreviewData, eq: Equipped) {
    val lv = remember(d.exp, d.role) { Level.of(d.exp, d.role) }
    CompositionLocalProvider(LocalProfileSkin provides d.skin) {
        Box(Modifier.fillMaxWidth().clip(PanelShape).background(d.skin.mid)) { StatCardBody(lv.lv, d.exp, d.skin.tint, d.streak, eq.nameplate, d.role) }
    }
}
