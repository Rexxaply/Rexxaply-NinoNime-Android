package com.ninonime.desktop.ui.account

import androidx.compose.runtime.Composable
import com.ninonime.desktop.nav.SettingPage

/** Satu halaman pengaturan; tiap halaman ada di berkasnya sendiri. */
@Composable
fun SettingScreen(page: SettingPage) = when (page) {
    SettingPage.PROFILE -> ProfilePage()
    SettingPage.LOOKS -> LooksPage()
    SettingPage.SECURITY -> SecurityPage()
    SettingPage.LEVEL -> LevelPage()
    SettingPage.DOWNLOADS -> UnduhanPage()
    SettingPage.DISPLAY -> DisplayPage()
    SettingPage.DATA -> DataPage()
    SettingPage.ABOUT -> AboutPage()
    SettingPage.PRIVACY -> DocPage("Kebijakan privasi", PRIVACY)
    SettingPage.TERMS -> DocPage("Ketentuan pengguna", TERMS)
}
