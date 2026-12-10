package com.ninonime.app.ui.nav

import android.os.Build
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Supa
import com.ninonime.app.ui.theme.Jakarta
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlin.math.roundToInt

/** Letak bilah navigasi. Bawah = bawaan di semua layar; Kanan / Kiri hanya bisa dipilih di tablet. */
enum class NavPos(val key: String, val label: String) {
    BOTTOM("bottom", "Bawah"), RIGHT("right", "Kanan"), LEFT("left", "Kiri");
}

/** Pilihan letak bilah, disimpan di HP (SharedPreferences) dan langsung berlaku. Nilai lama "auto" dibaca sebagai Bawah. */
object NavPrefs {
    var pos by mutableStateOf(NavPos.entries.firstOrNull { it.key == Supa.prefs().getString("nav_pos", "bottom") } ?: NavPos.BOTTOM)
        private set
    fun set(p: NavPos) { pos = p; Supa.prefs().edit().putString("nav_pos", p.key).apply() }

    /** null = bilah bawah; selain itu rel samping di sisi tersebut. HP (bukan tablet) selalu bilah bawah. */
    fun side(tablet: Boolean): NavPos? = if (!tablet || pos == NavPos.BOTTOM) null else pos
}

/** Tablet = lebar terkecil layar >= 600dp (tidak berubah saat diputar). */
@Composable
fun isTablet() = LocalConfiguration.current.smallestScreenWidthDp >= 600

private val TAB_H = 62.dp
private val RAIL_W = 68.dp

/**
 * Rel navigasi samping (kanan/kiri) dengan mekanisme yang sama persis dengan [BottomBar], hanya diputar tegak:
 * kaca cair melayang di atas isi, penanda tab aktif meluncur dengan pegas, [collapsed] = mengecil jadi 1 tombol bulat berisi ikon tab
 * aktif (tab lain memudar & mengecil; ketuk → [onExpand]), dan [hide] = meluncur keluar ke tepi layar (halaman dalam).
 */
@Composable
fun SideRail(
    current: Tab?, onSelect: (Tab) -> Unit, left: Boolean, modifier: Modifier = Modifier,
    collapsed: Boolean = false, onExpand: () -> Unit = {}, backdrop: GraphicsLayer? = null, origin: Offset = Offset.Zero,
    hide: Float = 0f, tabs: List<Tab> = Tab.WATCH,
) {
    val readMode = tabs === Tab.READ
    val p by animateFloatAsState(if (collapsed) 1f else 0f, tween(500, easing = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)), label = "railMin")
    val full = TAB_H * tabs.size + 12.dp
    Box(
        modifier
            // meluncur keluar lewat penempatan layout (bukan graphicsLayer) supaya posisi kaca ikut benar, sama seperti BottomBar
            .layout { m, c ->
                val pl = m.measure(c)
                layout(pl.width, pl.height) { pl.placeRelative(((if (left) -1f else 1f) * hide * pl.width * 1.15f).roundToInt(), 0) }
            }
            .systemBarsPadding()
            .padding(horizontal = 14.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        val shape = RoundedCornerShape(OUTER_R)
        var pos by remember { mutableStateOf(Offset.Zero) }
        val glass = Build.VERSION.SDK_INT >= 31
        Box(
            Modifier
                .width(RAIL_W)
                .height(lerp(full, RAIL_W, p))
                .shadow(24.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
                .clip(shape)
                .onGloballyPositioned { pos = it.positionInRoot() }
                .background(if (glass) Color.Transparent else Color(0xEB161C2A))
                .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = .30f), Color.White.copy(alpha = .08f))), shape),
            contentAlignment = Alignment.Center,
        ) {
            if (glass && backdrop != null) {
                val blurPx = with(LocalDensity.current) { 12.dp.toPx() }
                val fx = remember(blurPx) { glassEffect(blurPx) }
                Box(
                    Modifier.matchParentSize().graphicsLayer { renderEffect = fx }
                        .drawBehind { translate(-(pos.x - origin.x), -(pos.y - origin.y)) { drawLayer(backdrop) } },
                )
                Box(Modifier.matchParentSize().background(Color(0x80161C2A)))
            }
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color.White.copy(alpha = .10f), 0.5f to Color.Transparent)))
            // isi rel selalu ditata setinggi penuh dan di-klip oleh kapsul yang memendek (tata letak tab tidak berubah)
            Box(Modifier.requiredHeight(full).fillMaxWidth().padding(6.dp)) {
                val d = LocalDensity.current
                val thPx = with(d) { TAB_H.toPx() }
                val innerPx = thPx * tabs.size
                val idx = tabs.indexOf(current).coerceAtLeast(0)
                val y by animateDpAsState(TAB_H * idx, spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow), label = "railInd")
                if (current != null) Box(
                    Modifier.offset(y = y).height(TAB_H).fillMaxWidth()
                        .graphicsLayer { alpha = (1f - p * 5f).coerceAtLeast(0f) }
                        .clip(RoundedCornerShape(INNER_R)).background(Color(0x29E0242B))
                        .border(1.dp, Color.White.copy(alpha = .10f), RoundedCornerShape(INNER_R)),
                )
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceEvenly) {
                    for ((i, t) in tabs.withIndex()) {
                        val on = t == current
                        Column(
                            Modifier.weight(1f).fillMaxWidth()
                                .graphicsLayer {
                                    if (on) translationY = p * (innerPx / 2f - (i + 0.5f) * thPx)      // tab aktif bergeser ke tengah kapsul
                                    else { alpha = (1f - p * 3f).coerceAtLeast(0f); val k = 1f - 0.4f * p; scaleX = k; scaleY = k }
                                }
                                .selectable(
                                    selected = on, role = Role.Tab,
                                    interactionSource = remember { MutableInteractionSource() }, indication = null,
                                    onClick = { onSelect(t) },
                                ),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                        ) {
                            val c = if (on) Nn.RedT else Color(0xFFC2C9D6)
                            Icon(
                                NnIcons.get(if (readMode && t == Tab.Akun) "dots" else t.icon), contentDescription = null, tint = c,
                                modifier = Modifier.size(22.dp).graphicsLayer {
                                    if (on) { translationY = 8.dp.toPx() * p; val k = 1f + 0.08f * p; scaleX = k; scaleY = k }
                                },
                            )
                            Text(
                                if (readMode && t == Tab.Akun) "Lainnya" else t.label, color = c, fontFamily = Jakarta, fontSize = 10.5.sp,
                                fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1,
                                modifier = Modifier.padding(top = 3.dp).graphicsLayer { if (on) alpha = (1f - p * 4f).coerceAtLeast(0f) },
                            )
                        }
                    }
                }
            }
            // saat ringkas, ketukan di mana pun pada kapsul = buka kembali (tab di bawahnya tidak ikut terpencet)
            if (collapsed) Box(
                Modifier.matchParentSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onExpand),
            )
        }
    }
}
