package com.ninonime.desktop.ui.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Nn
import kotlinx.coroutines.delay

/** Pesan singkat di bawah layar; yang baru menggantikan yang lama. */
object Toasts {
    internal class Item(val text: String)
    internal var item by mutableStateOf<Item?>(null)
    internal var last by mutableStateOf("")
    fun show(text: String) { last = text; item = Item(text) }
}

@Composable
fun BoxScope.ToastHost() {
    val now = Toasts.item
    LaunchedEffect(now) { if (now != null) { delay(3200); if (Toasts.item === now) Toasts.item = null } }
    AnimatedVisibility(
        now != null, Modifier.align(Alignment.BottomCenter).padding(bottom = (LocalMetrics.current.bottomNav + 26).dp),
        enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut() + slideOutVertically { it / 2 },
    ) {
        val shape = RoundedCornerShape(16.dp)
        Text(Toasts.last, Modifier.widthIn(max = 460.dp).background(Nn.S2, shape).border(1.dp, Nn.Line, shape).padding(horizontal = 18.dp, vertical = 12.dp), fontSize = 14.sp)
    }
}
