package com.ninonime.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.googlefonts.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.googlefonts.GoogleFont
import androidx.compose.ui.unit.sp
import com.ninonime.app.R

/** Warna yang sama dengan versi web (css/base.css :root). */
object Nn {
    val Bg = Color(0xFF0B1018)
    val S1 = Color(0xFF141B27)
    val S2 = Color(0xFF1C2533)
    val Line = Color(0xFF273244)
    val Tx = Color(0xFFF2F4F8)
    val Mu = Color(0xFFA3ACBD)
    val Soft = Color(0xFFC9D0DC)
    val Red = Color(0xFFE0242B)
    val RedT = Color(0xFFFF6B70)
    val Gold = Color(0xFFF2B33D)
    val Ok = Color(0xFF5DD39E)
    val Glass = Color(0x8C161C2A)   // rgba(22, 28, 42, .55)
}

private val provider = GoogleFont.Provider(
    providerAuthority = "com.google.android.gms.fonts",
    providerPackage = "com.google.android.gms",
    certificates = R.array.com_google_android_gms_fonts_certs,
)
private fun gf(name: String, w: FontWeight) = Font(googleFont = GoogleFont(name), fontProvider = provider, weight = w)

/** Huruf utama (Plus Jakarta Sans) dan huruf judul besar (Instrument Serif), diunduh lewat Google Fonts. */
val Jakarta = FontFamily(
    gf("Plus Jakarta Sans", FontWeight.Normal), gf("Plus Jakarta Sans", FontWeight.Medium),
    gf("Plus Jakarta Sans", FontWeight.SemiBold), gf("Plus Jakarta Sans", FontWeight.Bold), gf("Plus Jakarta Sans", FontWeight.ExtraBold),
)
val SerifDisplay = FontFamily(gf("Instrument Serif", FontWeight.Normal))

private val base = TextStyle(fontFamily = Jakarta, color = Nn.Tx)
private val typography = Typography(
    displaySmall = TextStyle(fontFamily = SerifDisplay, fontSize = 34.sp, lineHeight = 38.sp, color = Nn.Tx),
    headlineSmall = base.copy(fontSize = 26.sp, fontWeight = FontWeight.ExtraBold),
    titleLarge = base.copy(fontSize = 20.sp, fontWeight = FontWeight.ExtraBold),
    titleMedium = base.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
    titleSmall = base.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
    bodyLarge = base.copy(fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = base.copy(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = base.copy(fontSize = 12.5.sp, lineHeight = 17.sp, color = Nn.Mu),
    labelLarge = base.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
    labelMedium = base.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
    labelSmall = base.copy(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold),
)

private val colors = darkColorScheme(
    primary = Nn.Red, onPrimary = Color.White,
    secondary = Nn.Gold, onSecondary = Color(0xFF2A1600),
    background = Nn.Bg, onBackground = Nn.Tx,
    surface = Nn.S1, onSurface = Nn.Tx,
    surfaceVariant = Nn.S2, onSurfaceVariant = Nn.Mu,
    outline = Nn.Line, error = Nn.RedT,
)

@Composable
fun NinoNimeTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = typography, content = content)
}
