package com.ninonime.desktop.ui.common

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ninonime.app.ui.theme.NnIcons
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.theme.PcIcons

/** Ikon garis NinoNime (kumpulan yang sama dengan HP). [desc] null = hiasan. */
@Composable
fun Ic(name: String, desc: String? = null, size: Dp = 20.dp, tint: Color = Nn.Tx, modifier: Modifier = Modifier) =
    Icon(PcIcons.get(name) ?: NnIcons.get(name, 2f), desc, modifier.size(size), tint)
