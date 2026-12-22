package android.content

import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** Tempat penyimpanan aplikasi di PC. Dibuat sekali di [com.ninonime.desktop.boot.Boot]. */
class Context(private val home: File, val cacheDir: File) {
    private val open = ConcurrentHashMap<String, FilePreferences>()
    val applicationContext: Context get() = this
    val filesDir: File get() = home
    fun getSharedPreferences(name: String, mode: Int): SharedPreferences =
        open.getOrPut(name) { FilePreferences(File(home, "prefs/$name.dat")) }
    /** Dipanggil saat aplikasi ditutup supaya tidak ada perubahan yang tertinggal. */
    fun flush() = open.values.forEach { it.flush() }

    companion object { const val MODE_PRIVATE = 0 }
}
