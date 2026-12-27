package com.ninonime.app.data.source

/**
 * Satu baris episode netral (tanpa bergantung pada `EpInfo` di paket data) untuk penggabungan lintas sumber.
 * [noText] = nomor episode apa adanya dari sumber (boleh berawalan nol / desimal, mis. "01" atau "12.5").
 * [sourceId] = sumber asal episode; kunci [key] hanya berarti di sumber itu. Berkas MURNI, dites di jvm-tests.
 */
data class EpRow(
    val n: Int, val title: String, val aired: String = "", val filler: Boolean = false,
    val key: String = "", val noText: String = "", val sourceId: String = "",
)

/**
 * Normalisasi nomor episode + penggabungan daftar episode lintas sumber ("first available").
 * - "01" -> "1", "001.50" -> "1.5", "12.5" tetap "12.5".
 * - Sumber diurutkan sesuai daftar [Group]; nomor episode yang sudah ada dari sumber lebih awal tidak ditimpa.
 * - Group yang judul ternormalisasinya (TitleNorm.dedupeKey) tidak sama dengan judul utama diabaikan.
 */
object EpisodeMerge {
    private val NUM_RE = Regex("""(\d+)(?:\.(\d+))?""")
    private val SPECIAL_RE = Regex("""(?i)\b(ova|oad|specials?|sp|spesial)\b""")

    /** Nomor episode ternormalisasi: buang nol di depan, desimal tanpa nol ekor. Null bila tidak ada angka. */
    fun normNumber(raw: String): String? {
        val m = NUM_RE.find(raw.trim().removePrefix("#")) ?: return null
        val int = m.groupValues[1].trimStart('0').ifEmpty { "0" }
        val frac = m.groupValues[2].trimEnd('0')
        return if (frac.isEmpty()) int else "$int.$frac"
    }

    /** Kunci episode khusus non-angka (mis. "OVA", "Engine OVA", "Special"); null bila tidak dikenali. */
    fun specialKey(raw: String): String? {
        val m = SPECIAL_RE.find(raw.trim()) ?: return null
        return when (m.groupValues[1].lowercase(java.util.Locale.ROOT)) {
            "ova", "oad" -> "ova"
            else -> "special"
        }
    }

    /** Label baku episode khusus untuk [EpRow.noText]. */
    fun specialLabel(key: String): String = if (key == "ova") "OVA" else "Special"

    /** Nomor episode atau kunci khusus ternormalisasi; null bila baris bukan episode yang dikenali. */
    fun episodeKeyOf(raw: String): String? = normNumber(raw) ?: specialKey(raw)

    /** Nilai numerik untuk pengurutan (mis. "12.5" -> 12.5); null bila bukan nomor (termasuk OVA/Special). */
    fun numberValue(raw: String): Double? = normNumber(raw)?.toDoubleOrNull()

    /** Nomor teks sebuah baris: [EpRow.noText] bila ada, kalau tidak dari [EpRow.n]; OVA/Special dipertahankan. */
    fun noOf(row: EpRow): String =
        normNumber(row.noText.ifEmpty { row.n.toString() })
            ?: row.noText.trim().ifEmpty { row.n.toString() }

    /**
     * Nomor episode di aplikasi untuk tiap baris hasil [merge]. Episode bulat memakai nomornya sendiri; OVA, Special, dan episode desimal
     * ("12.5") mendapat nomor sesudah episode reguler terakhir, karena satu nomor hanya boleh menunjuk satu episode.
     */
    fun codes(rows: List<EpRow>): List<Int> {
        val whole = rows.map { r -> normNumber(r.noText)?.toIntOrNull() }
        var next = whole.filterNotNull().maxOrNull() ?: 0
        return whole.map { it ?: ++next }
    }

    /** Tulisan episode untuk pengguna: [plain] ("Episode 14") kecuali bila [noText] menyebut "12.5" (jadi "Episode 12.5") atau "OVA". */
    fun label(noText: String, plain: String): String {
        val t = noText.trim()
        val n = normNumber(t) ?: return t.ifEmpty { plain }
        return if ('.' in n) plain.replace(NUMBER_RE, n) else plain
    }
    private val NUMBER_RE = Regex("""\d+$""")

    class Group(val sourceId: String, val animeTitle: String, val animeType: String, val episodes: List<EpRow>)

    /**
     * Gabung episode dari beberapa sumber untuk judul [wantTitle]/[wantType]. Sumber lebih awal menang per nomor episode
     * (first available); episode yang belum ada di sumber utama diambil dari sumber berikutnya. Episode OVA/Special non-angka
     * ikut digabung (dikunci "ova"/"special") dan diletakkan setelah episode reguler. Hasil reguler urut naik.
     */
    fun merge(wantTitle: String, wantType: String, groups: List<Group>): List<EpRow> {
        val want = TitleNorm.dedupeKey(wantTitle, wantType)
        val out = LinkedHashMap<String, EpRow>()
        for (g in groups) {
            if (want.isNotEmpty() && g.animeTitle.isNotBlank() && TitleNorm.dedupeKey(g.animeTitle, g.animeType) != want) continue
            for (e in g.episodes) {
                val raw = e.noText.ifEmpty { e.n.toString() }
                val num = normNumber(raw)
                val sp = if (num == null) specialKey(raw) else null
                val no = num ?: sp ?: continue
                if (no in out) continue
                val noText = num ?: specialLabel(sp!!)
                out[no] = e.copy(noText = noText, sourceId = e.sourceId.ifEmpty { g.sourceId })
            }
        }
        val rows = out.values.toList()
        val numeric = rows.filter { numberValue(it.noText) != null }.sortedBy { numberValue(it.noText) }
        val special = rows.filter { numberValue(it.noText) == null }
        return numeric + special
    }
}

/**
 * Kunci dedupe rilis episode: (judul anime ternormalisasi, nomor episode ternormalisasi), BUKAN URL sumber.
 * Dipakai notifikasi & klaim rilis supaya episode yang sama dari beberapa sumber hanya memicu satu notifikasi.
 * Berkas MURNI, dites di jvm-tests.
 */
object EpisodeReleaseKey {
    fun normalizeEpisode(raw: String): String? = EpisodeMerge.normNumber(raw)

    /** Kunci judul ternormalisasi (sama dengan dedupe katalog: musim, Movie, sub indo dinormalkan). */
    fun animeKey(title: String, type: String = ""): String = TitleNorm.dedupeKey(title, type)

    fun of(title: String, type: String, episode: String): String? = ofKey(animeKey(title, type), episode)

    fun of(title: String, type: String, episode: Int): String? = of(title, type, episode.toString())

    fun ofKey(animeKey: String, episode: String): String? {
        val a = animeKey.trim()
        val e = normalizeEpisode(episode) ?: return null
        return if (a.isEmpty()) null else "$a|$e"
    }
}
