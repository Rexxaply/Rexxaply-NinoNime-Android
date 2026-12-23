package com.ninonime.app.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.PublicProfile
import com.ninonime.app.ui.screens.ProfileMusicCard
import com.ninonime.app.ui.screens.StatCardBody
import com.ninonime.app.ui.screens.daysSince
import com.ninonime.app.ui.screens.joinDateText

/** Level, EXP, dan streak; berlatar nameplate bila dipasang. */
@Composable
internal fun StatPanel(d: ProfileData, me: PublicProfile) {
    val k = LocalProfileSkin.current
    Box(Modifier.fillMaxWidth().clip(PanelShape).background(k.panel)) { StatCardBody(d.level.lv, me.exp, k.tint, d.streak, d.equipped.nameplate, me.role) }
}

/** Isi tab Profil. [last] = kartu Terakhir ditonton (di layar lebar sudah ada di daftar sebelahnya). */
@Composable
internal fun About(d: ProfileData, me: PublicProfile, last: Boolean = true) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp)) {
    val k = LocalProfileSkin.current
    if (last) me.last?.let { Panel("Terakhir ditonton") { WatchLine(it) } }
    StatPanel(d, me)
    me.song?.let { ProfileMusicCard(it) }
    if (me.bio.isNotBlank()) Entry("Bio") { Text(me.bio, color = k.text, fontSize = 14.5.sp, lineHeight = 21.sp) }
    daysSince(me.joined)?.let { n ->
        Entry("Gabung sejak") {
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) { Ic("cal", k.soft, 17.dp); Text("${joinDateText(n)} · $n hari", color = k.text, fontSize = 14.5.sp) }
        }
    }
}
