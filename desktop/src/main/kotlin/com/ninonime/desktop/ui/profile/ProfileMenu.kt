package com.ninonime.desktop.ui.profile

import com.ninonime.desktop.ui.party.QrWindow
import com.ninonime.desktop.account.ProfileInfo
import com.ninonime.app.data.ProfileThemeMath
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.ninonime.app.data.ShareLink
import com.ninonime.desktop.account.Person
import com.ninonime.desktop.boot.Boot
import com.ninonime.desktop.nav.Navigator
import com.ninonime.desktop.nav.Route
import com.ninonime.desktop.nav.SettingPage
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.common.Toasts
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press
import kotlinx.coroutines.launch

/** Titik tiga di pojok banner: salin link profil, kartu QR, bandingkan rekap, dan ubah profil bila milik sendiri. */
@Composable
internal fun ProfileMenu(who: Person, p: ProfileInfo, nav: Navigator) {
    val clip = LocalClipboardManager.current
    var open by remember { mutableStateOf(false) }; var qr by remember { mutableStateOf(false) }
    Box {
        BannerIcon("dots", "Menu profil") { open = true }
        if (qr) QrWindow(who, tone(p.primary), tone(p.accent)) { qr = false }
        if (open) Popup(Alignment.TopEnd, IntOffset(0, with(LocalDensity.current) { 46.dp.roundToPx() }), { open = false }, PopupProperties(focusable = true)) {
            Column(Modifier.width(200.dp).background(Nn.S2, RoundedCornerShape(16.dp)).border(1.dp, Nn.Line, RoundedCornerShape(16.dp)).padding(6.dp)) {
                MenuLine("copy", "Share") {
                    open = false
                    Boot.scope.launch {
                        val code = who.uid.takeIf { it.isNotEmpty() }?.let { ShareLink.code(it) }
                        if (code != null) clip.setText(AnnotatedString(ShareLink.url(code)))
                        Toasts.show(if (code != null) "Link profil disalin." else "Link profil belum bisa dibuat. Coba lagi.")
                    }
                }
                if (who.uid.isNotEmpty()) MenuLine("grid", "Kartu QR") { open = false; qr = true }
                if (!who.mine && p.historyPublic && who.username.isNotBlank()) MenuLine("layers", "Bandingkan rekap") { open = false; nav.profile = null; nav.go(Route.Recap(who.username)) }
                if (who.mine) MenuLine("pen", "Edit Profile") { open = false; nav.profile = null; nav.go(Route.Settings(SettingPage.PROFILE)) }
            }
        }
    }
}

private fun tone(hex: String?) = ProfileThemeMath.parse(hex)?.let { Color(0xFF000000.toInt() or it) }

@Composable
private fun MenuLine(icon: String, text: String, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }; val shape = RoundedCornerShape(11.dp)
    Row(Modifier.fillMaxWidth().height(44.dp).press(src, shape, onClick = onClick).background(if (src.hovered()) Nn.Line else Nn.S2, shape).padding(horizontal = 13.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Ic(icon, size = 17.dp, tint = Nn.Soft)
        Text(text, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Nn.Tx, maxLines = 1)
    }
}

/** Tombol ikon di atas banner; gelap supaya terbaca di gambar apa pun. */
@Composable
internal fun BannerIcon(icon: String, label: String, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }; val shape = RoundedCornerShape(12.dp)
    val bg by animateColorAsState(if (src.hovered()) Color(0xCC0A0C12) else Color(0x8C0A0C12))
    Box(Modifier.size(38.dp).semantics { contentDescription = label }.press(src, shape, onClick = onClick).background(bg, shape), Alignment.Center) { Ic(icon, size = 19.dp, tint = Color.White) }
}
