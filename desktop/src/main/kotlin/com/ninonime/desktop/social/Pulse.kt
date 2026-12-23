package com.ninonime.desktop.social

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.ninonime.app.data.ChatPresence
import com.ninonime.app.data.Social
import com.ninonime.app.data.Supa
import com.ninonime.desktop.platform.WindowControl
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Angka belum dibaca dan tanda sedang online, hanya selama jendelanya terbuka. */
@Composable
internal fun SocialPulse() {
    LaunchedEffect(Supa.session?.userId, WindowControl.visible) {
        if (!WindowControl.visible) return@LaunchedEffect
        launch { ChatPresence.session() }
        while (true) { Social.refreshUnread(); delay(60_000) }
    }
}
