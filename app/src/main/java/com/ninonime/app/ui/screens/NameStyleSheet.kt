package com.ninonime.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.app.ui.common.NameDraft
import com.ninonime.app.ui.common.NameEditor

/** Lembar gaya nama, dibuka dari Edit Profil, halaman Akun, dan Pengaturan chat. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NameStyleSheet(onClose: () -> Unit) {
    val draft = remember { NameDraft() }
    ModalBottomSheet(
        onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF1A1D29), scrimColor = Color(0x9E03050A), shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { Box(Modifier.padding(top = 12.dp, bottom = 6.dp).size(width = 44.dp, height = 5.dp).clip(CircleShape).background(Color(0xFF3A3F52))) },
    ) {
        Column(
            Modifier.align(Alignment.CenterHorizontally).widthIn(max = 640.dp).fillMaxWidth().heightIn(max = (LocalConfiguration.current.screenHeightDp * .88f).dp).navigationBarsPadding().imePadding().padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
            Arrangement.spacedBy(14.dp),
        ) {
            Text("Gaya nama", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 6.dp))
            NameEditor(Account.displayName, draft, scroll = true, Modifier.weight(1f, fill = false))
        }
    }
}
