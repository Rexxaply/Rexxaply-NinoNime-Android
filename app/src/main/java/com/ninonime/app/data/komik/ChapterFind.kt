package com.ninonime.app.data.komik

/** Kolom cari di daftar chapter (dites di jvm-tests). Angka berarti nomor chapter: "1" hanya chapter 1, bukan 10 atau 21. */
object ChapterFind {
    private val PREFIX = Regex("""^(chapter|chap|ch|eps?|episode)\.?\s*(?=\d)""", RegexOption.IGNORE_CASE)
    private val NUMBER = Regex("""^\d+(\.\d*)?$""")
    private val LEADING = Regex("""^\d+(\.\d+)?""")

    fun filter(all: List<KomikChapter>, find: String): List<KomikChapter> {
        val q = find.trim().replace(PREFIX, "").let { if (it.any(Char::isLetter)) it else it.replace(',', '.') }
        if (q.isEmpty()) return all
        if (!NUMBER.matches(q)) { val words = q.lowercase().split(Regex("""\s+""")); return all.filter { c -> val t = "${c.ch} ${c.title}".lowercase(); words.all { it in t } } }
        fun of(c: KomikChapter) = LEADING.find(c.ch.trim().replace(',', '.'))?.value
        val n = q.toDoubleOrNull()
        val same = if (q.endsWith('.')) emptyList() else all.filter { of(it)?.toDoubleOrNull() == n }
        // chapter 12 yang hanya ada sebagai 12.1 dan 12.2 tetap ketemu
        return same.ifEmpty { val part = q.trimEnd('.').trimStart('0').ifEmpty { "0" } + "."; all.filter { of(it)?.trimStart('0')?.let { s -> if (s.startsWith('.')) "0$s" else s }?.startsWith(part) == true } }
    }
}
