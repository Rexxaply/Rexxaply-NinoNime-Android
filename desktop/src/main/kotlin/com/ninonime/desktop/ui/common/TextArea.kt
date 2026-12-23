package com.ninonime.desktop.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.desktop.theme.Jakarta
import com.ninonime.desktop.theme.Nn

/** Kolom isian beberapa baris dengan sisa huruf di kanan bawahnya. */
@Composable
fun TextArea(label: String, value: String, max: Int, placeholder: String = "", enabled: Boolean = true, onChange: (String) -> Unit) {
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    val shape = RoundedCornerShape(14.dp)
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Nn.Soft)
            Text("${max - value.length}", fontSize = 12.5.sp, color = if (max - value.length < 15) Nn.RedT else Nn.Mu)
        }
        Box(Modifier.fillMaxWidth().heightIn(min = 96.dp).background(Nn.Bg.copy(alpha = .55f), shape).border(if (focused) 2.dp else 1.dp, if (focused) Nn.Gold else Nn.Line, shape).padding(14.dp)) {
            if (value.isEmpty()) Text(placeholder, color = Nn.Mu, fontSize = 14.5.sp)
            BasicTextField(
                value, { onChange(it.take(max)) }, Modifier.fillMaxWidth().semantics { contentDescription = label }, enabled = enabled, maxLines = 5, interactionSource = src,
                cursorBrush = SolidColor(Nn.Gold), textStyle = TextStyle(fontFamily = Jakarta, fontSize = 14.5.sp, lineHeight = 21.sp, color = Nn.Tx),
            )
        }
    }
}
