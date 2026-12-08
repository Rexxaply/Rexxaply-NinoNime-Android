package com.ninonime.app.data

/**
 * Pengaman nama tampilan di klien (logika murni, diuji di jvm-tests): nama dari server yang kosong / null / hanya spasi
 * diganti username-nya; bila username juga kosong, dipakai [last]. Urutan nama yang sebenarnya diputuskan di server (nn_uname);
 * ini hanya jaring pengaman untuk balasan lama atau tak lengkap.
 */
object NameFallback {
    fun pick(name: String?, username: String?, last: String = "pengguna"): String =
        name?.trim()?.takeIf { it.isNotEmpty() } ?: username?.trim()?.takeIf { it.isNotEmpty() } ?: last
}
