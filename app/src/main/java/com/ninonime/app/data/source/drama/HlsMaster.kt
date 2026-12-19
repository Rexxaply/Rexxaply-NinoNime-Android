package com.ninonime.app.data.source.drama

/**
 * Bantuan HLS murni (tanpa jaringan; dites di jvm-tests) untuk memilih playlist yang memuat SEMUA resolusi.
 *
 * Pemutar web P2P (playcdn) menampilkan 480p/720p/1080p dari master playlist (`#EXT-X-STREAM-INF`), sedangkan `fileUrl`
 * di `/verify/<slug>` bisa berupa playlist SATU resolusi. ExoPlayer hanya bisa menawarkan resolusi yang ada di playlist yang
 * dimuat, jadi master harus ditemukan dulu: dari URL lain di respons verify, atau nama master umum di folder yang sama.
 */
object HlsMaster {
    private val STREAM_INF = Regex("""#EXT-X-STREAM-INF:([^\r\n]*)""")
    private val RES = Regex("""RESOLUTION=\d+x(\d+)""", RegexOption.IGNORE_CASE)
    private val M3U8 = Regex("""https?:\\?/\\?/[^\s"'<>]+?\.m3u8(?:\?[^\s"'<>\\]*)?""", RegexOption.IGNORE_CASE)
    /** Nama master yang lazim dipakai CDN HLS. */
    val MASTER_NAMES = listOf("master.m3u8", "index.m3u8", "playlist.m3u8")

    fun isMaster(text: String): Boolean = text.trimStart().startsWith("#EXTM3U") && STREAM_INF.containsMatchIn(text)

    /** Tinggi tiap varian di master (urut menurun, tanpa duplikat); varian tanpa RESOLUTION dilewati. */
    fun variantHeights(text: String): List<Int> =
        STREAM_INF.findAll(text).mapNotNull { m -> RES.find(m.groupValues[1])?.groupValues?.get(1)?.toIntOrNull() }
            .distinct().sortedDescending().toList()

    /** Semua alamat `.m3u8` di teks (mis. JSON verify, termasuk yang ditulis `https:\/\/…`), urutan kemunculan, tanpa duplikat. */
    fun m3u8Urls(text: String): List<String> = M3U8.findAll(text).map { it.value.replace("\\/", "/") }.distinct().toList()

    /**
     * Calon master di folder yang sama dengan [url] (selain [url] sendiri), lalu satu folder di atasnya
     * (playcdn: `/playlist/<hash>/2/480.m3u8` → `/playlist/<hash>/master.m3u8`). Query (`?x=1`) dipertahankan.
     */
    fun masterCandidates(url: String): List<String> {
        val q = query(url)
        val path = url.substringBefore('?')
        val dir = path.substringBeforeLast('/', "")
        if (dir.isEmpty() || !dir.contains("://")) return emptyList()
        val self = path.substringAfterLast('/')
        val here = MASTER_NAMES.filter { !it.equals(self, true) }.map { "$dir/$it$q" }
        val parent = dir.substringBeforeLast('/', "").takeIf { it.substringAfter("://").contains('/') }
        return here + (parent?.let { p -> MASTER_NAMES.map { "$p/$it$q" } } ?: emptyList())
    }

    private fun query(url: String) = url.indexOf('?').let { if (it < 0) "" else url.substring(it) }

    /**
     * Calon varian terpisah gaya playcdn untuk [url] = `…/<N>/<nama>.m3u8`: folder indeks saudara (0..[maxIndex], nama berkas sama)
     * dan berkas resolusi lain di folder yang sama (360/480/720/1080). Tanpa [url] sendiri.
     */
    fun siblingCandidates(url: String, maxIndex: Int = 4): List<String> {
        val q = query(url)
        val path = url.substringBefore('?')
        val name = path.substringAfterLast('/')
        val dir = path.substringBeforeLast('/', "")
        if (dir.isEmpty() || !name.endsWith(".m3u8", true)) return emptyList()
        val out = ArrayList<String>()
        val idx = dir.substringAfterLast('/').toIntOrNull()
        if (idx != null) {
            val parent = dir.substringBeforeLast('/')
            for (i in 0..maxIndex) if (i != idx) out += "$parent/$i/$name$q"
        }
        for (n in listOf("1080", "720", "480", "360")) { val f = "$n.m3u8"; if (!f.equals(name, true)) out += "$dir/$f$q" }
        return out
    }

    /** Tinggi dari nama berkas playlist (`…/1080.m3u8` → 1080, `720p.m3u8` → 720); null bila nama bukan angka resolusi. */
    fun heightFromName(url: String): Int? =
        Regex("""(?:^|/)(\d{3,4})p?\.m3u8$""", RegexOption.IGNORE_CASE).find(url.substringBefore('?'))?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 144..4320 }

    /** Satu calon varian: alamat playlist, alamat segmen pertama, tinggi dari SPS (null = tak terbaca). */
    data class Probe(val url: String, val segment: String, val spsHeight: Int?)

    /** Varian akhir (alamat, tinggi) dari hasil probe: lihat [pickVariants]. */
    data class Picked(val url: String, val height: Int, val fromName: Boolean)

    /**
     * Pilih varian dari [probes] (urutan = prioritas, [probes] pertama = fileUrl):
     *  - tinggi = SPS bila terbaca, selain itu dari nama berkas (`1080.m3u8` → 1080); tanpa keduanya → dibuang;
     *  - duplikat = segmen pertama SAMA (dua playlist ke video yang sama) → yang pertama dipertahankan;
     *  - segmen berbeda tapi tinggi sama → satu per tinggi (utamakan yang tingginya dari SPS, lalu yang namanya cocok);
     *  - urut dari resolusi tertinggi.
     */
    fun pickVariants(probes: List<Probe>): List<Picked> {
        val bySeg = probes.distinctBy { it.segment }
        val withH = bySeg.mapNotNull { p -> (p.spsHeight ?: heightFromName(p.url))?.let { Picked(p.url, it, p.spsHeight == null) } }
        return withH.groupBy { it.height }.values.map { same ->
            same.firstOrNull { !it.fromName } ?: same.firstOrNull { heightFromName(it.url) == it.height } ?: same.first()
        }.sortedByDescending { it.height }
    }

    /** Playlist media yang sah: `#EXTM3U` + minimal satu `#EXTINF`. */
    fun isMediaPlaylist(text: String): Boolean = text.trimStart().startsWith("#EXTM3U") && text.contains("#EXTINF")

    /** Segmen dienkripsi (`#EXT-X-KEY` selain METHOD=NONE): isinya tidak bisa dibaca untuk mendeteksi resolusi. */
    fun isEncrypted(text: String): Boolean = Regex("""#EXT-X-KEY:(?![^\r\n]*METHOD=NONE)""").containsMatchIn(text)

    /** Alamat segmen pertama di playlist media [text] (relatif diselesaikan terhadap [base]). */
    fun firstSegment(text: String, base: String): String? {
        val line = text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() && !it.startsWith("#") } ?: return null
        return runCatching { java.net.URI(base).resolve(line).toString() }.getOrNull()
    }

    /**
     * Tinggi video dari SPS H.264 pertama di [data] (potongan awal segmen; bungkus apa pun, dicari kode awal `00 00 01` + NAL 7).
     * null bila tidak ada SPS H.264 yang terbaca (mis. HEVC atau terenkripsi).
     */
    fun h264Height(data: ByteArray): Int? {
        var i = 0
        while (i + 4 < data.size) {
            if (data[i] == 0.toByte() && data[i + 1] == 0.toByte() && data[i + 2] == 1.toByte() && (data[i + 3].toInt() and 0x1F) == 7) {
                runCatching { spsHeight(data, i + 4) }.getOrNull()?.takeIf { it in 100..4400 }?.let { return it }
            }
            i++
        }
        return null
    }

    private fun spsHeight(src: ByteArray, from: Int): Int {
        // buang byte pencegah emulasi (00 00 03)
        val rb = ArrayList<Byte>(64)
        var z = 0
        var k = from
        while (k < src.size && rb.size < 256) {
            val b = src[k]
            if (z >= 2 && b == 3.toByte()) { z = 0; k++; continue }
            if (z >= 2 && b == 1.toByte()) break           // kode awal NAL berikutnya
            rb += b; z = if (b == 0.toByte()) z + 1 else 0; k++
        }
        val r = Bits(rb.toByteArray())
        val profile = r.u(8); r.u(8); r.u(8); r.ue()
        var chroma = 1
        if (profile in setOf(100, 110, 122, 244, 44, 83, 86, 118, 128, 138, 139, 134, 135)) {
            chroma = r.ue(); if (chroma == 3) r.u(1)
            r.ue(); r.ue(); r.u(1)
            if (r.u(1) == 1) for (n in 0 until (if (chroma != 3) 8 else 12)) if (r.u(1) == 1) {
                var last = 8; var next = 8
                for (j in 0 until (if (n < 6) 16 else 64)) { if (next != 0) next = (last + r.se() + 256) % 256; last = if (next == 0) last else next }
            }
        }
        r.ue()
        when (r.ue()) { 0 -> r.ue(); 1 -> { r.u(1); r.se(); r.se(); repeat(r.ue()) { r.se() } } }
        r.ue(); r.u(1)
        r.ue()                                   // pic_width_in_mbs_minus1
        val hMap = r.ue()
        val frameMbsOnly = r.u(1)
        if (frameMbsOnly == 0) r.u(1)
        r.u(1)
        var cropT = 0; var cropB = 0
        if (r.u(1) == 1) { r.ue(); r.ue(); cropT = r.ue(); cropB = r.ue() }
        val unitY = (if (chroma == 1) 2 else 1) * (2 - frameMbsOnly)
        return (2 - frameMbsOnly) * (hMap + 1) * 16 - (cropT + cropB) * unitY
    }

    private class Bits(private val d: ByteArray) {
        private var p = 0
        fun u(n: Int): Int { var v = 0; repeat(n) { if (p >= d.size * 8) throw IllegalStateException("SPS habis"); v = (v shl 1) or ((d[p / 8].toInt() shr (7 - p % 8)) and 1); p++ }; return v }
        fun ue(): Int { var z = 0; while (u(1) == 0) { z++; if (z > 31) throw IllegalStateException("ue") }; return (1 shl z) - 1 + (if (z > 0) u(z) else 0) }
        fun se(): Int { val v = ue(); return if (v % 2 == 1) (v + 1) / 2 else -(v / 2) }
    }
}
