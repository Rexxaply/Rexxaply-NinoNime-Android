package com.ninonime.desktop.theme

import androidx.compose.ui.graphics.Color

/** Warna NinoNime, sama dengan ui/theme/Theme.kt di aplikasi HP. */
object Nn {
    val Bg = Color(0xFF0B1018)
    val S1 = Color(0xFF141B27)
    val S2 = Color(0xFF1C2533)
    val Line = Color(0xFF273244)
    val Tx = Color(0xFFF2F4F8)
    val Mu = Color(0xFFA3ACBD)
    val Soft = Color(0xFFC9D0DC)
    val Red = Color(0xFFE0242B)
    val RedHover = Color(0xFFF23A41)
    val RedT = Color(0xFFFF6B70)
    val Gold = Color(0xFFF2B33D)
    val Ok = Color(0xFF5DD39E)
}

/**
 * Warna ini dalam keadaan tak terlihat, untuk awal dan akhir animasi warna. Jangan memakai Color.Transparent di sana: itu hitam transparan,
 * jadi di tengah animasinya warnanya menggelap dan tampak seperti jejak hitam.
 */
fun Color.clear() = copy(alpha = 0f)
