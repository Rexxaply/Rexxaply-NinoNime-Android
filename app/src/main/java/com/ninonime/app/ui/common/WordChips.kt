package com.ninonime.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.ui.theme.Nn

/** Pilihan kata kunci di atas halaman pencarian yang dibuka dari Info anime atau halaman komik. */
@Composable
fun WordChips(words: List<String>, now: String, onPick: (String) -> Unit) {
    if (words.size < 2) return
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp), Arrangement.spacedBy(8.dp)) {
        words.forEach { w ->
            val on = now.trim() == w
            Text(
                w, color = if (on) Nn.Tx else Nn.Mu, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                modifier = Modifier.clip(CircleShape).background(if (on) Nn.S2 else Nn.S1).border(1.dp, if (on) Nn.Gold.copy(alpha = .5f) else Nn.Line, CircleShape).clickable { onPick(w) }.padding(horizontal = 13.dp, vertical = 8.dp),
            )
        }
    }
}
