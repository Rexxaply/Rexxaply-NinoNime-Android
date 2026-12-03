package com.ninonime.app.ui.screens

import androidx.compose.ui.text.googlefonts.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.googlefonts.GoogleFont
import com.ninonime.app.R

/** Huruf kartu Rekap: Lexend (geometris lebar, seperti kartu rekap AnimeLovers), diunduh lewat Google Fonts. */
private val provider = GoogleFont.Provider(
    providerAuthority = "com.google.android.gms.fonts",
    providerPackage = "com.google.android.gms",
    certificates = R.array.com_google_android_gms_fonts_certs,
)
private fun gf(name: String, w: FontWeight) = Font(googleFont = GoogleFont(name), fontProvider = provider, weight = w)

internal val RecapDisplay = FontFamily(
    gf("Lexend", FontWeight.Normal), gf("Lexend", FontWeight.Medium), gf("Lexend", FontWeight.SemiBold),
    gf("Lexend", FontWeight.Bold), gf("Lexend", FontWeight.ExtraBold),
)
internal val RecapSerif = RecapDisplay
