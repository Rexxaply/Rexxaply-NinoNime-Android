package com.ninonime.app.data.source.drama

import java.util.Locale

/**
 * Label bahasa ramah baca untuk Audio/Dub dan Subtitle/CC MovieBox: `"ukr"` → "Ukraina", `"Hindi dub"` → "India",
 * `"Original Audio"` → "Original", `"es-la"` → "Spanyol (Latin)".
 *
 * Murni (tanpa Android/OkHttp) supaya bisa diuji `jvm-tests`; dipakai [MovieBoxFetch] di `audioOptions()` dan `caption()`.
 * Urutan pencocokan: penanda Original → kode regional → kode/nama bahasa → terjemahan `Locale` → label bersih apa adanya,
 * jadi kode mentah 2–3 huruf tidak pernah tampil di UI.
 */
internal fun formatLangLabel(raw: String, isOriginal: Boolean = false): String {
    val words = raw.lowercase(Locale.ROOT).split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
    if (isOriginal || words.any { it == "original" }) return "Original"
    val kept = words.filter { it !in LANG_NOISE }
    val compact = kept.joinToString("")
    LANG_REGIONS[compact]?.let { return it }
    LANG_NAMES[compact]?.let { return it }
    for (w in kept) LANG_NAMES[w]?.let { return it }
    // kode di luar tabel: tanya Locale ("kaz" → "Kazakh"); bila Locale juga tak kenal, tampilkan label bersihnya.
    val code = kept.firstOrNull { it.length in 2..3 && it.all { ch -> ch.isLetter() } }
    if (code != null) {
        val name = runCatching { Locale.forLanguageTag(code).getDisplayLanguage(LANG_ID) }.getOrNull().orEmpty()
        if (name.isNotBlank() && !name.equals(code, ignoreCase = true)) return name.replaceFirstChar { it.titlecase(LANG_ID) }
    }
    val clean = kept.joinToString(" ").ifBlank { raw.trim() }
    return clean.replaceFirstChar { it.titlecase(LANG_ID) }.ifBlank { "Lainnya" }
}

private val LANG_ID = Locale("id", "ID")

/** Kata pengisi yang dibuang sebelum diterjemahkan: "Hindi dub" → "hindi", "Arabic sub" → "arabic". */
private val LANG_NOISE = setOf(
    "dub", "dubs", "dubbed", "audio", "aud", "sub", "subs", "subtitle", "subtitles", "sulih", "suara", "track",
)

/** Varian regional (kunci = huruf kecil tanpa tanda hubung/garis bawah, karena pemisah dibuang saat normalisasi). */
private val LANG_REGIONS = mapOf(
    "esla" to "Spanyol (Latin)", "es419" to "Spanyol (Latin)", "latino" to "Spanyol (Latin)",
    "ptbr" to "Portugis (Brasil)",
    "frca" to "Prancis (Kanada)",
    "zhcn" to "Mandarin (Sederhana)", "zhs" to "Mandarin (Sederhana)",
    "zhtw" to "Mandarin (Tradisional)", "zht" to "Mandarin (Tradisional)",
    "enus" to "Inggris", "engb" to "Inggris",
)

/** Kode ISO 2/3 huruf dan nama bahasa Inggris → nama bahasa Indonesia. */
private val LANG_NAMES = mapOf(
    "id" to "Indonesia", "in" to "Indonesia", "inid" to "Indonesia", "ind" to "Indonesia", "indo" to "Indonesia",
    "indonesian" to "Indonesia",
    "en" to "Inggris", "eng" to "Inggris", "english" to "Inggris",
    "ja" to "Jepang", "jp" to "Jepang", "jpn" to "Jepang", "japanese" to "Jepang",
    "ko" to "Korea", "kor" to "Korea", "korean" to "Korea",
    "zh" to "Mandarin", "zho" to "Mandarin", "chi" to "Mandarin", "cmn" to "Mandarin", "chinese" to "Mandarin",
    "mandarin" to "Mandarin",
    "ar" to "Arab", "ara" to "Arab", "arabic" to "Arab",
    "hi" to "India", "hin" to "India", "hindi" to "India",
    "ru" to "Rusia", "rus" to "Rusia", "russian" to "Rusia",
    "uk" to "Ukraina", "ukr" to "Ukraina", "ukrainian" to "Ukraina",
    "fr" to "Prancis", "fra" to "Prancis", "fre" to "Prancis", "french" to "Prancis",
    "es" to "Spanyol", "spa" to "Spanyol", "spanish" to "Spanyol",
    "pt" to "Portugis", "por" to "Portugis", "portuguese" to "Portugis",
    "de" to "Jerman", "deu" to "Jerman", "ger" to "Jerman", "german" to "Jerman",
    "it" to "Italia", "ita" to "Italia", "italian" to "Italia",
    "nl" to "Belanda", "nld" to "Belanda", "dut" to "Belanda", "dutch" to "Belanda",
    "pl" to "Polandia", "pol" to "Polandia", "polish" to "Polandia",
    "tr" to "Turki", "tur" to "Turki", "turkish" to "Turki",
    "th" to "Thailand", "tha" to "Thailand", "thai" to "Thailand",
    "vi" to "Vietnam", "vie" to "Vietnam", "vietnamese" to "Vietnam",
    "ms" to "Melayu", "msa" to "Melayu", "may" to "Melayu", "malay" to "Melayu",
    "tl" to "Filipino", "fil" to "Filipino", "tgl" to "Filipino", "filipino" to "Filipino", "tagalog" to "Filipino",
    "bn" to "Bengali", "ben" to "Bengali", "bengali" to "Bengali",
    "ur" to "Urdu", "urd" to "Urdu", "urdu" to "Urdu",
    "fa" to "Persia", "fas" to "Persia", "per" to "Persia", "persian" to "Persia", "farsi" to "Persia",
    "sv" to "Swedia", "swe" to "Swedia", "swedish" to "Swedia",
    "ro" to "Rumania", "ron" to "Rumania", "rum" to "Rumania", "romanian" to "Rumania",
    "cs" to "Ceko", "ces" to "Ceko", "cze" to "Ceko", "czech" to "Ceko",
    "el" to "Yunani", "ell" to "Yunani", "gre" to "Yunani", "greek" to "Yunani",
    "he" to "Ibrani", "heb" to "Ibrani", "hebrew" to "Ibrani",
    "hu" to "Hungaria", "hun" to "Hungaria", "hungarian" to "Hungaria",
)
