package com.ninonime.desktop.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.MainButton

/** Kotak isian dengan tombol simpan yang baru menyala setelah isinya berubah. */
@Composable
internal fun EditCard(ready: Boolean, onSave: () -> Unit, label: String = "Simpan", field: @Composable () -> Unit) = Column(Modifier.fillMaxWidth().background(Nn.S1, RoundedCornerShape(20.dp)).padding(18.dp), Arrangement.spacedBy(14.dp)) {
    field()
    MainButton(label, enabled = ready, onClick = onSave)
}
