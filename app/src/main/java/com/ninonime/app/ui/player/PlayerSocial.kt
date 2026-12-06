package com.ninonime.app.ui.player

import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.Exp
import com.ninonime.app.ui.screens.CommentSection
import com.ninonime.app.ui.theme.NnDark
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.launch

/** Tombol like episode (+3 EXP sekali per episode). Jumlah like dari semua pengguna. */
@Composable
internal fun EpisodeLike(a: Anime, ep: Int, modifier: Modifier = Modifier) {
    if (a.category == ContentCategory.MATURE) return
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var liked by remember(a.id, ep) { mutableStateOf(false) }
    var count by remember(a.id, ep) { mutableIntStateOf(0) }
    var busy by remember(a.id, ep) { mutableStateOf(false) }
    LaunchedEffect(a.id, ep) { runCatching { Exp.likeState(a.id, ep) }.onSuccess { liked = it.liked; count = it.count } }
    val tint by animateColorAsState(if (liked) NnDark.Red else NnDark.Tx, label = "likeTint")
    val pop by animateFloatAsState(if (liked) 1f else .9f, spring(dampingRatio = .35f, stiffness = Spring.StiffnessMedium), label = "likePop")
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier.clip(shape).background(if (liked) NnDark.Red.copy(alpha = .14f) else NnDark.S1).border(1.dp, if (liked) NnDark.Red.copy(alpha = .5f) else NnDark.Line, shape)
            .clickable(enabled = !busy) {
                val on = !liked
                liked = on; count = (count + if (on) 1 else -1).coerceAtLeast(0); busy = true
                scope.launch {
                    runCatching { Exp.like(a, ep, on) }
                        .onSuccess { liked = it.liked; count = it.count; if (it.gained > 0) com.ninonime.app.ui.common.NnToast.show("Like episode · +${it.gained} EXP") }
                        .onFailure { liked = !on; count = (count + if (on) -1 else 1).coerceAtLeast(0); com.ninonime.app.ui.common.NnToast.show(it.message ?: "Like gagal.") }
                    busy = false
                }
            }
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Icon(NnIcons.get("heart", if (liked) 2.8f else 2f), if (liked) "Batal like" else "Like episode", tint = tint,
            modifier = Modifier.size(17.dp).graphicsLayer { scaleX = pop; scaleY = pop })
        Text(if (count > 0) "$count" else "Like", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = NnDark.Tx)
    }
}

/** Tab di halaman pemutar: Episode / Komentar. */
@Composable
internal fun PlayerTabs(tab: Int, onTab: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(NnDark.S1).border(1.dp, NnDark.Line, RoundedCornerShape(14.dp)).padding(3.dp)) {
        listOf("Episode (${PlayerHost.total})", "Komentar").forEachIndexed { i, t ->
            val on = tab == i
            val bg by animateColorAsState(if (on) NnDark.Red else Color.Transparent, label = "ptab")
            Text(
                t, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (on) Color.White else NnDark.Mu, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(bg).clickable { onTab(i) }.padding(vertical = 8.dp),
            )
        }
    }
}

/** Komentar di pemutar: ruang yang SAMA dengan Info anime, tetapi dikunci hanya ke episode yang sedang diputar (tanpa pindah ke anime / episode lain). */
@Composable
internal fun PlayerComments(a: Anime, modifier: Modifier, flat: Boolean = false) {
    if (a.category == ContentCategory.MATURE) {
        Text("Komentar tidak tersedia untuk konten 18+.", fontSize = 13.sp, color = NnDark.Mu, modifier = modifier.padding(top = 12.dp)); return
    }
    Column(if (flat) modifier else modifier.imePadding().verticalScroll(rememberScrollState())) {
        key(a.id, PlayerHost.episode) { CommentSection(a, PlayerHost.total, Modifier.padding(top = 4.dp), startRoom = PlayerHost.episode, lockRoom = true, roomCodes = PlayerHost.codes) }
        Spacer(Modifier.height(28.dp))
    }
}
