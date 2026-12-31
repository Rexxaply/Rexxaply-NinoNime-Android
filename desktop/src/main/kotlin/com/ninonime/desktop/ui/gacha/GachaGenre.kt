package com.ninonime.desktop.ui.gacha

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.ninonime.app.data.source.GenreLogic
import com.ninonime.app.ui.common.GachaState
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.common.LinkText
import com.ninonime.desktop.ui.common.MenuSpot
import com.ninonime.desktop.ui.common.Pill
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive

/** Tombol genre di Gacha: "Semua genre" atau nama yang dipilih, dengan daftar pilihannya. */
@Composable
internal fun GachaGenre(state: GachaState<*>, title: String, enabled: Boolean, load: suspend () -> List<Pair<String, String>>) {
    var open by remember { mutableStateOf(false) }
    val src = remember { MutableInteractionSource() }; val shape = RoundedCornerShape(21.dp)
    val sel = state.genres; val on = sel.isNotEmpty()
    Box {
        Row(
            Modifier.height(42.dp).press(src, shape, enabled) { open = true }.background(if (on) Nn.Red.copy(alpha = .18f) else if (src.hovered() || open) Nn.S2 else Nn.S1).border(1.dp, if (on) Nn.Red.copy(alpha = .6f) else Nn.Line, shape).padding(horizontal = 16.dp),
            Arrangement.spacedBy(9.dp), Alignment.CenterVertically,
        ) {
            Ic("filter", size = 17.dp, tint = if (on) Nn.RedT else Nn.Mu)
            Text(if (on) sel.joinToString(" · ") { it.second } else "Semua genre", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = if (on) Nn.Tx else Nn.Soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (open) Popup(remember { MenuSpot() }, { open = false }, PopupProperties(focusable = true)) { Sheet(state, title, load) }
    }
}

/** Pilihan yang tidak ada di daftarnya (sumber sudah diganti) dilepas, supaya tidak memakan jatah tanpa terlihat. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Sheet(state: GachaState<*>, title: String, load: suspend () -> List<Pair<String, String>>) {
    var all by remember { mutableStateOf<List<Pair<String, String>>?>(null) }
    var fail by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(tick) {
        fail = false
        val l = try { load() } catch (e: CancellationException) { ensureActive(); emptyList() } catch (_: Exception) { emptyList() }
        if (l.isEmpty()) fail = true else { all = l; state.genres = state.genres.filter { it in l } }
    }
    val full = state.genres.size >= GenreLogic.MAX; val shape = RoundedCornerShape(18.dp)
    Column(Modifier.padding(vertical = 8.dp).widthIn(max = 470.dp).background(Nn.S2, shape).border(1.dp, Nn.Line, shape).padding(16.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Column {
                Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text("Maks. ${GenreLogic.MAX} genre (${state.genres.size}/${GenreLogic.MAX})", fontSize = 12.5.sp, color = if (full) Nn.Gold else Nn.Mu)
            }
            if (state.genres.isNotEmpty()) LinkText("Hapus") { state.genres = emptyList() }
        }
        val l = all
        if (l == null) Box(Modifier.fillMaxWidth().height(140.dp), Alignment.Center) {
            if (fail) LinkText("Genre belum bisa dimuat. Coba lagi", icon = "refresh") { tick++ } else CircularProgressIndicator(color = Nn.Red)
        } else FlowRow(Modifier.padding(top = 12.dp).heightIn(max = 290.dp).verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
            l.forEach { g -> val on = g in state.genres; Box(Modifier.alpha(if (full && !on) .4f else 1f)) { Pill(g.second, on, Nn.Red) { state.toggle(g) } } }
        }
    }
}
