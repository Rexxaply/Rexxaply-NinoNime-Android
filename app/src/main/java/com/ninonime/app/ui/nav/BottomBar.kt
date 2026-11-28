package com.ninonime.app.ui.nav

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.ui.theme.Jakarta
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons

/** Lima tab utama (sama urutan & ikon dengan versi web). */
enum class Tab(val route: String, val icon: String, val label: String) {
    Home("home", "home", "Beranda"),
    Jadwal("jadwal", "cal", "Jadwal"),
    Cari("cari", "search", "Cari"),
    Favorit("favorit", "heart", "Favorit"),
    Akun("akun", "user", "Akun"),
}

/**
 * Bilah bawah melayang bergaya kaca: kapsul membulat, penanda tab aktif meluncur dengan pegas
 * (seperti .nav-ind di versi web), ikon & label tab aktif berwarna merah muda.
 */
@Composable
fun BottomBar(current: Tab?, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        BoxWithConstraints(
            Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .height(68.dp)
                .shadow(24.dp, RoundedCornerShape(34.dp), ambientColor = Color.Black, spotColor = Color.Black)
                .clip(RoundedCornerShape(34.dp))
                .background(Color(0xF0161C2A))
                .border(1.dp, Color.White.copy(alpha = .13f), RoundedCornerShape(34.dp))
                .padding(6.dp),
        ) {
            val tabs = Tab.entries
            val tw = maxWidth / tabs.size
            val idx = tabs.indexOf(current).coerceAtLeast(0)
            val x by animateDpAsState(tw * idx, spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow), label = "ind")
            if (current != null) {
                Box(
                    Modifier
                        .offset(x = x)
                        .width(tw)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color(0x29E0242B))
                        .border(1.dp, Color.White.copy(alpha = .10f), RoundedCornerShape(24.dp)),
                )
            }
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceEvenly) {
                for (t in tabs) {
                    val on = t == current
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .selectable(
                                selected = on, role = Role.Tab,
                                interactionSource = remember { MutableInteractionSource() }, indication = null,
                                onClick = { onSelect(t) },
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        val c = if (on) Nn.RedT else Color(0xFFC2C9D6)
                        Icon(NnIcons.get(t.icon), contentDescription = null, tint = c, modifier = Modifier.size(22.dp))
                        Text(
                            t.label, color = c, fontFamily = Jakarta, fontSize = 11.sp,
                            fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier.padding(top = 3.dp), maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
