package com.ninonime.app.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.BuildConfig
import com.ninonime.app.data.Account
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.Level
import com.ninonime.app.data.Library
import com.ninonime.app.data.NameLooks
import com.ninonime.app.data.SavedItem
import com.ninonime.app.data.Social
import com.ninonime.app.data.WatchHistory
import com.ninonime.app.ui.common.NameText
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/** Kartu profil: foto Ninokuu, nama + lencana DEV/MOD/terverifikasi, rank, sisa EXP, dan bilah progres. Diketuk → halaman Level & Rank. */
@Composable
fun ProfileCard(onOpen: () -> Unit) {
    androidx.compose.runtime.LaunchedEffect(Unit) { runCatching { Account.refreshProfile() } }
    val p = Account.profile
    val role = p?.role.orEmpty()
    val lv = Level.of(p?.exp ?: 0, role)
    val prog = Level.progress(p?.exp ?: 0, role)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Nn.S1).clickable(onClick = onOpen).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        LevelAvatar(p, lv.color, lv.lv, 56.dp, Account.displayName)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MaterialTheme.typography.titleMedium.let { NameText(Account.displayName, NameLooks.mine, it.fontSize.value, Nn.Tx, Modifier.weight(1f, fill = false), it.fontWeight ?: FontWeight.Bold, it) }
                when (role) {
                    "developer" -> Badge("DEV", Nn.Gold)
                    "moderator" -> Badge("MOD", Color(0xFF6FC3F2))
                }
                if (p?.verified == true) VerifiedBadge(17.dp)
            }
            Text(
                listOfNotNull(Account.username?.let { "@$it" }, com.ninonime.app.data.Supa.session?.email).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, maxLines = 1,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RankPill(lv.rank, lv.color, Modifier.weight(1f, fill = false), animate = true, lv = lv.lv)
                Text("Lv ${lv.lv}", style = MaterialTheme.typography.bodySmall, maxLines = 1, softWrap = false)
            }
            if (prog != null) Text("${prog.second - prog.first} EXP lagi", style = MaterialTheme.typography.bodySmall, maxLines = 1)
            Box(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(Nn.S2)) {
                Box(Modifier.fillMaxWidth(if (prog == null) 1f else (prog.first.toFloat() / prog.second).coerceIn(.02f, 1f)).height(5.dp).clip(CircleShape).background(lv.color))
            }
        }
        Icon(NnIcons.get("chev", 2f), null, tint = Nn.Mu, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun Badge(t: String, c: Color) = Text(
    t, fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold, color = c, letterSpacing = .6.sp,
    modifier = Modifier.clip(RoundedCornerShape(5.dp)).border(1.dp, c.copy(alpha = .6f), RoundedCornerShape(5.dp)).padding(horizontal = 5.dp, vertical = 1.dp),
)
