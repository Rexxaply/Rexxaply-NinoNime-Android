package com.ninonime.app.ui.player

import java.util.Locale

/**
 * Satu trek subtitle tanam (softsub, mis. di MKV / x265 / HLS) yang terdeteksi ExoPlayer.
 * [group] dan [track] = indeks grup trek TEXT di `currentTracks.groups` dan trek di dalam grup itu (dipakai TrackSelectionOverride).
 */
data class SubOpt(val label: String, val group: Int, val track: Int, val lang: String)

/** Aturan murni (tanpa Android) untuk label dan pilihan bawaan trek subtitle, supaya mudah diuji. */
internal object SubtitleLogic {
    private val ID: Locale = Locale.forLanguageTag("id-ID")

    // kode bahasa 3 huruf (ISO 639-2) yang lazim di berkas MKV -> 2 huruf
    private val ISO3 = mapOf(
        "ind" to "id", "eng" to "en", "jpn" to "ja", "jap" to "ja", "spa" to "es", "por" to "pt", "zho" to "zh", "chi" to "zh",
        "kor" to "ko", "ara" to "ar", "fre" to "fr", "fra" to "fr", "ger" to "de", "deu" to "de", "rus" to "ru", "tha" to "th",
        "vie" to "vi", "may" to "ms", "msa" to "ms", "ita" to "it", "tur" to "tr", "hin" to "hi",
    )

    /** Kode bahasa dinormalkan ke 2 huruf huruf kecil ("ind", "id-ID", "in" -> "id"); kosong/"und" -> "". */
    fun normLang(raw: String?): String {
        val t = raw.orEmpty().trim().lowercase(Locale.ROOT).replace('_', '-').substringBefore('-')
        if (t.isEmpty() || t == "und" || t == "zxx") return ""
        return when {
            t == "in" -> "id"      // kode lama Java/Android untuk Indonesia
            t.length == 3 -> ISO3[t] ?: t
            else -> t
        }
    }

    /** Trek berbahasa Indonesia: kode id/in/ind, atau nama trek memuat "indonesia" / "indo". */
    fun isIndonesian(lang: String?, label: String?): Boolean {
        if (normLang(lang) == "id") return true
        val l = label.orEmpty().lowercase(Locale.ROOT)
        return l.contains("indonesia") || Regex("""\bindo\b""").containsMatchIn(l)
    }

    /** Trek berbahasa Inggris: kode en/eng, atau nama trek memuat "english". */
    fun isEnglish(lang: String?, label: String?): Boolean {
        if (normLang(lang) == "en") return true
        return Regex("""\b(english|eng)\b""", RegexOption.IGNORE_CASE).containsMatchIn(label.orEmpty())
    }

    /** Label tampilan: nama trek dari berkas bila ada, jika tidak nama bahasa (Indonesia), jika tidak "Subtitle n". */
    fun label(name: String?, lang: String?, n: Int): String {
        name?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        val code = normLang(lang)
        if (code.isNotEmpty()) {
            val disp = Locale.forLanguageTag(code).getDisplayLanguage(ID).trim()
            if (disp.isNotEmpty() && !disp.equals(code, true)) return disp.replaceFirstChar { it.titlecase(ID) }
        }
        return "Subtitle $n"
    }

    /** Kunci trek kembar: bahasa + label (tanpa beda huruf besar/kecil) + penanda forced. Trek berkunci sama dianggap satu. */
    fun dedupeKey(lang: String?, label: String, forced: Boolean): String =
        normLang(lang) + "|" + label.trim().lowercase(Locale.ROOT) + "|" + forced

    /** Indeks kemunculan PERTAMA tiap kunci, urutan asli dipertahankan. */
    fun firstOfEach(keys: List<String>): List<Int> { val seen = HashSet<String>(); return keys.indices.filter { seen.add(keys[it]) } }

    /** Beri nomor pada label kembar ("Indonesia", "Indonesia 2") supaya baris di sheet bisa dibedakan. */
    fun uniqueLabels(labels: List<String>): List<String> {
        val seen = HashMap<String, Int>()
        return labels.map { l ->
            val c = (seen[l] ?: 0) + 1
            seen[l] = c
            if (c == 1) l else "$l $c"
        }
    }

    /**
     * Indeks trek bawaan: Indonesia (id/in/ind/indo) → Inggris (en/eng/english) → satu-satunya trek bila hanya ada satu.
     * -1 bila daftar kosong.
     */
    fun pickDefault(opts: List<SubOpt>): Int {
        if (opts.isEmpty()) return -1
        opts.indexOfFirst { isIndonesian(it.lang, it.label) }.takeIf { it >= 0 }?.let { return it }
        opts.indexOfFirst { isEnglish(it.lang, it.label) }.takeIf { it >= 0 }?.let { return it }
        return 0
    }
}
