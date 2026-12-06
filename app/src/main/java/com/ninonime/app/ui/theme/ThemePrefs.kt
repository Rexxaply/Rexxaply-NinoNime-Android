package com.ninonime.app.ui.theme

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.ThemeMode

/** Pilihan tema, disimpan lokal di HP saja (tanpa Supabase). Mengubah [mode] langsung mengganti warna seluruh aplikasi. */
object ThemePrefs {
    private const val KEY = "theme_mode"
    private var sp: SharedPreferences? = null

    var mode by mutableStateOf(ThemeMode.DEFAULT)
        private set

    fun init(ctx: Context) {
        if (sp != null) return
        sp = ctx.applicationContext.getSharedPreferences("ninonime_ui", Context.MODE_PRIVATE)
        mode = ThemeMode.fromKey(sp?.getString(KEY, null))
    }

    fun set(m: ThemeMode) {
        mode = m
        sp?.edit()?.putString(KEY, m.key)?.apply()
    }
}
