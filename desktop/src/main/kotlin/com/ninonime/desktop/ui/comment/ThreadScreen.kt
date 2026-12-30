package com.ninonime.desktop.ui.comment

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Comment
import com.ninonime.app.data.Discussion
import com.ninonime.app.data.Social
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.social.CommentRoom
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.GhostButton
import com.ninonime.desktop.ui.common.Notice
import com.ninonime.desktop.ui.common.SettingsPage

/** Satu diskusi dengan semua balasannya. */
@Composable
internal fun ThreadScreen(id: Long) {
    val nav = LocalNavigator.current
    var d by remember(id) { mutableStateOf(Social.cached(id)) }; var gone by remember(id) { mutableStateOf(false) }
    var error by remember(id) { mutableStateOf<String?>(null) }; var kick by remember(id) { mutableIntStateOf(0) }
    LaunchedEffect(id, kick) {
        error = null
        runCatching { Social.discussion(id) }.onSuccess { if (it == null) gone = true else d = it }.onFailure { if (d == null) error = it.message ?: "Diskusi belum bisa dimuat." }
    }
    val now = d
    when {
        gone -> SettingsPage("Diskusi") { Notice("Diskusi ini sudah dihapus", "Mungkin penulisnya menghapusnya.", icon = "msg", action = "Kembali") { nav.back() } }
        now == null -> SettingsPage("Diskusi") { if (error != null) Notice("Diskusi belum bisa dimuat", error.orEmpty(), icon = "refresh", action = "Coba lagi") { kick++ } else Text("Memuat diskusi…", fontSize = 14.5.sp, color = Nn.Mu) }
        else -> {
            val r = remember(id) { CommentRoom(now.anime, now.episode).also { it.seed(now.c) } }
            LaunchedEffect(r) { r.openThread(id) }
            LaunchedEffect(r, r.items) { if (r.items?.isEmpty() == true) nav.back() }        // diskusinya sendiri yang dihapus
            ThreadContent(now, r) { nav.open(now.anime) }
        }
    }
}

@Composable
internal fun ThreadContent(d: Discussion, r: CommentRoom, onAnime: () -> Unit) = SettingsPage("Diskusi", width = 820) {
    val c: Comment = r.items?.firstOrNull() ?: d.c
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.weight(1f)) { AboutLine(d) }; GhostButton("Buka info", icon = "info", onClick = onAnime) }
    Column(Modifier.padding(top = 6.dp), Arrangement.spacedBy(20.dp)) {
        CommentThread(r, c)
        CommentField("Balas diskusi ini", onSticker = { s -> r.post("", null, c, s) }) { t, p -> r.post(t, p, c) }
    }
}
