package com.ninonime.desktop.ui.favorites

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.desktop.theme.Jakarta
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.common.IconBtn

/** Kolom cari di dalam satu tab. */
@Composable
internal fun FindField(text: String, hint: String, modifier: Modifier = Modifier, onChange: (String) -> Unit) {
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    val shape = RoundedCornerShape(23.dp)
    Row(
        modifier.height(46.dp).background(Nn.S1, shape).border(if (focused) 2.dp else 1.dp, if (focused) Nn.Gold else Nn.Line, shape).padding(start = 16.dp, end = 5.dp),
        Arrangement.spacedBy(11.dp), Alignment.CenterVertically,
    ) {
        Ic("search", size = 18.dp, tint = Nn.Mu)
        Box(Modifier.weight(1f), Alignment.CenterStart) {
            if (text.isEmpty()) Text(hint, fontSize = 14.5.sp, color = Nn.Mu, maxLines = 1)
            BasicTextField(
                text, { onChange(it.take(60)) }, Modifier.fillMaxWidth().semantics { contentDescription = hint }, singleLine = true, interactionSource = src,
                cursorBrush = SolidColor(Nn.Gold), textStyle = TextStyle(fontFamily = Jakarta, fontSize = 14.5.sp, color = Nn.Tx),
            )
        }
        if (text.isNotEmpty()) IconBtn("x", "Hapus pencarian", tint = Nn.Mu, size = 36.dp) { onChange("") }
    }
}
