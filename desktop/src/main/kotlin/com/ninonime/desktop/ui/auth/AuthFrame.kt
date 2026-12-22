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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Art
import com.ninonime.desktop.theme.Nn

private val CardShape = RoundedCornerShape(28.dp)

/** Kartu kaca gelap di tengah jendela; bisa digulir bila jendelanya pendek. */
@Composable
fun AuthCard(width: Float, content: @Composable () -> Unit) = Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
    Box(Modifier.heightIn(min = LocalMetrics.current.height.dp).fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.width(width.dp).shadow(40.dp, CardShape, ambientColor = Color.Black, spotColor = Color.Black)
                .background(Brush.verticalGradient(listOf(Color(0xF2182131), Color(0xF50E1520))), CardShape)
                .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = .18f), Color.White.copy(alpha = .05f))), CardShape),
        ) { content() }
    }
}

/** Isi satu kolom: logo, judul, keterangan, lalu isiannya. */
@Composable
fun AuthColumn(title: String, text: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
    Image(Art.logo, "NinoNime", Modifier.height(38.dp).padding(bottom = 6.dp))
    Text(title, fontSize = 26.sp, lineHeight = 31.sp, letterSpacing = (-.3).sp, fontWeight = FontWeight.Bold)
    if (text.isNotEmpty()) Text(text, fontSize = 14.sp, lineHeight = 21.sp, color = Nn.Mu)
    content()
}

/** Layar dengan satu kartu satu kolom (daftar, lupa password, keypass, nama asli). */
@Composable
fun AuthFrame(title: String, text: String, content: @Composable ColumnScope.() -> Unit) {
    val l = LocalAuthLayout.current
    AuthCard(l.card.coerceAtMost(460f)) { AuthColumn(title, text, Modifier.fillMaxWidth().padding(l.pad.coerceAtMost(30f).dp), content) }
}

@Composable
fun FormError(text: String?) { if (text != null) Text(text, fontSize = 13.sp, lineHeight = 19.sp, color = Nn.RedT) }
