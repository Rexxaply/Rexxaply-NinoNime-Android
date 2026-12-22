package com.ninonime.desktop.ui.auth

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Art
import com.ninonime.desktop.theme.Nn

/** Bingkai semua layar sebelum masuk: logo dan satu kartu di tengah; bisa digulir bila jendelanya pendek. */
@Composable
fun AuthFrame(title: String, text: String, content: @Composable ColumnScope.() -> Unit) = Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.Center) {
    Column(
        Modifier.heightIn(min = LocalMetrics.current.height.dp).fillMaxWidth().padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
    ) {
        Image(Art.logo, "NinoNime", Modifier.height(48.dp))
        val shape = RoundedCornerShape(26.dp)
        Column(Modifier.widthIn(max = 460.dp).fillMaxWidth().background(Nn.S1, shape).border(1.dp, Nn.Line, shape).padding(26.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            if (text.isNotEmpty()) Text(text, fontSize = 14.sp, lineHeight = 21.sp, color = Nn.Mu)
            content()
        }
    }
}

@Composable
fun FormError(text: String?) { if (text != null) Text(text, fontSize = 13.sp, lineHeight = 19.sp, color = Nn.RedT) }
