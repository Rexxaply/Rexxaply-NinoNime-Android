package com.ninonime.app.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.DrawableRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.R

/**
 * Ikon di layar utama HP. Tiap ikon = satu `activity-alias` di manifest (nama `.Ikon_<id>`), dan hanya satu yang aktif. [id] jangan diganti setelah
 * dirilis: aliasnya diingat Android. Alias ikon asli sengaja bernama `.MainActivity`, nama aktivitas aslinya dulu, supaya ikon yang sudah
 * ditaruh di layar utama tidak hilang; aktivitasnya sendiri `NinoActivity`.
 */
enum class AppIcon(val id: String, val label: String, val group: String, @DrawableRes val art: Int) {
    ASLI("asli", "Asli", "Logo", 0),
    EMAS("emas", "Emas", "Logo", R.drawable.ikon_emas), NEON("neon", "Neon", "Logo", R.drawable.ikon_neon), SAKURA("sakura", "Sakura", "Logo", R.drawable.ikon_sakura),
    GALAXY("galaxy", "Galaxy", "Logo", R.drawable.ikon_galaxy), TERANG("terang", "Terang", "Logo", R.drawable.ikon_terang), HITAM("hitam", "Hitam", "Logo", R.drawable.ikon_hitam), DEMON("demon", "Demon", "Logo", R.drawable.ikon_demon),
    NINO("nino", "Nino", "Maskot", R.drawable.ikon_nino), NGANTUK("ngantuk", "Ngantuk", "Maskot", R.drawable.ikon_ngantuk), PESTA("pesta", "Pesta", "Maskot", R.drawable.ikon_pesta),
    DETEKTIF("detektif", "Detektif", "Maskot", R.drawable.ikon_detektif), SAYANG("sayang", "Sayang", "Maskot", R.drawable.ikon_sayang), NGAMBEK("ngambek", "Ngambek", "Maskot", R.drawable.ikon_ngambek), NGAMUK("ngamuk", "Ngamuk", "Maskot", R.drawable.ikon_ngamuk),
    CUEK("cuek", "Cuek", "Maskot", R.drawable.ikon_cuek),
    ULTAH("ultah", "Ulang tahun", "Maskot", R.drawable.ikon_ultah), GEMAS("gemas", "Gemas", "Maskot", R.drawable.ikon_gemas), NANGIS("nangis", "Nangis", "Maskot", R.drawable.ikon_nangis),
    NINJA("ninja", "Ninja", "Kostum", R.drawable.ikon_ninja), SAMURAI("samurai", "Samurai", "Kostum", R.drawable.ikon_samurai), WITCH("witch", "Penyihir", "Kostum", R.drawable.ikon_witch),
    ASTRONAUT("astronaut", "Astronaut", "Kostum", R.drawable.ikon_astronaut), CYBER("cyber", "Cyber", "Kostum", R.drawable.ikon_cyber), FOX("fox", "Kitsune", "Kostum", R.drawable.ikon_fox),
    WIZARD("wizard", "Sihir bintang", "Kostum", R.drawable.ikon_wizard), KNIGHT("knight", "Ksatria", "Kostum", R.drawable.ikon_knight), WINTER("winter", "Musim dingin", "Kostum", R.drawable.ikon_winter),
    SUMMER("summer", "Musim panas", "Kostum", R.drawable.ikon_summer),
    RAMADAN("ramadan", "Ramadan", "Hari besar", R.drawable.ikon_ramadan), LEBARAN("lebaran", "Lebaran", "Hari besar", R.drawable.ikon_lebaran), NATAL("natal", "Natal", "Hari besar", R.drawable.ikon_natal),
    TAHUN_BARU("tahunbaru", "Tahun baru", "Hari besar", R.drawable.ikon_tahunbaru), MERDEKA("merdeka", "17 Agustus", "Hari besar", R.drawable.ikon_merdeka);

    /** Nama komponennya; awalannya namespace, bukan id paket, jadi sama di build dev dan main. */
    val component: String get() = "com.ninonime.app." + if (this == ASLI) "MainActivity" else "Ikon_$id"
}

object AppIcons {
    private const val KEY = "app_icon"
    /** Ikon pilihan pengguna. Yang tampil di layar utama bisa lain selama [AppMood.auto] menyala. */
    var now by mutableStateOf(AppIcon.ASLI)
        private set

    fun load() { now = Supa.prefs().getString(KEY, null)?.let { id -> AppIcon.entries.firstOrNull { it.id == id } } ?: AppIcon.ASLI }

    /** Hanya dicatat. Ikonnya baru diganti [AppMood.left] saat aplikasinya ditinggalkan, karena di sebagian HP penggantiannya menutup aplikasi yang sedang dibuka. */
    fun choose(i: AppIcon) { now = i; Supa.prefs().edit().putString(KEY, i.id).apply() }

    /**
     * Menyamakan alias yang aktif dengan [want]. Yang baru dinyalakan dulu, supaya tidak pernah ada saat tanpa ikon. Dipanggil juga setelah
     * pembaruan: kalau ikonnya sudah tidak ada di versi baru, ikon aslinya yang menyala lagi.
     */
    @Synchronized fun apply(ctx: Context, want: AppIcon) {
        val pm = ctx.packageManager
        fun on(i: AppIcon) = when (pm.getComponentEnabledSetting(ComponentName(ctx.packageName, i.component))) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> i == AppIcon.ASLI
            else -> false
        }
        fun set(i: AppIcon, lit: Boolean) = runCatching {
            if (on(i) != lit) pm.setComponentEnabledSetting(
                ComponentName(ctx.packageName, i.component),
                if (lit) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP,
            )
        }.isSuccess
        if (set(want, true)) for (i in AppIcon.entries) if (i != want) set(i, false)
    }
}
