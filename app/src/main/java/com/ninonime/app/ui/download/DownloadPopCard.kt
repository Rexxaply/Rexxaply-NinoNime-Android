package com.ninonime.app.ui.download

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.download.DlPhase
import com.ninonime.app.data.download.DlSnap
import com.ninonime.app.ui.theme.NnIcons
import kotlin.math.abs
import kotlinx.coroutines.launch

/** Ukuran kartu mini; dipakai juga untuk memberi ruang bagi pesan singkat di atasnya. */
object PopSize { val miniW = 236.dp; val miniH = 64.dp; val openW = 372.dp; val openH = 120.dp }

/** Warna tema yang sama di HP dan PC (keduanya punya objek `Nn` sendiri). [Mu] di atas kaca sedikit lebih terang supaya terbaca. */
internal object DlInk {
    val S1 = Color(0xFF141B27); val S2 = Color(0xFF1C2533); val Line = Color(0xFF273244)
    val Tx = Color(0xFFF2F4F8); val Soft = Color(0xFFC9D0DC); val Mu = Color(0xFFA3ACBD)
    val Red = Color(0xFFE0242B); val RedT = Color(0xFFFF6B70); val Gold = Color(0xFFF2B33D); val Ok = Color(0xFF5DD39E)
}
private val Tx = DlInk.Tx
private val Soft = DlInk.Soft
private val Mu = Color(0xFFB4BCCB)
private val Red = DlInk.Red
private val RedT = DlInk.RedT
private val Ok = DlInk.Ok

/**
 * Kartu unduhan melayang, sama di HP dan PC. [open] = besar dengan judulnya; selain itu mini: sampul, persentase, kecepatan, dan ukuran.
 * Satu kartu yang berubah ukuran, jadi sampul dan bilah progresnya bergerak mulus di antara keduanya.
 * Ketuk = [onOpen]. Tombol silang atau geser ke samping = [onClose].
 * [glass] = latar buram di belakang kartu bila perangkatnya mampu; [solid] = tanpa latar buram, jadi warnanya lebih pekat.
 */
@Composable
fun DownloadPopCard(
    s: DlSnap, open: Boolean, maxWidth: Dp, onOpen: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier,
    solid: Boolean = true, glass: @Composable BoxScope.() -> Unit = {}, cover: @Composable (Modifier) -> Unit,
) {
    val p by animateFloatAsState(if (open) 1f else 0f, spring(dampingRatio = .9f, stiffness = 260f), label = "pop")
    val fill by animateFloatAsState(s.fraction.coerceIn(0f, 1f), tween(420), label = "popFill")
    // huruf besar dari pengaturan perangkat: kartunya ikut meninggi supaya tulisannya tidak terpotong
    val k = LocalDensity.current.fontScale.coerceIn(1f, 1.4f)
    val w = lerp(minOf(PopSize.miniW * (1f + (k - 1f) * .6f), maxWidth), minOf(PopSize.openW, maxWidth), p)
    val h = lerp(PopSize.miniH * k, PopSize.openH * k, p)
    val pad = lerp(8.dp, 10.dp, p)
    val coverW = (h - pad * 2) * (2f / 3f)
    val left = pad + coverW + lerp(10.dp, 13.dp, p)
    val shape = RoundedCornerShape(lerp(20.dp, 26.dp, p))
    val tint = when (s.phase) { DlPhase.DONE -> Ok; DlPhase.FAILED -> RedT; else -> Red }

    val scope = rememberCoroutineScope()
    val shift = remember { Animatable(0f) }
    val far = with(LocalDensity.current) { 110.dp.toPx() }
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) .975f else 1f, spring(stiffness = Spring.StiffnessMedium), label = "popPress")

    Box(
        modifier
            .graphicsLayer {
                translationX = shift.value; alpha = (1f - abs(shift.value) / (far * 2.4f)).coerceIn(0f, 1f)
                scaleX = press; scaleY = press
            }
            .draggable(
                rememberDraggableState { d -> scope.launch { shift.snapTo(shift.value + d) } }, Orientation.Horizontal,
                onDragStopped = { v ->
                    // yang dinilai arah lemparannya, bukan hanya seberapa jauh sudah digeser
                    val end = shift.value + v * .12f
                    if (abs(end) > far) { shift.animateTo(if (end > 0) far * 3.2f else -far * 3.2f, spring(1f, 420f), v); onClose() }
                    else shift.animateTo(0f, spring(.82f, 380f), v)
                },
            )
            .size(w, h)
            .shadow(22.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(shape),
    ) {
        if (!solid) glass()
        Box(Modifier.matchParentSize().background(if (solid) Color(0xFF151C2A) else Color(0x99141B29)))
        // kilau di tepi atas, seperti cahaya yang jatuh di kaca
        Box(
            Modifier.matchParentSize()
                .background(Brush.verticalGradient(0f to Color.White.copy(alpha = .11f), .5f to Color.Transparent))
                .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = .30f), Color.White.copy(alpha = .07f))), shape)
                .clickable(src, null, onClickLabel = "Buka halaman Unduhan", onClick = onOpen),
        )
        cover(Modifier.offset(pad, pad).size(coverW, h - pad * 2).clip(RoundedCornerShape(lerp(9.dp, 13.dp, p))))

        val close = 34.dp
        if (p < .55f) Column(
            Modifier.offset(left, 0.dp).width((w - left - close - 4.dp).coerceAtLeast(0.dp)).height(h - 11.dp * k).graphicsLayer { alpha = (1f - p * 2f).coerceIn(0f, 1f) },
            verticalArrangement = Arrangement.Center,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Num(s.percentText, 15.sp, FontWeight.ExtraBold, Tx)
                Num(s.speedText, 12.sp, FontWeight.SemiBold, if (s.phase == DlPhase.DONE) Ok else if (s.phase == DlPhase.FAILED) RedT else Soft)
            }
            Num(s.sizeText, 11.5.sp, FontWeight.Medium, Mu)
        }
        if (p > .4f) Column(
            Modifier.offset(left, pad).width((w - left - pad).coerceAtLeast(0.dp)).height(h - pad * 2).graphicsLayer { alpha = ((p - .45f) / .55f).coerceIn(0f, 1f) },
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    when (s.phase) { DlPhase.DONE -> "Selesai diunduh"; DlPhase.FAILED -> "Unduhan gagal"; DlPhase.WAITING -> "Masuk antrean"; DlPhase.RUNNING -> "Sedang diunduh" },
                    color = if (s.phase == DlPhase.DONE) Ok else RedT, fontSize = 11.5.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                )
                Text(s.title, Modifier.width((w - left - close - 4.dp).coerceAtLeast(0.dp)), color = Tx, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(s.detail, color = Mu, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Num(s.percentText, 13.5.sp, FontWeight.ExtraBold, Tx)
                    Num(s.speedText, 12.sp, FontWeight.SemiBold, Soft)
                }
                Num(s.sizeText, 12.sp, FontWeight.Medium, Mu)
            }
        }
        // satu bilah progres yang ikut berpindah, bukan dua yang saling memudar
        Box(
            Modifier.offset(left, lerp(h - 13.dp * k, h - pad - 25.dp * k, p)).width((w - left - lerp(12.dp, pad + 2.dp, p)).coerceAtLeast(0.dp))
                .height(lerp(3.dp, 4.dp, p)).clip(CircleShape).background(Color.White.copy(alpha = .13f)),
        ) { Box(Modifier.fillMaxHeight().fillMaxWidth(fill).clip(CircleShape).background(tint)) }

        val cs = remember { MutableInteractionSource() }
        val over by cs.collectIsHoveredAsState()
        Box(
            Modifier.align(Alignment.TopEnd).offset(0.dp, lerp((h - 11.dp * k - close) / 2, 5.dp, p)).size(close + 4.dp, close).clickable(cs, null, onClickLabel = "Tutup", onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(24.dp).clip(CircleShape).background(Color.White.copy(alpha = if (over) .2f else .1f)), Alignment.Center) {
                Icon(NnIcons.get("x", 2.4f), "Tutup pop-up unduhan", Modifier.size(12.dp), Soft)
            }
        }
    }
}

/** Angka dengan lebar tetap supaya tidak bergetar tiap kali berganti. */
@Composable
internal fun Num(text: String, size: TextUnit, weight: FontWeight, color: Color) =
    Text(text, color = color, fontSize = size, lineHeight = size * 1.35f, fontWeight = weight, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"))
