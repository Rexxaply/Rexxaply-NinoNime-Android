package com.ninonime.app.data

/** Pilihan tema aplikasi. Bawaan: Gelap. Murni Kotlin (diuji di jvm-tests). */
enum class ThemeMode(val key: String, val label: String) {
    DARK("dark", "Gelap"), LIGHT("light", "Terang"), SYSTEM("system", "Ikuti Sistem");

    companion object {
        val DEFAULT = DARK
        /** Kunci tersimpan → mode; nilai kosong/asing jatuh ke bawaan (Gelap). */
        fun fromKey(key: String?): ThemeMode = entries.firstOrNull { it.key == key } ?: DEFAULT
        /** Apakah palet gelap dipakai. [systemDark] = tema sistem Android saat ini. */
        fun isDark(mode: ThemeMode, systemDark: Boolean): Boolean = when (mode) { DARK -> true; LIGHT -> false; SYSTEM -> systemDark }
        /** Ketukan ikon Matahari/Bulan: selalu pindah ke kebalikan tampilan sekarang (keluar dari Ikuti Sistem). */
        fun toggled(currentlyDark: Boolean): ThemeMode = if (currentlyDark) LIGHT else DARK
    }
}
