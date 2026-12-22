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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.desktop.theme.Jakarta
import com.ninonime.desktop.theme.Nn

/** Kolom isian. Enter memanggil [onSubmit]. */
@Composable
fun Field(
    label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, placeholder: String = "", icon: String? = null,
    password: Boolean = false, hint: String? = null, hintColor: Color = Nn.Mu, spacing: Float = 0f, focus: FocusRequester? = null, onSubmit: () -> Unit = {},
) {
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    var hidden by remember { mutableStateOf(true) }
    val shape = RoundedCornerShape(14.dp)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (label.isNotEmpty()) Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Nn.Soft)
        Row(
            Modifier.fillMaxWidth().height(50.dp).background(Nn.Bg.copy(alpha = .55f), shape).border(if (focused) 2.dp else 1.dp, if (focused) Nn.Gold else Nn.Line, shape)
                .padding(start = 14.dp, end = if (password) 4.dp else 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) Ic(icon, size = 18.dp, tint = Nn.Mu)
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) Text(placeholder, color = Nn.Mu, fontSize = 14.5.sp, maxLines = 1)
                BasicTextField(
                    value, onChange, Modifier.fillMaxWidth().semantics { contentDescription = label.ifEmpty { placeholder } }.then(if (focus != null) Modifier.focusRequester(focus) else Modifier),
                    singleLine = true, interactionSource = src, cursorBrush = SolidColor(Nn.Gold),
                    textStyle = TextStyle(fontFamily = Jakarta, fontSize = 14.5.sp, color = Nn.Tx, letterSpacing = spacing.sp),
                    visualTransformation = if (password && hidden) PasswordVisualTransformation() else VisualTransformation.None,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { onSubmit() }),
                )
            }
            if (password) IconBtn(if (hidden) "eye" else "eyeOff", if (hidden) "Tampilkan password" else "Sembunyikan password", tint = Nn.Mu, size = 40.dp) { hidden = !hidden }
        }
        if (hint != null) Text(hint, fontSize = 12.5.sp, color = hintColor)
    }
}
