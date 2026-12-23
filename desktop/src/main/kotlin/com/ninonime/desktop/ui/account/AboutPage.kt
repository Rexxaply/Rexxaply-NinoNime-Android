package com.ninonime.desktop.ui.account

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.desktop.komik.Comics
import com.ninonime.desktop.theme.Art
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.SettingGroup
import com.ninonime.desktop.ui.common.SettingRow
import com.ninonime.desktop.ui.common.SettingsPage

@Composable
internal fun AboutPage() = SettingsPage("Tentang aplikasi") {
    Column(Modifier.fillMaxWidth().background(Nn.S1, RoundedCornerShape(24.dp)).padding(28.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(Art.logo, "NinoNime", Modifier.height(40.dp), filterQuality = FilterQuality.High)
            Box(Modifier.width(1.dp).height(28.dp).background(Nn.Line))
            Image(Art.comicsWord, "Ninokuu", Modifier.height(38.dp), filterQuality = FilterQuality.High)
        }
        Text("Nonton anime, donghua, drama, dan film, serta baca manga, manhwa, dan manhua dalam satu aplikasi.", fontSize = 14.5.sp, lineHeight = 22.sp, color = Nn.Soft, textAlign = TextAlign.Center)
    }
    VersionCard()
    SettingGroup {
        SettingRow("layers", "Sumber Ninokuu", Comics.sources.joinToString(", ") { it.name })
        SettingRow("doc", "Catatan", "NinoNime dan Ninokuu tidak menyimpan video maupun komik. Hak cipta tiap karya milik pembuat dan penerbitnya.")
    }
    Text("Dibuat oleh Rexxa, 2026", fontSize = 13.sp, color = Nn.Mu)
}
