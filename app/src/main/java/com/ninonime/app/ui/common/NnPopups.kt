package com.ninonime.app.ui.common

import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.launch

/*
 * Gaya popup NinoNime v2: kartu datar #151A24, tepi 1dp, rata kiri, kicker bergaris warna, tombol rata kanan.
 * Gerak mengikuti Apple HIG: pegas tanpa memantul (damping ~.85), dapat disela, umpan balik tekan 0,96-0,97,
 * sorotan menu berpindah mulus (morph) ke butir yang dipilih, target sentuh >= 44dp, hormati "hilangkan animasi".
 */

private val Surface = Color(0xFF151A24)
private val Hair = Color.White.copy(alpha = .08f)
private val Danger = Color(0xFFE0242B)
private val DangerTx = Color(0xFFFF6B6B)

@Composable
internal fun reduceMotion(): Boolean {
    val c = LocalContext.current
    return remember { Settings.Global.getFloat(c.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
}

/** Klik dengan umpan balik tekan berpegas (tanpa riak), sesuai rasa sentuh iOS. */
@Composable
internal fun Modifier.nnPress(onClick: () -> Unit, enabled: Boolean = true, to: Float = .96f): Modifier {
    val src = remember { MutableInteractionSource() }
    val down by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (down && enabled) to else 1f, spring(dampingRatio = .8f, stiffness = 700f), label = "press")
    return this.graphicsLayer { scaleX = s; scaleY = s }.clickable(interactionSource = src, indication = null, enabled = enabled, onClick = onClick)
}

/** Jenis tombol di dalam [NnAlert]: 1 konfirmasi (isi merah), 2 batal (teks redup), 0 biasa (teks emas). */
private val LocalBtn = compositionLocalOf { 0 }

/** Pengganti TextButton. Di dalam [NnAlert] otomatis menjadi tombol sesuai perannya; label cukup `Text("…")`. */
@Composable
fun NnTextButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable () -> Unit) {
    val kind = LocalBtn.current
    val shape = RoundedCornerShape(14.dp)
    val tint = when (kind) { 1 -> Color.White; 2 -> Nn.Soft; else -> Nn.Gold }
    Box(
        modifier.heightIn(min = 44.dp).clip(shape).then(if (kind == 1) Modifier.background(Danger) else Modifier)
            .graphicsLayer { alpha = if (enabled) 1f else .45f }
            .nnPress(onClick, enabled).padding(horizontal = if (kind == 1) 20.dp else 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides tint, LocalTextStyle provides LocalTextStyle.current.copy(fontWeight = FontWeight.SemiBold, fontSize = 14.sp)) { content() }
    }
}

/**
 * Pengganti AlertDialog. [danger] = tindakan merusak (kicker merah). [kicker] menimpa label kecilnya.
 * Parameter [icon] & [iconName] dipertahankan agar pemanggil lama tetap kompilasi, tetapi tidak lagi ditampilkan.
 */
@Composable
fun NnAlert(
    onDismissRequest: () -> Unit,
    containerColor: Color = Color.Unspecified,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    danger: Boolean = false,
    iconName: String = "",
    kicker: String? = null,
) {
    val calm = reduceMotion()
    var enter by remember { mutableStateOf(calm) }
    LaunchedEffect(Unit) { enter = true }
    val p by animateFloatAsState(if (enter) 1f else 0f, spring(dampingRatio = .88f, stiffness = 380f), label = "alertIn")
    val shape = RoundedCornerShape(22.dp)
    val accent = if (danger) Danger else Nn.Gold
    Dialog(onDismissRequest, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        // Kartu kecil menempel di bawah layar (bukan di tengah); redupan di belakang lebih tipis.
        (androidx.compose.ui.platform.LocalView.current.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window?.let { w ->
            androidx.compose.runtime.SideEffect { w.setGravity(android.view.Gravity.BOTTOM); w.setDimAmount(.45f); w.setWindowAnimations(0) }
        }
        val dp = LocalDensity.current.density
        Column(
            Modifier.padding(horizontal = 12.dp).navigationBarsPadding().imePadding().padding(bottom = 12.dp).widthIn(max = 460.dp).fillMaxWidth()
                .graphicsLayer { translationY = (1f - p) * 48f * dp; alpha = p.coerceIn(0f, 1f) }
                .shadow(28.dp, shape).clip(shape).background(Surface).border(1.dp, Hair, shape)
                .padding(start = 20.dp, end = 12.dp, top = 18.dp, bottom = 10.dp),
        ) {
            Row(Modifier.padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(4.dp, 16.dp).clip(RoundedCornerShape(2.dp)).background(accent))
                Text((kicker ?: if (danger) "PERHATIAN" else "INFO").uppercase(), color = if (danger) DangerTx else Nn.Gold, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 2.sp)
            }
            Column(Modifier.padding(top = 10.dp, end = 8.dp)) {
                CompositionLocalProvider(LocalTextStyle provides LocalTextStyle.current.copy(color = Nn.Tx, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, lineHeight = 24.sp)) { title?.invoke() }
                if (text != null) Box(Modifier.padding(top = 6.dp).heightIn(max = 300.dp)) {
                    CompositionLocalProvider(LocalTextStyle provides LocalTextStyle.current.copy(color = Nn.Soft, fontSize = 13.sp, lineHeight = 19.sp)) { text() }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                if (dismissButton != null) CompositionLocalProvider(LocalBtn provides 2) { dismissButton() }
                CompositionLocalProvider(LocalBtn provides 1) { confirmButton() }
            }
        }
    }
}

/** Status bersama satu menu: posisi tiap butir + butir yang disorot (target morph). */
private class MenuState {
    val spots = mutableStateMapOf<String, Pair<Float, Float>>()
    var target by mutableStateOf<String?>(null)
}
private val LocalMenu = compositionLocalOf<MenuState?> { null }

/** Menu tarik-turun: kartu datar 16dp. Sorotan berpindah mulus antar butir; muncul dengan pegas dari sudut jangkar. */
@Composable
fun NnMenu(expanded: Boolean, onDismiss: () -> Unit, offset: DpOffset = DpOffset(0.dp, 6.dp), content: @Composable () -> Unit) {
    DropdownMenu(
        expanded, onDismiss, offset = offset,
        shape = RoundedCornerShape(16.dp), containerColor = Surface, tonalElevation = 0.dp, shadowElevation = 24.dp,
        border = BorderStroke(1.dp, Hair),
    ) {
        val calm = reduceMotion()
        val ms = remember { MenuState() }
        var enter by remember { mutableStateOf(calm) }
        LaunchedEffect(Unit) { enter = true }
        val p by animateFloatAsState(if (enter) 1f else 0f, spring(dampingRatio = .85f, stiffness = 520f), label = "menuIn")
        val a = remember { Animatable(0f) }
        val h = remember { Animatable(0f) }
        var placed by remember { mutableStateOf(false) }
        val spot = ms.target?.let { ms.spots[it] }
        LaunchedEffect(spot) {
            if (spot == null) return@LaunchedEffect
            if (!placed) { a.snapTo(spot.first); h.snapTo(spot.second); placed = true }
            else {
                val sp = spring<Float>(dampingRatio = .82f, stiffness = 520f)
                launch { a.animateTo(spot.first, sp) }
                launch { h.animateTo(spot.second, sp) }
            }
        }
        val d = LocalDensity.current
        CompositionLocalProvider(LocalMenu provides ms) {
            Box(Modifier.widthIn(min = 200.dp).padding(6.dp).graphicsLayer {
                val s = .92f + .08f * p; scaleX = s; scaleY = s; alpha = p.coerceIn(0f, 1f); transformOrigin = TransformOrigin(.85f, 0f)
            }) {
                if (placed && h.value > 0f) Box(
                    Modifier.offset { IntOffset(0, a.value.toInt()) }.fillMaxWidth().height(with(d) { h.value.toDp() })
                        .clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = .05f)),
                ) {}
                if (placed && h.value > 0f) Box(
                    Modifier.offset { IntOffset(0, a.value.toInt() + ((h.value - 18.dp.toPx()) / 2f).toInt()) }.size(3.dp, 18.dp)
                        .clip(RoundedCornerShape(2.dp)).background(Danger),
                )
                Column { content() }
            }
        }
    }
}

/** Garis pemisah tipis antar kelompok butir menu. */
@Composable
fun NnMenuDivider() { Box(Modifier.padding(horizontal = 8.dp, vertical = 4.dp).fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = .07f))) }

/**
 * Satu butir menu (tinggi >= 44dp). [selected] = butir terpilih (sorotan + emas + centang). Memilih butir lain
 * menggeser sorotan (morph) dan menjalankan [onClick]; menu tidak menutup sendiri (tutup dengan sentuh di luar atau dari [onClick]). [danger] = merah, memakai [icon] kecil di kiri.
 */
@Composable
fun NnMenuItem(label: String, onClick: () -> Unit, icon: String? = null, selected: Boolean = false, danger: Boolean = false) {
    val ms = LocalMenu.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(selected) { if (selected && ms != null && ms.target == null) ms.target = label }
    val on = !danger && ms?.target == label
    val tint by animateColorAsState(if (danger) DangerTx else if (on) Nn.Gold else Nn.Tx, spring(stiffness = 600f), label = "tint")
    val chk by animateFloatAsState(if (on) 1f else 0f, spring(stiffness = 600f), label = "chk")
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp))
            .onGloballyPositioned { ms?.spots?.put(label, it.positionInParent().y to it.size.height.toFloat()) }
            .nnPress({
                if (ms != null && !danger) ms.target = label
                onClick()
            }, to = .97f)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (danger && icon != null) Icon(NnIcons.get(icon, 2f), null, tint = tint, modifier = Modifier.size(16.dp))
        Text(label, color = tint, fontSize = 14.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.weight(1f).padding(start = if (on) 4.dp else 0.dp))
        if (!danger) Icon(NnIcons.get("check", 2.6f), null, tint = Nn.Gold, modifier = Modifier.size(16.dp).graphicsLayer { alpha = chk })
    }
}
