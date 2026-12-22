package com.ninonime.app.data.komik

import java.io.File
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

/**
 * Logika murni (tanpa Android/Compose, diuji di `jvm-tests`) untuk penyimpanan Manga Ninokuu:
 * 1. Pemetaan folder HP khusus Manga Ninokuu (`Documents/Ninokuu/Ninokuu Manga`);
 *    unduhan video NinoNime bersifat internal privat (`filesDir`) dan TIDAK memakai folder publik ini.
 * 2. Penyaring gambar, natural sort halaman (`1, 2, ..., 10`), dan pembaca daftar halaman dari arsip `.cbz`/`.zip`.
 */
object KomikStorageLogic {
    const val ROOT_DIR_NAME = "Ninokuu"
    const val DEFAULT_ROOT_LABEL = "Internal / Documents / Ninokuu"
    const val MANGA_SUBFOLDER = "Ninokuu Manga"

    val IMAGE_EXT = setOf("jpg", "jpeg", "png", "webp")
    val ARCHIVE_EXT = setOf("cbz", "zip")

    private val UNSAFE_CHARS = Regex("""[\\/:*?"<>|\u0000-\u001f]+""")
    private val MULTI_SPACE = Regex("""\s+""")
    private val CH_PATTERN = Regex("""(?i)(?:^|[\s._\-\[(])(?:ch(?:apter|\.)?|bab|ep(?:isode)?|vol(?:ume|\.)?)\s*0*(\d+(?:[.,]\d+)?)""")
    private val TRAILING_NUM = Regex("""(?:^|[\s._\-])0*(\d+(?:[.,]\d+)?)\s*$""")

    /** Label jalur folder penyimpanan komik untuk ditampilkan di UI Lokasi Penyimpanan Ninokuu. */
    fun displayMangaPath(rootLabel: String): String {
        val cleanRoot = rootLabel.trim().trimEnd('/').ifEmpty { DEFAULT_ROOT_LABEL }
        return if (cleanRoot.endsWith(MANGA_SUBFOLDER, ignoreCase = true)) cleanRoot else "$cleanRoot / $MANGA_SUBFOLDER"
    }

    /**
     * Jalur `RELATIVE_PATH` MediaStore (Android 10+) khusus Manga di `Documents/Ninokuu/Ninokuu Manga/[<Judul>/]`.
     * Selalu diakhiri `/` sesuai kontrak MediaStore.
     */
    fun mediaStoreMangaRelativePath(seriesDir: String = ""): String {
        val base = "Documents/$ROOT_DIR_NAME/$MANGA_SUBFOLDER"
        val safeSeries = seriesDir.trim().takeIf { it.isNotEmpty() }?.let { safeFileName(it) }.orEmpty()
        return if (safeSeries.isEmpty()) "$base/" else "$base/$safeSeries/"
    }

    /**
     * Rencana segmen subfolder komik di dalam pohon SAF (`OpenDocumentTree`) pilihan pengguna:
     * - Bila memilih `Documents` -> `["Ninokuu", "Ninokuu Manga"]`
     * - Bila memilih `Ninokuu` atau folder kustom lain -> `["Ninokuu Manga"]` (tanpa mendobel `Ninokuu/Ninokuu`)
     * - Bila memilih langsung `Ninokuu Manga` -> `emptyList()`
     */
    fun resolveTreeMangaPlan(treeFolderName: String): List<String> {
        val trimmed = treeFolderName.trim()
        return when {
            trimmed.equals(MANGA_SUBFOLDER, ignoreCase = true) -> emptyList()
            trimmed.equals("Documents", ignoreCase = true) -> listOf(ROOT_DIR_NAME, MANGA_SUBFOLDER)
            else -> listOf(MANGA_SUBFOLDER)
        }
    }

    /** Label root ramah pengguna dari `treeDocumentId` SAF (mis. `primary:Documents/Ninokuu` -> `Internal / Documents / Ninokuu`). */
    fun formatTreeRootLabel(treeDocId: String, fallbackName: String): String {
        val raw = treeDocId.trim()
        val colon = raw.indexOf(':')
        val vol = if (colon > 0) raw.substring(0, colon) else ""
        val rel = (if (colon >= 0) raw.substring(colon + 1) else raw).trim('/')
        val volLabel = when {
            vol.equals("primary", ignoreCase = true) -> "Internal"
            vol.equals("home", ignoreCase = true) -> "Internal / Documents"
            vol.isNotEmpty() -> "SD Card ($vol)"
            else -> ""
        }
        val parts = ArrayList<String>()
        if (volLabel.isNotEmpty()) parts += volLabel
        if (rel.isNotEmpty()) {
            rel.split('/').map { it.trim() }.filter { it.isNotEmpty() }.forEach { seg ->
                if (parts.lastOrNull()?.endsWith(seg, ignoreCase = true) != true) parts += seg
            }
        } else if (fallbackName.isNotBlank()) {
            parts += fallbackName.trim()
        }
        if (parts.lastOrNull()?.equals("Documents", ignoreCase = true) == true) {
            parts += ROOT_DIR_NAME
        }
        return parts.joinToString(" / ").ifBlank { fallbackName.trim().ifBlank { DEFAULT_ROOT_LABEL } }
    }

    fun safeFileName(raw: String, maxLen: Int = 80): String {
        val cleaned = raw.replace(UNSAFE_CHARS, " ").replace(MULTI_SPACE, " ").trim().trimEnd('.').take(maxLen).trim()
        return if (cleaned.isBlank() || cleaned.all { it == '.' }) "Tanpa judul" else cleaned
    }

    fun isArchiveName(name: String): Boolean = extOf(name) in ARCHIVE_EXT

    fun isImageName(name: String): Boolean = extOf(name) in IMAGE_EXT

    /**
     * Validasi entry di dalam ZIP/CBZ:
     * - bukan direktori
     * - bukan metadata macOS/Windows (`__MACOSX`, `.DS_Store`, `._*`, segmen diawali titik)
     * - berekstensi gambar yang didukung (`.jpg`, `.jpeg`, `.png`, `.webp`)
     */
    fun isImageEntry(entryName: String): Boolean {
        val norm = entryName.replace('\\', '/').trim()
        if (norm.isEmpty() || norm.endsWith('/')) return false
        val segs = norm.split('/').filter { it.isNotEmpty() }
        if (segs.isEmpty()) return false
        if (segs.any { it.equals("__MACOSX", ignoreCase = true) || it.startsWith('.') }) return false
        val fileName = segs.last()
        if (fileName.equals("Thumbs.db", ignoreCase = true)) return false
        return isImageName(fileName)
    }

    fun mimeOfImage(name: String): String = when (extOf(name)) {
        "png" -> "image/png"
        "webp" -> "image/webp"
        else -> "image/jpeg"
    }

    private fun extOf(name: String): String {
        val clean = name.replace('\\', '/').substringAfterLast('/')
        val dot = clean.lastIndexOf('.')
        if (dot <= 0 || dot >= clean.lastIndex) return ""
        return clean.substring(dot + 1).lowercase(Locale.ROOT)
    }

    /**
     * Natural compare path halaman:
     * - Membandingkan segmen folder lebih dulu (`vol1/2.jpg` < `vol1/10.jpg` < `vol2/1.jpg`)
     * - Membandingkan blok angka berdasarkan nilai numerik tanpa risiko integer overflow (`1` < `2` < `10`, `001` < `002` < `010`)
     */
    fun naturalCompare(a: String, b: String): Int {
        val sa = a.replace('\\', '/').trim('/')
        val sb = b.replace('\\', '/').trim('/')
        val pa = sa.split('/')
        val pb = sb.split('/')
        val n = minOf(pa.size, pb.size)
        for (idx in 0 until n) {
            val aIsDir = idx < pa.lastIndex
            val bIsDir = idx < pb.lastIndex
            if (aIsDir != bIsDir) return if (aIsDir) 1 else -1
            val c = compareSegmentNatural(pa[idx], pb[idx])
            if (c != 0) return c
        }
        return pa.size.compareTo(pb.size)
    }

    private fun compareSegmentNatural(a: String, b: String): Int {
        val da = a.lastIndexOf('.').takeIf { it > 0 } ?: a.length
        val db = b.lastIndexOf('.').takeIf { it > 0 } ?: b.length
        val stemCmp = compareRawNatural(a.substring(0, da), b.substring(0, db))
        if (stemCmp != 0) return stemCmp
        return compareRawNatural(a.substring(da), b.substring(db))
    }

    private fun compareRawNatural(a: String, b: String): Int {
        var i = 0
        var j = 0
        while (i < a.length && j < b.length) {
            val ca = a[i]
            val cb = b[j]
            if (ca.isDigit() && cb.isDigit()) {
                var ei = i
                while (ei < a.length && a[ei].isDigit()) ei++
                var ej = j
                while (ej < b.length && b[ej].isDigit()) ej++
                val na = a.substring(i, ei).trimStart('0')
                val nb = b.substring(j, ej).trimStart('0')
                if (na.length != nb.length) return na.length.compareTo(nb.length)
                val numCmp = na.compareTo(nb)
                if (numCmp != 0) return numCmp
                val lenCmp = (ei - i).compareTo(ej - j)
                if (lenCmp != 0) return lenCmp
                i = ei
                j = ej
            } else {
                val c = ca.lowercaseChar().compareTo(cb.lowercaseChar())
                if (c != 0) return c
                i++
                j++
            }
        }
        return (a.length - i).compareTo(b.length - j)
    }

    /** Menyaring hanya entry gambar yang sah lalu mengurutkannya secara natural (`1, 2, ..., 10`). */
    fun sortImageEntries(entries: Iterable<String>): List<String> =
        entries.filter(::isImageEntry).sortedWith(::naturalCompare)

    /** Daftar nama entry gambar terurut natural dari file `.cbz`/`.zip` (akses cepat via Central Directory `ZipFile`). */
    fun listZipImages(zipFile: File): List<String> {
        if (!zipFile.exists() || !zipFile.isFile) return emptyList()
        ZipFile(zipFile).use { zf ->
            val names = ArrayList<String>()
            val en = zf.entries()
            while (en.hasMoreElements()) {
                val e = en.nextElement()
                if (!e.isDirectory && isImageEntry(e.name)) names += e.name
            }
            return names.sortedWith(::naturalCompare)
        }
    }

    /** Daftar nama entry gambar terurut natural dari `InputStream` `.cbz`/`.zip`. */
    fun listZipImages(input: InputStream): List<String> {
        val names = ArrayList<String>()
        ZipInputStream(input).use { zis ->
            while (true) {
                val e = zis.nextEntry ?: break
                if (!e.isDirectory && isImageEntry(e.name)) names += e.name
                zis.closeEntry()
            }
        }
        return names.sortedWith(::naturalCompare)
    }

    /**
     * Tebak `(judulSeri, labelChapter)` dari nama file `.cbz`/`.zip` dan nama folder induknya (bila ada).
     */
    fun guessTitleAndChapter(fileName: String, parentDirName: String = ""): Pair<String, String> {
        val stem = fileName.replace('\\', '/').substringAfterLast('/').let { n ->
            val dot = n.lastIndexOf('.')
            if (dot > 0 && n.substring(dot + 1).lowercase(Locale.ROOT) in ARCHIVE_EXT) n.substring(0, dot) else n
        }.trim()
        val cleanParent = parentDirName.trim().takeIf {
            it.isNotEmpty() &&
                !it.equals(MANGA_SUBFOLDER, ignoreCase = true) &&
                !it.equals(ROOT_DIR_NAME, ignoreCase = true) &&
                !it.equals("Documents", ignoreCase = true) &&
                !it.equals("Download", ignoreCase = true) &&
                !it.equals("Downloads", ignoreCase = true)
        }.orEmpty()

        val chMatch = CH_PATTERN.find(stem)
        if (chMatch != null) {
            val ch = chMatch.groupValues[1].replace(',', '.')
            val prefix = stem.substring(0, chMatch.range.first).trim(' ', '-', '_', '–', '—', '.', '[', '(')
            val title = when {
                cleanParent.isNotEmpty() -> cleanParent
                prefix.isNotEmpty() -> prefix
                else -> stem
            }
            return title to ch
        }

        if (cleanParent.isNotEmpty()) {
            val num = TRAILING_NUM.find(stem)?.groupValues?.get(1)?.replace(',', '.')
            return cleanParent to (num ?: stem.ifEmpty { "1" })
        }

        return (stem.ifEmpty { "Komik Lokal" }) to "1"
    }

    /**
     * Pastikan label chapter untuk top bar selalu bersih (tidak pernah menampilkan path `/storage/...` atau `content://...`).
     */
    fun cleanDisplayChapter(raw: String): String {
        val s = raw.trim()
        if (s.isEmpty() || s == "__resume__") return "…"
        if (s.startsWith("/") || s.startsWith("content://", ignoreCase = true) || s.startsWith("file://", ignoreCase = true)) {
            val decoded = runCatching { java.net.URLDecoder.decode(s, "UTF-8") }.getOrDefault(s)
            val tail = decoded.substringAfterLast('/').substringAfterLast(':')
            return guessTitleAndChapter(tail).second.ifBlank { "1" }
        }
        return s
    }
}
