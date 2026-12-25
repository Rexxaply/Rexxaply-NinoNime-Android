package com.ninonime.app.data

/**
 * Domain Ninokuu. Yang dipakai [HOST]; [OLD] tetap dikenali karena tautan, foto, dan lagu lama masih memakainya
 * (domain lama berakhir 14 November 2027). Mau pindah domain lagi: ganti di sini, AndroidManifest.xml, dan SITE_URL di build.gradle.kts.
 */
object OwnDomain {
    const val HOST = "ninokuu.id"
    const val OLD = "ninokuu.site"
    const val SITE = "https://$HOST"
    val HOSTS = listOf(HOST, OLD)

    fun isSite(host: String?) = host in HOSTS

    /** Nama berkas dari alamat publiknya di subdomain [sub], di domain baru maupun lama; null = bukan milik kita. */
    fun key(url: String, sub: String): String? = HOSTS.map { "https://$sub.$it/" }.firstOrNull { url.startsWith(it) }?.let { url.removePrefix(it) }?.takeIf { it.isNotEmpty() }
}
