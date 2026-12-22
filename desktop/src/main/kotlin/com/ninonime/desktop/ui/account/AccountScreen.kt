package com.ninonime.desktop.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.BuildConfig
import com.ninonime.app.data.Account
import com.ninonime.desktop.boot.Boot
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.GhostButton
import kotlinx.coroutines.launch

@Composable
fun AccountScreen() {
    val m = LocalMetrics.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = m.pad.dp, vertical = 16.dp).widthIn(max = 640.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Akun", fontSize = (m.h2 + 4).sp, fontWeight = FontWeight.Bold)
        ProfileCard()
        KeypassCard()
        GhostButton("Keluar", icon = "out") { Boot.scope.launch { Account.signOut() } }
        Text("NinoNime PC ${BuildConfig.VERSION_NAME}", fontSize = 13.sp, color = Nn.Mu)
    }
}
