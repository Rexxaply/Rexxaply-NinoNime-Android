package com.ninonime.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.ninonime.app.data.ThemeMode
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.googlefonts.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.googlefonts.GoogleFont
import androidx.compose.ui.unit.sp
import com.ninonime.app.R

/** Palet gelap tetap (warna web, css/base.css :root). Dipakai langsung oleh pemutar & hero poster yang selalu gelap. */
object NnDark {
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

/** Palet terang (bersih ala Netflix, aksen merah NinoNime tetap). */
object NnLight {
    val Bg = Color(0xFFF2F4F8)
    val S1 = Color(0xFFFFFFFF)
    val S2 = Color(0xFFEEF1F6)
    val Line = Color(0xFFDDE2EA)
    val Tx = Color(0xFF1B2230)
    val Mu = Color(0xFF5F6B7E)
    val Soft = Color(0xFF3A4456)
    val Red = Color(0xFFE0242B)
    val RedT = Color(0xFFC81E25)
    val Gold = Color(0xFFD99A1E)
    val Ok = Color(0xFF1E9E68)
    val Glass = Color(0xB3FFFFFF)
}

/** Tema yang sedang tampil. Diatur oleh [NinoNimeTheme]; dibaca lewat state → layar tergambar ulang seketika saat berganti. */
object NnTheme {
    /** Tema sistem Android (dipakai hanya oleh Ikuti Sistem); diperbarui [NinoNimeTheme]. */
    internal var systemDark by mutableStateOf(true)
    /** > 0 = ada layar yang memaksa gelap (pemutar penuh menutupi aplikasi), lihat [ForceDarkTheme]. */
    internal var forceDark by mutableStateOf(0)
    /** > 0 = ikon system bar dipaksa terang saja (mis. di atas poster gelap), palet tetap; lihat [DarkSystemBars]. */
    internal var darkBars by mutableStateOf(0)
    val dark: Boolean get() = forceDark > 0 || ThemeMode.isDark(ThemePrefs.mode, systemDark)
}

/**
 * Token warna aplikasi. Mengikuti tema aktif (Gelap/Terang). Layar yang harus selalu gelap (pemutar, hero poster)
 * memakai [NnDark] langsung. Jangan menyimpan Nn.* di variabel level file / remember: nilainya tidak akan ikut berganti.
 */
object Nn {
    val Bg get() = if (NnTheme.dark) NnDark.Bg else NnLight.Bg
    val S1 get() = if (NnTheme.dark) NnDark.S1 else NnLight.S1
    val S2 get() = if (NnTheme.dark) NnDark.S2 else NnLight.S2
    val Line get() = if (NnTheme.dark) NnDark.Line else NnLight.Line
    val Tx get() = if (NnTheme.dark) NnDark.Tx else NnLight.Tx
    val Mu get() = if (NnTheme.dark) NnDark.Mu else NnLight.Mu
    val Soft get() = if (NnTheme.dark) NnDark.Soft else NnLight.Soft
    val Red get() = if (NnTheme.dark) NnDark.Red else NnLight.Red
    val RedT get() = if (NnTheme.dark) NnDark.RedT else NnLight.RedT
    val Gold get() = if (NnTheme.dark) NnDark.Gold else NnLight.Gold
    val Ok get() = if (NnTheme.dark) NnDark.Ok else NnLight.Ok
    val Glass get() = if (NnTheme.dark) NnDark.Glass else NnLight.Glass
    /** Teks/ikon di atas permukaan gelap tetap (poster, tombol merah): selalu putih. */
    val OnDark = Color.White
    /** Bayangan scrim ringan yang menyesuaikan tema (di atas permukaan app, bukan poster). */
    val Shade get() = if (NnTheme.dark) Color(0x99000000) else Color(0x331B2230)

    /** Chip/tombol sekunder di lembar bawah (filter, genre). */
    val Chip get() = if (NnTheme.dark) Color(0xFF2A2E3D) else Color(0xFFE6E9EF)

    // --- bar navigasi kaca (BottomBar / SideRail) ---
    val NavFill get() = if (NnTheme.dark) Color(0xEB161C2A) else Color(0xF2FFFFFF)
    val NavTint get() = if (NnTheme.dark) Color(0x80161C2A) else Color(0xA6FFFFFF)
    val NavEdgeHi get() = if (NnTheme.dark) Color.White.copy(alpha = .30f) else Color(0xFF1B2230).copy(alpha = .12f)
    val NavEdgeLo get() = if (NnTheme.dark) Color.White.copy(alpha = .08f) else Color(0xFF1B2230).copy(alpha = .05f)
    val NavSheen get() = if (NnTheme.dark) Color.White.copy(alpha = .10f) else Color.White.copy(alpha = .55f)
    val NavPillEdge get() = if (NnTheme.dark) Color.White.copy(alpha = .10f) else Color(0xFFE0242B).copy(alpha = .18f)
    val NavIcon get() = if (NnTheme.dark) Color(0xFFC2C9D6) else Color(0xFF5F6B7E)
    val NavShadow get() = if (NnTheme.dark) Color.Black else Color(0xFF1B2230).copy(alpha = .35f)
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

private fun typographyOf(tx: Color, mu: Color): Typography {
    val base = TextStyle(fontFamily = Jakarta, color = tx)
    return Typography(
        displaySmall = TextStyle(fontFamily = SerifDisplay, fontSize = 34.sp, lineHeight = 38.sp, color = tx),
        headlineSmall = base.copy(fontSize = 26.sp, fontWeight = FontWeight.ExtraBold),
        titleLarge = base.copy(fontSize = 20.sp, fontWeight = FontWeight.ExtraBold),
        titleMedium = base.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
        titleSmall = base.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
        bodyLarge = base.copy(fontSize = 15.sp, lineHeight = 22.sp),
        bodyMedium = base.copy(fontSize = 14.sp, lineHeight = 20.sp),
        bodySmall = base.copy(fontSize = 12.5.sp, lineHeight = 17.sp, color = mu),
        labelLarge = base.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
        labelMedium = base.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
        labelSmall = base.copy(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold),
    )
}
private val darkTypo = typographyOf(NnDark.Tx, NnDark.Mu)
private val lightTypo = typographyOf(NnLight.Tx, NnLight.Mu)

private val darkColors = darkColorScheme(
    primary = NnDark.Red, onPrimary = Color.White,
    secondary = NnDark.Gold, onSecondary = Color(0xFF2A1600),
    background = NnDark.Bg, onBackground = NnDark.Tx,
    surface = NnDark.S1, onSurface = NnDark.Tx,
    surfaceVariant = NnDark.S2, onSurfaceVariant = NnDark.Mu,
    outline = NnDark.Line, error = NnDark.RedT,
)
private val lightColors = lightColorScheme(
    primary = NnLight.Red, onPrimary = Color.White,
    secondary = NnLight.Gold, onSecondary = Color(0xFF2A1600),
    background = NnLight.Bg, onBackground = NnLight.Tx,
    surface = NnLight.S1, onSurface = NnLight.Tx,
    surfaceVariant = NnLight.S2, onSurfaceVariant = NnLight.Mu,
    outline = NnLight.Line, error = NnLight.RedT,
)

/**
 * Dipanggil layar yang selalu gelap dan menutupi aplikasi (pemutar penuh, editor klip): selama [active], seluruh palet
 * dan ikon system bar memakai Mode Gelap, termasuk komponen bersama di dalamnya (komentar, chip season).
 * Bernilai hitungan, jadi beberapa pemakai bersamaan tetap aman.
 */
@Composable
fun ForceDarkTheme(active: Boolean = true) {
    DisposableEffect(active) {
        if (active) NnTheme.forceDark++
        onDispose { if (active) NnTheme.forceDark = (NnTheme.forceDark - 1).coerceAtLeast(0) }
    }
}

/** Ikon jam/baterai dibuat terang selama [active] (layar sedang menampilkan poster gelap di bawah status bar). Palet tidak berubah. */
@Composable
fun DarkSystemBars(active: Boolean = true) {
    DisposableEffect(active) {
        if (active) NnTheme.darkBars++
        onDispose { if (active) NnTheme.darkBars = (NnTheme.darkBars - 1).coerceAtLeast(0) }
    }
}

@Composable
fun NinoNimeTheme(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    remember { ThemePrefs.init(ctx) }
    val sys = isSystemInDarkTheme()
    if (NnTheme.systemDark != sys) NnTheme.systemDark = sys   // ditulis sebelum isi layar dibaca, hanya saat berubah
    val dark = NnTheme.dark
    // ikon jam/baterai: gelap di Mode Terang, terang di Mode Gelap atau saat pemutar penuh tampil
    val view = LocalView.current
    val lightIcons = !dark && NnTheme.darkBars == 0
    if (!view.isInEditMode) SideEffect {
        (view.context as? Activity)?.window?.let { w ->
            WindowCompat.getInsetsController(w, view).apply {
                isAppearanceLightStatusBars = lightIcons
                isAppearanceLightNavigationBars = lightIcons
            }
        }
    }
    MaterialTheme(colorScheme = if (dark) darkColors else lightColors, typography = if (dark) darkTypo else lightTypo, content = content)
}
