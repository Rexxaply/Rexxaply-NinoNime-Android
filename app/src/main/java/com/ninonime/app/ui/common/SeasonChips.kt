package com.ninonime.app.ui.common

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.SeasonGroup
import com.ninonime.app.data.SeasonLogic
import com.ninonime.app.ui.theme.Nn

/**
 * Baris chip Season (Season 1, Season 2, …) untuk judul DRAMA bersesi, digulir mendatar. Dipakai di halaman Detail dan daftar episode pemutar.
 * Tidak digambar bila hanya satu kelompok ([SeasonLogic.isFlat]), jadi daftar lurus Anime/Donghua dan series satu season tidak berubah.
 */
@Composable
fun SeasonChips(groups: List<SeasonGroup>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    if (SeasonLogic.isFlat(groups)) return
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (g in groups) {
            val on = g.season == selected
            Text(
                SeasonLogic.chipLabel(g.season), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false,
                color = if (on) Color.White else Nn.Mu,
                modifier = Modifier.clip(CircleShape).background(if (on) Nn.Red else Nn.S1).border(BorderStroke(1.dp, if (on) Nn.Red else Nn.Line), CircleShape)
                    .clickable { onSelect(g.season) }.padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}
