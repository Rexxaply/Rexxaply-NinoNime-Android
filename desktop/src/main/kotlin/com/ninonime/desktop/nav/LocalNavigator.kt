package com.ninonime.desktop.nav

import androidx.compose.runtime.staticCompositionLocalOf

val LocalNavigator = staticCompositionLocalOf<Navigator> { error("Navigator belum disediakan") }
