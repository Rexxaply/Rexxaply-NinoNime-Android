package com.ninonime.desktop.ui.notice

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.ninonime.app.data.Notif
import com.ninonime.app.data.NotifLink
import com.ninonime.app.data.NotifLogic
import com.ninonime.app.data.NotifOpen
import com.ninonime.app.data.NotifTap
import com.ninonime.app.data.Social
import com.ninonime.desktop.boot.Boot
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.Navigator
import com.ninonime.desktop.social.Talk
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.common.IconBtn
import com.ninonime.desktop.ui.common.LinkText
import com.ninonime.desktop.ui.common.Toasts
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press
import com.ninonime.desktop.ui.talk.ago
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Kotak notifikasi di bawah lonceng; membukanya menandai semuanya sudah dibaca, sama dengan di HP. */
@Composable
internal fun NoticePopup(onClose: () -> Unit) {
    val nav = LocalNavigator.current; val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<List<Notif>?>(null) }; var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        try { val l = Social.notifs(); list = l; if (l.any { !it.read }) Social.markAllRead() } catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.message ?: "Notifikasi belum bisa dimuat." }
    }
    fun drop(n: Notif?) { list = if (n == null) emptyList() else list?.filter { it.id != n.id }; scope.launch { runCatching { Social.deleteNotif(n?.id) }.onFailure { Toasts.show("Notifikasi belum terhapus.") } } }
    val m = LocalMetrics.current
    Popup(UnderBell, onClose, PopupProperties(focusable = true)) {
        NoticeList(list, error, minOf(380f, m.width - 20f), (m.height * .72f).coerceAtMost(560f), ::drop) { n -> onClose(); follow(n, nav) }
    }
}

/** Rata kanan dengan loncengnya, tetapi tidak pernah keluar dari jendela. */
private object UnderBell : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) =
        IntOffset((anchorBounds.right - popupContentSize.width).coerceAtMost(windowSize.width - popupContentSize.width - 10).coerceAtLeast(10), anchorBounds.bottom + 6)
}

/** Membuka yang diberitakan: pesan chatnya, halaman Info, atau halaman komiknya. Kotaknya sudah tertutup, jadi tidak memakai scope-nya. */
private fun follow(n: Notif, nav: Navigator) {
    if (NotifLogic.tap(n) == NotifTap.CHAT) return Talk.jump(n.refId)
    Boot.scope.launch(Dispatchers.Main) {
        when (val link = NotifLogic.link(n)) {
            is NotifLink.Title -> NotifOpen.title(link)?.let(nav::open)
            is NotifLink.Comic -> NotifOpen.comic(link.ask)?.let { (src, id) -> nav.comic(src, id, n.title, n.cover) } ?: Toasts.show("Komiknya belum ketemu. Buka lewat Koleksi, ya.")
            null -> if (n.fromNinokuu) { if (nav.inComics) Toasts.show(n.body.ifEmpty { n.title }) else nav.swap() }
        }
    }
}

@Composable
internal fun NoticeList(list: List<Notif>?, error: String?, width: Float, height: Float, onDrop: (Notif?) -> Unit, onOpen: (Notif) -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(Modifier.width(width.dp).background(Nn.S1, shape).border(1.dp, Nn.Line, shape).padding(8.dp), Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 4.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text("Notifikasi", fontSize = 17.sp, fontWeight = FontWeight.Bold)
            if (!list.isNullOrEmpty()) LinkText("Hapus semua") { onDrop(null) }
        }
        if (list.isNullOrEmpty()) Text(
            error ?: if (list == null) "Memuat…" else "Belum ada notifikasi. Balasan, sebutan namamu, dan episode baru muncul di sini selama dua minggu.",
            Modifier.padding(start = 10.dp, end = 10.dp, bottom = 14.dp), fontSize = 13.5.sp, lineHeight = 20.sp, color = if (error != null) Nn.RedT else Nn.Mu,
        ) else LazyColumn(Modifier.fillMaxWidth().heightIn(max = height.dp)) { items(list, { it.id }) { n -> Line(n, { onDrop(n) }) { onOpen(n) } } }
    }
}

@Composable
private fun Line(n: Notif, onDrop: () -> Unit, onOpen: () -> Unit) {
    val src = remember { MutableInteractionSource() }; val over = src.hovered()
    Row(Modifier.fillMaxWidth().press(src, RoundedCornerShape(14.dp), onClick = onOpen).background(if (over) Nn.S2 else Nn.S1).padding(9.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Box(Modifier.size(42.dp, 58.dp).clip(RoundedCornerShape(9.dp)).background(Nn.Gold.copy(alpha = .12f)), Alignment.Center) {
            if (n.cover.isNotEmpty() && n.kind != "chat" && n.kind != "topup") Cover(n.cover, null, 42f, Modifier.fillMaxSize())
            else Ic(if (n.kind == "topup") "star" else if (n.fromNinokuu) "book" else "msg", size = 20.dp, tint = Nn.Gold)
        }
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!n.read) Box(Modifier.size(7.dp).background(Nn.Red, CircleShape))
                Text(n.title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (n.read) Nn.Soft else Nn.Tx, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(n.body, fontSize = 13.sp, lineHeight = 18.sp, color = Nn.Mu, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(if (n.fromNinokuu) "Ninokuu" else null, ago(n.at).ifEmpty { null }).joinToString(", "), fontSize = 12.sp, color = Nn.Mu.copy(alpha = .8f))
        }
        if (over) IconBtn("trash", "Hapus notifikasi", tint = Nn.Mu, size = 36.dp, onClick = onDrop)
    }
}
