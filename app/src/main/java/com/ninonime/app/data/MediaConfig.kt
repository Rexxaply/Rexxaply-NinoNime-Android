package com.ninonime.app.data

/**
 * Stiker chat. Gambar disimpan di Cloudflare R2 lewat Worker perantara (folder cloudflare/sticker-worker):
 * kunci R2 tidak pernah ada di APK, Worker memeriksa token login Supabase. Katalog (watermark, pembuat, favorit)
 * ada di database (supabase/nn-chat2.sql).
 */
object StickerConfig {
    /** Worker ninonime-stickers lewat domain sendiri (unggah, hapus, dan baca cadangan /s/<key>). Alamat workers.dev dibelokkan DNS di sebagian jaringan, jadi tidak dipakai. Bukan rahasia. */
    const val API = "https://upload.ninokuu.site"

    /**
     * Domain publik bucket R2. Kosong = gambar dibaca lewat Worker (/s/<key>, selalu jalan, di-cache 1 tahun di HP).
     * Sudah Active: gambar dibaca langsung dari bucket R2 lewat domain ini (tanpa memakai kuota Worker). Kosongkan untuk kembali ke Worker.
     */
    const val PUBLIC_BASE = "https://stiker.ninokuu.site"

    fun url(key: String) = if (PUBLIC_BASE.isEmpty()) "$API/s/$key" else "$PUBLIC_BASE/$key"
}

/** Server lagu profil dan video banner. Bukan rahasia. */
object MusicConfig {
    const val API = "https://musik-api.ninokuu.site"
    const val PUBLIC_BASE = "https://musik.ninokuu.site"
}
