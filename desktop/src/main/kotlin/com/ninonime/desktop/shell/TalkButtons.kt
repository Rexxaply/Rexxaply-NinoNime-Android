package com.ninonime.desktop.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Chat
import com.ninonime.app.data.Social
import com.ninonime.desktop.social.Talk
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.IconBtn
import com.ninonime.desktop.ui.notice.NoticePopup

/** Chat Publik dan lonceng di bilah atas, dengan angka yang belum dibaca. */
@Composable
internal fun TalkButtons() {
    Counted(if (Talk.chat) 0 else Chat.unread) { IconBtn("msg", if (Chat.unread > 0) "Chat Publik, ${Chat.unread} pesan belum dibaca" else "Chat Publik", tint = if (Talk.chat) Nn.Gold else Nn.Soft, size = 40.dp) { Talk.chat = !Talk.chat } }
    Counted(Social.unread) {
        IconBtn("bell", if (Social.unread > 0) "Notifikasi, ${Social.unread} belum dibaca" else "Notifikasi", tint = if (Talk.notices) Nn.Gold else Nn.Soft, size = 40.dp) { Talk.notices = !Talk.notices }
        if (Talk.notices) NoticePopup { Talk.notices = false }
    }
}

@Composable
private fun Counted(n: Int, button: @Composable () -> Unit) = Box {
    button()
    if (n > 0) Text(if (n > 99) "99+" else "$n", Modifier.align(Alignment.TopEnd).offset(2.dp, 1.dp).background(Nn.Red, CircleShape).padding(horizontal = 5.5.dp), Color.White, 10.5.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
}
