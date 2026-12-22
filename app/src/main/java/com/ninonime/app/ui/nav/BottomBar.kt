package com.ninonime.app.ui.nav

import androidx.compose.animation.core.CubicBezierEasing
import android.os.Build
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.positionInRoot
import kotlin.math.roundToInt
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import kotlinx.coroutines.launch
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.requiredWidth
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
import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.lerp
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

    // Mode Baca (Ninokuu): hanya muncul bila gerbang KomikConfig terbuka. Akun dipakai bersama kedua mode.
    KHome("k-home", "home", "Beranda"),
    KCari("k-cari", "search", "Cari"),
    KFavorit("k-favorit", "heart", "Favorit");

    val isRead: Boolean get() = route.startsWith("k-")

    companion object {
        /** Tab Mode Tonton (tampilan & urutan tidak berubah). */
        val WATCH = listOf(Home, Jadwal, Cari, Favorit, Akun)
        /** Tab Mode Baca. */
        val READ = listOf(KHome, KCari, KFavorit, Akun)
    }
}

/**
 * Bilah bawah melayang bergaya kaca: kapsul membulat, penanda tab aktif meluncur dengan pegas
 * (seperti .nav-ind di versi web), ikon & label tab aktif berwarna merah muda.
 *
 * [collapsed] = bilah ringkas gaya Ninokuu (body.nav-min): kapsul menyempit jadi 1 tombol bulat berisi ikon tab aktif,
 * tab lain memudar & mengecil. Mengetuk tombol itu memanggil [onExpand]. Hanya transform/alpha yang dianimasikan.
 */
/** Sudut konsentris: lengkung dalam = lengkung luar − jarak tepi (6dp), sehingga penanda tab sejajar dengan kapsul bilah. */
internal val OUTER_R = 34.dp
internal val INNER_R = OUTER_R - 6.dp

@Composable
fun BottomBar(
    current: Tab?, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier,
    collapsed: Boolean = false, onExpand: () -> Unit = {}, backdrop: GraphicsLayer? = null,
    origin: Offset = Offset.Zero,   // letak isi (sumber kaca) di layar; isi bisa lebih sempit dari layar di tablet
    hide: Float = 0f,       // 0 = tampil, 1 = meluncur turun keluar layar (halaman dalam)
    tabs: List<Tab> = Tab.WATCH,
) {
    val readMode = tabs === Tab.READ
    val p by animateFloatAsState(if (collapsed) 1f else 0f, tween(500, easing = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)), label = "navMin")
    BoxWithConstraints(
        modifier
            // meluncur keluar lewat PENEMPATAN layout (bukan graphicsLayer): onGloballyPositioned di bawah tidak terpanggil saat hanya
            // graphicsLayer yang bergeser, sehingga pillPos tertinggal & kaca mengambil latar dari tempat yang salah (blur hilang)
            .layout { m, c ->
                val pl = m.measure(c)
                layout(pl.width, pl.height) { pl.placeRelative(0, (hide * pl.height * 1.15f).roundToInt()) }
            }
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        val full = minOf(maxWidth, 520.dp)
        val shape = RoundedCornerShape(OUTER_R)
        var pillPos by remember { mutableStateOf(Offset.Zero) }
        val glass = Build.VERSION.SDK_INT >= 31                      // blur latar hanya ada di Android 12+; di bawahnya latar lebih pekat
        Box(
            Modifier
                .width(lerp(full, 68.dp, p))
                .height(68.dp)
                .shadow(24.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
                .clip(shape)
                .onGloballyPositioned { pillPos = it.positionInRoot() }
                .background(if (glass) Color.Transparent else Color(0xEB161C2A))
                .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = .30f), Color.White.copy(alpha = .08f))), shape),
            contentAlignment = Alignment.Center,
        ) {
            // kaca cair: isi layar di belakang bilah (salinan buram, jadi teks pun ikut kabur) diburamkan ringan + sedikit lebih jenuh
            // (backdrop-filter: blur saturate di web), lalu diberi tint di atasnya
            if (glass && backdrop != null) {
                val blurPx = with(LocalDensity.current) { 12.dp.toPx() }
                val fx = remember(blurPx) { glassEffect(blurPx) }
                Box(
                    Modifier.matchParentSize()
                        .graphicsLayer { renderEffect = fx }
                        .drawBehind { translate(-(pillPos.x - origin.x), -(pillPos.y - origin.y)) { drawLayer(backdrop) } },
                )
                Box(Modifier.matchParentSize().background(Color(0x80161C2A)))
            }
            // kilau tipis di bagian atas kaca (inset 0 1px 0 putih di web)
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color.White.copy(alpha = .10f), 0.5f to Color.Transparent)))
            // isi bilah selalu ditata selebar penuh dan di-klip oleh kapsul yang menyempit (tata letak tab tidak berubah)
            BoxWithConstraints(Modifier.requiredWidth(full).fillMaxHeight().padding(6.dp)) {
                val tw = maxWidth / tabs.size
                val twPx = with(LocalDensity.current) { tw.toPx() }
                val innerPx = with(LocalDensity.current) { maxWidth.toPx() }
                val idx = tabs.indexOf(current).coerceAtLeast(0)
                // penanda kaca cair "morph" (rasa yang sama dengan LvTabs di Top Leader: ALL · 30D · 7D): tepi depan melaju, tepi belakang menyusul
                // dengan pegas lembut → kapsul meregang ke arah tujuan, menipis sedikit seperti tetesan, lalu mengendap pas di tab baru.
                // Posisi dihitung dalam satuan tab, dibaca hanya di fase tata letak/gambar (tanpa recompose tiap frame).
                val l = remember { androidx.compose.animation.core.Animatable(idx.toFloat()) }
                val r = remember { androidx.compose.animation.core.Animatable(idx + 1f) }
                androidx.compose.runtime.LaunchedEffect(idx) {
                    val right = idx + 1f > r.value
                    launch { l.animateTo(idx.toFloat(), spring(.85f, if (right) 330f else 190f)) }
                    launch { r.animateTo(idx + 1f, spring(.85f, if (right) 190f else 330f)) }
                }
                if (current != null) {
                    val pillShape = RoundedCornerShape(INNER_R)
                    Box(
                        Modifier
                            .offset { androidx.compose.ui.unit.IntOffset((l.value * twPx).roundToInt(), 0) }
                            .fillMaxHeight()
                            .layout { m, c ->
                                val w = ((r.value - l.value) * twPx).roundToInt().coerceAtLeast((twPx * .6f).roundToInt())
                                val pl = m.measure(c.copy(minWidth = w, maxWidth = w))
                                layout(w, pl.height) { pl.place(0, 0) }
                            }
                            .graphicsLayer {
                                val st = ((r.value - l.value) - 1f).coerceIn(0f, 1.2f)        // seberapa meregang
                                scaleY = 1f - .07f * st
                                alpha = (1f - p * 5f).coerceAtLeast(0f)
                            }
                            .clip(pillShape)
                            .background(Color(0x29E0242B))
                            .border(1.dp, Color.White.copy(alpha = .10f), pillShape),
                    ) {
                        // kilau kaca: menguat selagi kapsul meregang, hilang saat diam
                        Box(
                            Modifier.matchParentSize()
                                .graphicsLayer { alpha = (((r.value - l.value) - 1f) * 1.6f).coerceIn(0f, .9f) }
                                .background(Brush.verticalGradient(0f to Color.White.copy(alpha = .22f), .55f to Color(0x14FF6B70), 1f to Color(0x33E0242B))),
                        )
                    }
                }
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    for ((i, t) in tabs.withIndex()) {
                        val on = t == current
                        Column(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .graphicsLayer {
                                    if (on) translationX = p * (innerPx / 2f - (i + 0.5f) * twPx)      // tab aktif bergeser ke tengah kapsul
                                    else { alpha = (1f - p * 3f).coerceAtLeast(0f); val k = 1f - 0.4f * p; scaleX = k; scaleY = k }
                                }
                                .selectable(
                                    selected = on, role = Role.Tab,
                                    interactionSource = remember { MutableInteractionSource() }, indication = null,
                                    onClick = { onSelect(t) },
                                ),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            val c by androidx.compose.animation.animateColorAsState(if (on) Nn.RedT else Color(0xFFC2C9D6), tween(280), label = "navTx")
                            Icon(
                                NnIcons.get(if (readMode && t == Tab.Akun) "dots" else t.icon), contentDescription = null, tint = c,
                                modifier = Modifier.size(22.dp).graphicsLayer {
                                    if (on) { translationY = 8.dp.toPx() * p; val k = 1f + 0.08f * p; scaleX = k; scaleY = k }
                                },
                            )
                            Text(
                                if (readMode && t == Tab.Akun) "Lainnya" else t.label, color = c, fontFamily = Jakarta, fontSize = 11.sp,
                                fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.padding(top = 3.dp).graphicsLayer { if (on) alpha = (1f - p * 4f).coerceAtLeast(0f) },
                                maxLines = 1,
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

/** Efek kaca: blur + saturasi 160% (Android 12+). Dipanggil hanya bila SDK >= 31. */
@androidx.annotation.RequiresApi(31)
internal fun glassEffect(blurPx: Float): androidx.compose.ui.graphics.RenderEffect {
    val sat = android.graphics.ColorMatrix().apply { setSaturation(1.6f) }
    val blur = android.graphics.RenderEffect.createBlurEffect(blurPx, blurPx, android.graphics.Shader.TileMode.CLAMP)
    return android.graphics.RenderEffect.createColorFilterEffect(android.graphics.ColorMatrixColorFilter(sat), blur).asComposeRenderEffect()
}
