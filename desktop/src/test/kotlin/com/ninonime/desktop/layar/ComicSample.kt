package com.ninonime.desktop.layar

import com.ninonime.app.data.komik.KomikChapter
import com.ninonime.app.data.komik.KomikDetail
import com.ninonime.app.data.komik.KomikFilterData
import com.ninonime.app.data.komik.KomikGenre
import com.ninonime.app.data.komik.KomikHistItem
import com.ninonime.app.data.komik.KomikItem
import com.ninonime.app.data.komik.KomikLatest
import com.ninonime.app.data.komik.KomikLibItem
import com.ninonime.app.data.komik.KomikPageList
import com.ninonime.desktop.komik.ComicList
import java.time.Instant
import org.jetbrains.skia.Color
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface

/** Komik karangan untuk menggambar layar Ninokuu. */
object ComicSample {
    private val titles = listOf("Pendekar Pedang Senja", "Kafe di Ujung Rel", "Raja Iblis Ingin Pensiun dan Membuka Toko Roti", "Hujan Bulan Kelima", "Menara Seribu Lantai", "Detektif Kucing Oren")
    private val types = listOf("manga", "manhwa", "manhua")
    private fun ago(hours: Long) = Instant.now().minusSeconds(hours * 3600).toString()
    val items = List(24) { KomikItem("komiku", "k$it", titles[it % titles.size], "https://contoh/${it + 40}.png", types[it % 3], if (it % 2 == 0) "8.${it % 10}" else "", "", "${12 + it * 7}", listOf("Action", "Fantasy", "Shounen").drop(it % 3)) }
    /** Daftar populer yang panjang, untuk rak yang melanjutkan Top 10. */
    val pool = List(60) { items[it % 24].copy(id = "p$it", cover = "https://contoh/${it + 40}.png", score = "${7 + it % 3}.${it % 10}") }
    fun list(items: List<KomikItem>? = this.items, error: String? = null) = ComicList { KomikPageList(emptyList(), false) }.apply { this.items = items; this.error = error }
    val hist = List(7) { KomikHistItem("komiku", "k$it", titles[it % titles.size], "https://contoh/${it + 40}.png", "${12 + it}", 5 + it, ago(3L + it * 20)) }
    val lib = List(15) { KomikLibItem("komiku", "k$it", titles[it % titles.size], "https://contoh/${it + 40}.png", it % 4 == 0, if (it % 3 == 0) "Baca malam" else "", ago(it * 30L)) }
    val latest = lib.associate { "komiku|${it.id}" to KomikLatest("${14 + it.id.drop(1).toInt()}", ago(it.id.drop(1).toLong()), types[it.id.drop(1).toInt() % 3]) }
    val filters = KomikFilterData(listOf("Action", "Drama", "Shounen", "Seinen", "Fantasy", "Isekai", "Murim", "Comedy", "Romance", "Gore").map { KomikGenre(it.lowercase(), it) }, listOf("ongoing", "completed"), 5)
    val detail = KomikDetail(
        "komiku", "k0", titles[0], "https://contoh/40.png", "Setelah kalah dalam perang terakhir, seorang pendekar tua terbangun di tubuh murid paling lemah di perguruan lamanya. Kali ini ia tahu siapa yang akan berkhianat, kapan gerbang utara runtuh, dan pedang mana yang seharusnya ia pilih sejak awal.",
        "ongoing", listOf("Action", "Fantasy", "Murim", "Shounen"), "Pengarang Contoh", "8.4", "", "", List(87) { val n = 87 - it; KomikChapter("c$n", "$n", if (n % 9 == 0) "Gerbang utara" else "", ago(it * 60L), "") }, null, "manhua",
    )
    /** Halaman panjang ala manhwa (nomor genap) atau halaman biasa. */
    fun page(url: String): ByteArray? {
        val n = url.substringAfterLast('/').substringBefore('.').toIntOrNull() ?: return null
        val h = if (n % 2 == 0) 5200 else 1150
        return Surface.makeRasterN32Premul(800, h).use { s ->
            s.canvas.clear(Color.WHITE); val p = Paint()
            for (y in 0 until h step 260) { p.color = java.awt.Color.HSBtoRGB((n * 40 + y / 26) % 360 / 360f, .35f, .8f); s.canvas.drawRect(Rect.makeXYWH(40f, y + 20f, 720f, 220f), p) }
            s.makeImageSnapshot().encodeToData(EncodedImageFormat.JPEG, 80)!!.bytes
        }
    }
}
