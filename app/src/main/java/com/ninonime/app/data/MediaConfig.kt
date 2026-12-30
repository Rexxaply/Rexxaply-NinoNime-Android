package com.ninonime.app.data

/**
 * Stiker chat. Gambar disimpan di Cloudflare R2 lewat Worker perantara (folder cloudflare/sticker-worker):
 * kunci R2 tidak pernah ada di APK, Worker memeriksa token login Supabase. Katalog (watermark, pembuat, favorit)
 * ada di database (supabase/nn-chat2.sql).
 */
object StickerConfig {
    /** Worker ninonime-stickers lewat domain sendiri (unggah, hapus, dan baca cadangan /s/<key>). Alamat workers.dev dibelokkan DNS di sebagian jaringan, jadi tidak dipakai. Bukan rahasia. */
    const val API = "https://upload.${OwnDomain.HOST}"

    /**
     * Domain publik bucket R2. Kosong = gambar dibaca lewat Worker (/s/<key>, selalu jalan, di-cache 1 tahun di HP).
     * Sudah Active: gambar dibaca langsung dari bucket R2 lewat domain ini (tanpa memakai kuota Worker). Kosongkan untuk kembali ke Worker.
     */
    const val PUBLIC_BASE = "https://stiker.${OwnDomain.HOST}"

    /** GIF dari GIPHY kuncinya sudah berupa alamat penuh. Alamat lain tetap dianggap nama berkas di server kita, jadi tidak pernah dibuka. */
    fun url(key: String) = if (GiphyRules.isGif(key)) key else if (PUBLIC_BASE.isEmpty()) "$API/s/$key" else "$PUBLIC_BASE/$key"

    /** Nama berkas dari alamat publiknya (domain baru atau lama); null = bukan berkas di server stiker. */
    fun key(url: String): String? = OwnDomain.key(url, "stiker")
}

/** Server lagu profil dan video banner. Bukan rahasia. */
object MusicConfig {
    const val API = "https://musik-api.${OwnDomain.HOST}"
    const val PUBLIC_BASE = "https://musik.${OwnDomain.HOST}"

    /** Nama berkas ("m/…" lagu, "b/…" video banner) dari alamat publiknya, di domain baru atau lama; null = bukan berkas di server musik. */
    fun key(url: String): String? = OwnDomain.key(url, "musik")
}
