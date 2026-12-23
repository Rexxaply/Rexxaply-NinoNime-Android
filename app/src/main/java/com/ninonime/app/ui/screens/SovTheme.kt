package com.ninonime.app.ui.screens

import androidx.compose.ui.graphics.Color

/** Warna satu tema bingkai: c1/c2/c3 = logam, dark = latar, glow = cahaya. */
internal class Th(c1: Long, c2: Long, c3: Long, dark: Long, glow: Long) {
    val c1 = Color(c1); val c2 = Color(c2); val c3 = Color(c3); val dark = Color(dark); val glow = Color(glow)
}

/** Warna dan ukuran bubble chat bertema rank; dipakai HP ([Sov]) dan PC. */
internal object SovTheme {
    /** 0..7 = tema rank, 8..27 = tema bingkai toko sov_01..sov_20. */
    const val COUNT = 28
    /** Kanvas bubble CH_W×CH_H dengan plat di (PX, PY) seukuran PW×PH; CL, CT, CB = tepi yang tidak diregangkan. */
    const val CH_W = 560f; const val CH_H = 210f; const val CL = 92f; const val CT = 78f; const val CB = 57f
    const val PX = 56f; const val PY = 42f; const val PW = 448f; const val PH = 147f

    val all = listOf(
        Th(0xFF5C4033, 0xFF8B6548, 0xFFD4A373, 0xFF1C1410, 0xFFFBBF24),
        Th(0xFF1E3A5F, 0xFF38BDF8, 0xFFE0F2FE, 0xFF0B1524, 0xFF06B6D4),
        Th(0xFF78350F, 0xFFD97706, 0xFFFDE68A, 0xFF1A1108, 0xFFF59E0B),
        Th(0xFF27272A, 0xFF94A3B8, 0xFFF43F5E, 0xFF110B0E, 0xFFE11D48),
        Th(0xFFCBD5E1, 0xFFF2B33D, 0xFFFFFBEB, 0xFF141722, 0xFFFDE047),
        Th(0xFF3B0764, 0xFFA855F7, 0xFFF5D0FE, 0xFF11071C, 0xFFC084FC),
        Th(0xFFB45309, 0xFFF2B33D, 0xFFFEF08A, 0xFF1A0D0A, 0xFFF43F5E),
        Th(0xFF18181B, 0xFFF2B33D, 0xFFFF5722, 0xFF140808, 0xFFE0242B),
        Th(0xFF334155, 0xFFCBD5E1, 0xFF34D399, 0xFF0A1412, 0xFF10B981),
        Th(0xFF450A0A, 0xFFE11D48, 0xFFFDA4AF, 0xFF160508, 0xFFBE123C),
        Th(0xFF1E1B4B, 0xFF7E22CE, 0xFF2DD4BF, 0xFF0B0818, 0xFFA855F7),
        Th(0xFF18181B, 0xFF6366F1, 0xFFE0E7FF, 0xFF0B0A14, 0xFF7C3AED),
        Th(0xFF271313, 0xFFEA580C, 0xFFFEF08A, 0xFF180707, 0xFFDC2626),
        Th(0xFF7F1D1D, 0xFFF2B33D, 0xFFFB923C, 0xFF1A0808, 0xFFE0242B),
        Th(0xFFE2E8F0, 0xFFF2B33D, 0xFFFFFBEB, 0xFF131620, 0xFFFDE047),
        Th(0xFF0F172A, 0xFF22D3EE, 0xFFFACC15, 0xFF07121E, 0xFF06B6D4),
        Th(0xFF0C4A6E, 0xFF38BDF8, 0xFFF0F9FF, 0xFF07131F, 0xFF7DD3FC),
        Th(0xFF92400E, 0xFFF2B33D, 0xFFE0F2FE, 0xFF17120A, 0xFFFDE047),
        Th(0xFF1E3A8A, 0xFFF2B33D, 0xFFFEF08A, 0xFF12101A, 0xFFF59E0B),
        Th(0xFF18181B, 0xFFF472B6, 0xFFF2B33D, 0xFF180D14, 0xFFEC4899),
        Th(0xFF09090B, 0xFFF97316, 0xFFA855F7, 0xFF07060C, 0xFFEA580C),
        Th(0xFF1E293B, 0xFF22D3EE, 0xFFEC4899, 0xFF08101C, 0xFF06B6D4),
        Th(0xFF312E81, 0xFFEC4899, 0xFF38BDF8, 0xFF0E0B1C, 0xFFF59E0B),
        Th(0xFF9A3412, 0xFFF2B33D, 0xFFFEF08A, 0xFF1A0B07, 0xFFF97316),
        Th(0xFF881337, 0xFFFDA4AF, 0xFF38BDF8, 0xFF170910, 0xFFF43F5E),
        Th(0xFF0C4A6E, 0xFF14B8A6, 0xFF99F6E4, 0xFF06131C, 0xFF0284C7),
        Th(0xFF1E291B, 0xFF84CC16, 0xFFBEF264, 0xFF0B1208, 0xFF65A30D),
        Th(0xFF1E1B4B, 0xFF818CF8, 0xFFF2B33D, 0xFF090818, 0xFF6366F1),
    )
}
