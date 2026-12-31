package com.ninonime.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.ui.theme.Nn

private val PickRed = Color(0xFFE11D48)

/** Lembar pilih genre, paling banyak [max]. [all] = pasangan id dan nama; null = masih dimuat. [note] = pesan bila daftarnya gagal dimuat (ketuk = [onRetry]). */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun GenreSheet(
    title: String, all: List<Pair<String, String>>?, selected: List<String>, max: Int, onToggle: (String) -> Unit, onClear: () -> Unit, onClose: () -> Unit,
    note: String? = null, onRetry: () -> Unit = {},
) {
    ModalBottomSheet(
        onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF1A1D29), scrimColor = Color(0x9E03050A), shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { Box(Modifier.padding(top = 12.dp, bottom = 6.dp).size(width = 44.dp, height = 5.dp).clip(CircleShape).background(Color(0xFF3A3F52))) },
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 18.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                Text("Maks. $max genre (${selected.size}/$max)", fontSize = 12.5.sp, color = if (selected.size >= max) Nn.Gold else Nn.Mu)
            }
            if (all == null) Box(Modifier.fillMaxWidth().padding(top = 14.dp).height(300.dp), contentAlignment = Alignment.Center) {
                if (note == null) CircularProgressIndicator(color = PickRed)
                else Text("$note Ketuk untuk coba lagi.", color = Nn.Mu, fontSize = 13.5.sp, textAlign = TextAlign.Center, modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onRetry).padding(16.dp))
            } else FlowRow(
                Modifier.padding(top = 14.dp).height(300.dp).verticalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                all.forEach { (id, name) ->
                    val on = id in selected
                    val blocked = !on && selected.size >= max
                    Text(
                        name, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
                        color = if (blocked) Color(0xFF6B7186) else Color.White,
                        modifier = Modifier.clip(CircleShape).background(if (on) PickRed else Color(0xFF2A2E3D))
                            .then(if (blocked) Modifier else Modifier.clickable { onToggle(id) }).semantics { this.selected = on }
                            .padding(horizontal = 18.dp, vertical = 11.dp),
                    )
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier.weight(1f).height(52.dp).clip(CircleShape).background(Color(0xFF2A2E3D)).clickable(onClick = onClear), contentAlignment = Alignment.Center,
                ) { Text("Hapus", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Color.White) }
                Box(
                    Modifier.weight(1f).height(52.dp).clip(CircleShape).background(PickRed).clickable(onClick = onClose), contentAlignment = Alignment.Center,
                ) { Text("Selesai", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Color.White) }
            }
        }
    }
}
