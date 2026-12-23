package com.ninonime.app.ui.screens.profile

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.R
import com.ninonime.app.data.Equipped
import com.ninonime.app.data.LevelInfo
import com.ninonime.app.data.PublicProfile
import com.ninonime.app.ui.screens.JoinCard
import com.ninonime.app.ui.screens.ProfileMusicCardStatic
import com.ninonime.app.ui.screens.StatCardBody

/** Kartu profil yang direkam jadi gambar: susunan dan warnanya sama dengan halamannya, tetapi semuanya diam. [still] = satu bingkai dari video banner. */
@Composable
internal fun ShareCard(me: PublicProfile, frame: String, lv: LevelInfo, streak: Int?, days: Long?, still: ImageBitmap?, eq: Equipped) {
    val k = LocalProfileSkin.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(k.page)) {
        Box {
            BannerFace(me.banner, "", 160.dp, { m -> Face(me.name, me.avatar, frame, me.exp, me.role, eq, m, animated = false) }, under = {
                if (me.banner.isBlank() && still != null) Image(still, null, Modifier.fillMaxWidth().height(160.dp), contentScale = ContentScale.Crop)
            })
        }
        Column(Modifier.padding(horizontal = 18.dp).padding(top = 8.dp, bottom = 18.dp), Arrangement.spacedBy(13.dp), Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth()) { Identity(me.name, me.username, me.verified, me.role, lv, mine = false, animated = false) }
            Box(Modifier.fillMaxWidth().clip(PanelShape).background(k.panel)) { StatCardBody(lv.lv, me.exp, k.tint, streak, eq.nameplate, me.role, animated = false) }
            me.song?.let { ProfileMusicCardStatic(it, days = days) } ?: days?.let { JoinCard(it) }
            // mengikuti pengaturan privasi riwayat
            if (me.historyPublic) me.last?.let { Panel("Terakhir ditonton") { WatchLine(it) } }
            if (me.bio.isNotBlank()) Text(me.bio, Modifier.fillMaxWidth(), color = k.text, fontSize = 14.sp, lineHeight = 20.sp, maxLines = 3)
            // logonya bertulisan putih, jadi di kartu terang diberi alas gelap
            Image(painterResource(R.drawable.logo), "NinoNime", Modifier.padding(top = 4.dp).then(if (k.light) Modifier.clip(CircleShape).background(Color(0xE60B1018)).padding(horizontal = 16.dp, vertical = 7.dp) else Modifier).height(30.dp))
        }
    }
}
