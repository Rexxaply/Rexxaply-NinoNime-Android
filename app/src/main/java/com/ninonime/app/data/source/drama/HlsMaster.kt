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

    /** Calon master di folder yang sama dengan [url] (selain [url] sendiri). */
    fun masterCandidates(url: String): List<String> {
        val q = url.indexOf('?').let { if (it < 0) "" else url.substring(it) }
        val path = url.substringBefore('?')
        val dir = path.substringBeforeLast('/', "")
        if (dir.isEmpty() || !dir.contains("://")) return emptyList()
        val self = path.substringAfterLast('/')
        return MASTER_NAMES.filter { !it.equals(self, true) }.map { "$dir/$it$q" }
    }
}
