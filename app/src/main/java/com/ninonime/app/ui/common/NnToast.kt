package com.ninonime.app.ui.common

import android.os.Handler
import android.os.Looper
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.delay

/**
 * Pemberitahuan kecil di bawah (pengganti Toast sistem & dialog info). Panggil dari mana saja: `NnToast.show("…")`.
 * Satu pesan sekali tampil; pesan baru menggantikan yang lama. Ketuk untuk menutup. Tuan rumahnya: [NnToastHost].
 */
object NnToast {
    internal val msg = mutableStateOf<Pair<Int, String>?>(null)
    private var n = 0
    fun show(text: String) {
        val t = text.trim(); if (t.isEmpty()) return
        val go = { msg.value = ++n to t }
        if (Looper.myLooper() == Looper.getMainLooper()) go() else Handler(Looper.getMainLooper()).post(go)
    }
}

@Composable
fun NnToastHost(bottomPad: androidx.compose.ui.unit.Dp = 92.dp) {
    val cur = NnToast.msg.value
    LaunchedEffect(cur?.first) {
        if (cur != null) { delay(if (cur.second.length > 60) 4200L else 2800L); if (NnToast.msg.value?.first == cur.first) NnToast.msg.value = null }
    }
    var last by remember { mutableStateOf("") }
    if (cur != null) last = cur.second
    val bad = last.startsWith("Gagal") || last.contains("tidak bisa", true) || last.contains("salah", true)
    val shape = RoundedCornerShape(16.dp)
    Box(Modifier.fillMaxSize().navigationBarsPadding().padding(bottom = bottomPad, start = 20.dp, end = 20.dp), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(
            visible = cur != null,
            enter = fadeIn(spring(stiffness = 500f)) + slideInVertically(spring(dampingRatio = .85f, stiffness = 420f)) { it / 2 },
            exit = fadeOut(spring(stiffness = 600f)) + slideOutVertically(spring(stiffness = 600f)) { it / 3 },
        ) {
            Row(
                Modifier.widthIn(max = 420.dp).shadow(18.dp, shape).clip(shape).background(Color(0xFF151A24)).border(1.dp, Color.White.copy(alpha = .09f), shape)
                    .clickable(MutableInteractionSource(), null) { NnToast.msg.value = null }
                    .heightIn(min = 44.dp).padding(horizontal = 16.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.foundation.Image(
                    androidx.compose.ui.res.painterResource(com.ninonime.app.R.drawable.nn_icon), null,
                    Modifier.size(28.dp).clip(RoundedCornerShape(9.dp)),
                )
                Text(last, color = if (bad) Color(0xFFFF8A8A) else com.ninonime.app.ui.theme.NnDark.Tx, fontSize = 13.sp, fontWeight = FontWeight.Medium, lineHeight = 18.sp, modifier = Modifier.padding(start = 12.dp))
            }
        }
    }
}
