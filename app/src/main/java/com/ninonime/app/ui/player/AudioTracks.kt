package com.ninonime.app.ui.player

import java.util.Locale

/**
 * Satu pilihan audio di lembar Audio. Dua jenis, dibedakan dari [id]:
 * - trek audio tanam ExoPlayer (`i:grup:trek`): [group] dan [track] = indeks di `currentTracks.groups` (TrackSelectionOverride);
 * - varian audio dari sumber (`x:n`): [ext] = indeks di `VideoStream.audios`; memilihnya meminta stream baru lewat sumber.
 */
data class AudioOpt(val id: String, val label: String, val lang: String, val group: Int = -1, val track: Int = -1, val ext: Int = -1)

/** Aturan murni (tanpa Android) untuk label, penggabungan, dan penentuan pilihan audio aktif, supaya mudah diuji. */
internal object AudioLogic {
    private val ID: Locale = Locale.forLanguageTag("id-ID")

    fun extId(i: Int) = "x:$i"
    fun intId(group: Int, track: Int) = "i:$group:$track"

    /** Label tampilan: nama trek bila ada, jika tidak nama bahasa (Indonesia), jika tidak "Audio n". */
    fun label(name: String?, lang: String?, n: Int): String {
        name?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        val code = SubtitleLogic.normLang(lang)
        if (code.isNotEmpty()) {
            val disp = Locale.forLanguageTag(code).getDisplayLanguage(ID).trim()
            if (disp.isNotEmpty() && !disp.equals(code, true)) return disp.replaceFirstChar { it.titlecase(ID) }
        }
        return "Audio $n"
    }

    /**
     * Gabungkan trek tanam dan varian sumber. Masing-masing hanya dihitung bila punya lebih dari satu pilihan (satu pilihan
     * = tidak ada yang bisa dipilih). Hasil kosong atau satu entri berarti tombol Audio disembunyikan.
     */
    fun merge(internal: List<AudioOpt>, external: List<AudioOpt>): List<AudioOpt> =
        (if (internal.size > 1) internal else emptyList()) + (if (external.size > 1) external else emptyList())

    /**
     * Id audio yang aktif. [pref] = pilihan terakhir pengguna; [internalSelected] = trek tanam yang sedang dipilih ExoPlayer;
     * [extIndex] = varian sumber yang sedang dimuat (0 = bawaan). Selalu mengembalikan id yang ada di [options] ("" bila kosong).
     */
    fun resolve(options: List<AudioOpt>, pref: String, internalSelected: String?, extIndex: Int): String {
        if (options.isEmpty()) return ""
        val ids = options.map { it.id }
        if (pref.startsWith("x:") && pref in ids) return pref
        if (internalSelected != null && internalSelected in ids) return internalSelected
        extId(extIndex).takeIf { it in ids }?.let { return it }
        return ids.first()
    }
}
