package com.ninonime.desktop.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.app.data.Level
import com.ninonime.app.data.Supa
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Cover

@Composable
fun ProfileCard() = Row(Modifier.fillMaxWidth().background(Nn.S1, RoundedCornerShape(20.dp)).padding(18.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
    val p = Account.profile
    val name = Account.displayName
    Box(Modifier.size(64.dp).clip(CircleShape).background(Nn.S2), contentAlignment = Alignment.Center) {
        val url = p?.avatar?.takeIf { it.isNotBlank() }?.let { Supa.publicUrl("avatars", it) }.orEmpty()
        if (url.isEmpty()) Text(name.take(1).uppercase(), fontSize = 24.sp, fontWeight = FontWeight.Bold) else Cover(url, null, 64f, Modifier.fillMaxSize())
    }
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(name, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Account.username?.takeIf { it.isNotBlank() }?.let { Text("@$it", fontSize = 13.5.sp, color = Nn.Mu) }
        if (p != null) { val lv = Level.of(p.exp, p.role.orEmpty()); Text("Level ${lv.lv}, ${lv.rank}", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = lv.color) }
    }
}
