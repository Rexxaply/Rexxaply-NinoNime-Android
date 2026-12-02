package com.ninonime.app.ui.nav

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Supa
import com.ninonime.app.ui.theme.Jakarta
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons

/** Letak bilah navigasi. AUTO = bawah di HP, samping kanan di layar lebar (tablet / miring). */
enum class NavPos(val key: String, val label: String) {
    AUTO("auto", "Otomatis"), BOTTOM("bottom", "Bawah"), RIGHT("right", "Kanan"), LEFT("left", "Kiri");
}

/** Pilihan letak bilah, disimpan di HP (SharedPreferences) dan langsung berlaku. */
object NavPrefs {
    var pos by mutableStateOf(NavPos.entries.firstOrNull { it.key == Supa.prefs().getString("nav_pos", "auto") } ?: NavPos.AUTO)
        private set
    fun set(p: NavPos) { pos = p; Supa.prefs().edit().putString("nav_pos", p.key).apply() }

    /** HP (bukan tablet) selalu bilah bawah dan tidak punya pilihan. null = bilah bawah; selain itu rel samping di sisi tersebut. */
    fun side(widthDp: Int, heightDp: Int, tablet: Boolean): NavPos? = if (!tablet) null else when (pos) {
        NavPos.BOTTOM -> null
        NavPos.RIGHT, NavPos.LEFT -> pos
        // otomatis hanya untuk layar benar-benar lebar DAN cukup tinggi (tablet miring, lipat terbuka); HP miring (tinggi ±360dp) tetap bilah bawah
        NavPos.AUTO -> if (widthDp >= 840 && heightDp >= 480) NavPos.RIGHT else null
    }
}

/** Tablet = lebar terkecil layar >= 600dp (tidak berubah saat diputar). */
@androidx.compose.runtime.Composable
fun isTablet() = androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp >= 600

val RAIL_WIDTH: Dp = 84.dp

/** Rel navigasi vertikal untuk layar lebar; kaca transparan yang sama dengan bilah bawah (blur latar + tint, tab aktif merah). */
@Composable
fun SideRail(current: Tab?, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier, backdrop: androidx.compose.ui.graphics.layer.GraphicsLayer? = null, origin: androidx.compose.ui.geometry.Offset = androidx.compose.ui.geometry.Offset.Zero) {
    val shape = RoundedCornerShape(30.dp)
    var pos by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    val glass = android.os.Build.VERSION.SDK_INT >= 31
    Box(
        modifier.width(RAIL_WIDTH - 20.dp)
            .shadow(24.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(shape)
            .onGloballyPositioned { pos = it.positionInRoot() }
            .background(if (glass) Color.Transparent else Color(0xEB161C2A))
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = .30f), Color.White.copy(alpha = .08f))), shape),
    ) {
        if (glass && backdrop != null) {
            val blurPx = with(LocalDensity.current) { 12.dp.toPx() }
            val fx = remember(blurPx) { glassEffect(blurPx) }
            Box(Modifier.matchParentSize().graphicsLayer { renderEffect = fx }.drawBehind { translate(-(pos.x - origin.x), -(pos.y - origin.y)) { drawLayer(backdrop) } })
            Box(Modifier.matchParentSize().background(Color(0x80161C2A)))
        }
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color.White.copy(alpha = .10f), 0.5f to Color.Transparent)))
        Column(
            Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            for (t in Tab.entries) {
                val on = t == current
                val c = if (on) Nn.RedT else Color(0xFFC2C9D6)
                Column(
                    Modifier.fillMaxWidth().height(60.dp).clip(RoundedCornerShape(20.dp))
                        .background(if (on) Color(0x29E0242B) else Color.Transparent)
                        .selectable(selected = on, role = Role.Tab, interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = { onSelect(t) }),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    Icon(NnIcons.get(t.icon), null, tint = c, modifier = Modifier.size(22.dp))
                    Text(t.label, color = c, fontFamily = Jakarta, fontSize = 10.5.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1, modifier = Modifier.padding(top = 3.dp))
                }
            }
        }
    }
}
