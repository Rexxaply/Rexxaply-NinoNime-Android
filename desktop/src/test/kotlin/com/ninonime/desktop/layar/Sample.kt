package com.ninonime.desktop.layar

import com.ninonime.app.data.AnimeAbout
import com.ninonime.app.data.CastCharacter
import com.ninonime.app.data.CastPerson
import com.ninonime.app.data.CoverImage
import com.ninonime.app.data.Load
import com.ninonime.app.data.MangaRel
import com.ninonime.app.data.RelatedAnime
import com.ninonime.app.data.StaffMember
import com.ninonime.app.data.VoiceActor
import com.ninonime.desktop.ui.detail.DetailMore
import com.ninonime.desktop.ui.detail.MangaView
import com.ninonime.desktop.ui.detail.Piece
import com.ninonime.desktop.account.Person
import com.ninonime.app.data.LeaderEntry
import com.ninonime.app.data.LeaderBoard
import com.ninonime.app.data.Equipped
import com.ninonime.app.data.Cosmetics
import com.ninonime.app.data.CosmeticItem
import com.ninonime.app.data.AirState
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.EpInfo
import com.ninonime.app.data.EpRow
import com.ninonime.app.data.EpSummary
import com.ninonime.app.data.SavedItem
import com.ninonime.app.data.ScheduleItem
import com.ninonime.app.data.WatchEntry
import com.ninonime.app.data.source.drama.DramaShelf
import com.ninonime.desktop.images.ImageFetch
import com.ninonime.desktop.ui.drama.DramaData
import com.ninonime.desktop.ui.favorites.SavedRow
import com.ninonime.desktop.ui.home.HomeData
import com.ninonime.desktop.ui.home.Shelf
import com.ninonime.desktop.ui.schedule.Slot
import com.ninonime.desktop.ui.schedule.WEEK
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.GradientStyle
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Point
import org.jetbrains.skia.Shader
import org.jetbrains.skia.Surface

/** Data dan sampul karangan untuk melihat tampilan tanpa internet dan tanpa akun. */
object Sample {
    private val titles = listOf(
        "Penjaga Menara Senja", "Akademi Langit Ketujuh dan Murid yang Tidak Pernah Pulang", "Kota Hujan", "Rubah Kecil di Stasiun Terakhir", "Pedang Tanpa Nama",
        "Laut di Atas Awan", "Resep Rahasia Kedai Malam", "Tujuh Hari Bersama Naga", "Garis Finis", "Surat untuk Musim Dingin",
    )
    private const val STORY = "Setiap senja, lonceng menara tua berbunyi sendiri. Raka, penjaga termuda, menemukan bahwa bunyi itu memanggil orang-orang yang pernah dilupakan kota. " +
        "Untuk menghentikannya, ia harus memilih siapa yang boleh diingat kembali, sebelum lonceng ketujuh berbunyi dan seluruh kota ikut hilang."

    fun anime(i: Int, from: Int = 0) = Anime(
        from + i + 1, titles[(i * 7 + from) % titles.size], cover = "https://contoh/${from + i}.png", score = 7.2 + i % 5 * .4, eps = 12, type = if (i % 6 == 5) "Movie" else "TV",
        status = "Finished Airing", year = 2026, genres = listOf("Fantasi", "Misteri"), synopsis = STORY, sourceId = "contoh",
    )
    private fun list(from: Int, n: Int = 18) = List(n) { anime(it, from) }

    val home = HomeData(list(0, 6), list(100, 10), list(200), Shelf.entries.associateWith { list(300 + it.ordinal * 100) })
    private fun face(i: Int) = CastPerson(i, listOf("Kaito Mizuno", "Haruka Amamiya", "Sora Tachibana", "Ren Kurosawa Fujimoto")[i % 4], "https://contoh/${i + 70}.png")
    val more = DetailMore(
        AnimeAbout(listOf("Studio Senja"), "Musim Gugur 2026", "Manga", 24, listOf("Senja no Bannin", "Keeper of the Dusk Tower", "夕暮れの番人")),
        Piece(Load.OK, List(14) { i -> CastCharacter(i, listOf("Raka", "Penjaga Lonceng yang Terlupakan", "Mira")[i % 3], "https://contoh/${i + 50}.png", i < 3, listOf(VoiceActor(face(i), "Japanese"), VoiceActor(face(i + 1), "English"))) }),
        List(6) { StaffMember(face(it), listOf("Sutradara", "Penulis naskah")) }, Piece(Load.OK, SampleDeck.songs),
        Piece(Load.OK, listOf("Prequel", "Sequel", "Side story", "Character").mapIndexed { i, r -> RelatedAnime(r, 900 + i, titles[i], if (i % 2 == 0) "https://contoh/${5000 + i}.png" else "", "https://contoh/${i + 30}.png", "TV", 2024 + i, 12) }),
        Piece(Load.OK, listOf(CoverImage("https://contoh/5009.png", true), CoverImage("https://contoh/31.png", false), CoverImage("https://contoh/32.png", false))),
        MangaView(MangaRel(1, listOf("Senja no Bannin"), "https://contoh/33.png"), "Lanjut ke Manga · Ch. 61", "Animenya melewatkan beberapa chapter sebelum ini.", false),
    )
    val history = List(5) { WatchEntry(it + 1, titles[it], "https://contoh/$it.png", ContentCategory.ANIME, "contoh", it + 3, 400_000L + it * 150_000, 1_400_000, 0) }
    val episodes = List(12) { EpInfo(it + 1, if (it % 3 == 0) "Lonceng yang Berbunyi Sendiri" else "", "", false) }
    val drama = anime(3, 700).copy(category = ContentCategory.DRAMA, type = "Series")
    val dramaEpisodes = (1..3).flatMap { s -> List(8) { EpInfo(s * 1000 + it + 1, "", "", false, season = s, no = it + 1) } }
    val related = list(800)
    val dramaPage = DramaData(DramaShelf.entries.associateWith { s -> list(900 + s.ordinal * 50, 12).mapIndexed { i, a -> a.copy(category = ContentCategory.DRAMA, type = if (i % 2 == 0) "Movie" else "Series", duration = if (i % 2 == 0) "2 j 26 mnt" else "", backdrop = if (i == 1) "" else "https://contoh/${5000 + i}.png") } }, listOf("Romantis", "Thriller", "Keluarga", "Komedi", "Sejarah", "Kriminal"))
    fun week(now: Long): Map<Int, List<Slot>> = WEEK.associateWith { d -> List(5) { s -> Slot("%02d:30".format(17 + s), List(1 + (s + d) % 4) { ScheduleItem(anime(it + s * 4, 1000), "%02d:30".format(17 + s), now + (s - 2) * 3_600_000L - 600_000, s + 3) }) } + Slot(null, List(2) { ScheduleItem(anime(it + 30, 1000)) }) }
    val saved = List(22) {
        val s = SavedItem(1200 + it, titles[it % titles.size], "https://contoh/${it + 60}.png", true, 0, if (it % 4 == 3) ContentCategory.DONGHUA else ContentCategory.ANIME, "contoh")
        val done = it >= 10
        SavedRow(s, s.anime.copy(score = 7.0 + it % 9 * .2), EpSummary(listOf(EpRow(it + 2, if (it < 3) 4L else 90L)), done), if (it == 21) null else if (done) AirState.TAMAT else AirState.ONGOING)
    }

    // ---- papan peringkat
    private val names = listOf("Rara", "Bayu Senja", "Nadhif", "Kirana Putri Maharani Lestari", "dito", "Sasa", "Awan", "Mbul", "Tegar", "Lintang")
    private fun plate(i: Int) = CosmeticItem("plat$i", "plat$i", "Uji $i", Cosmetics.NAMEPLATE, "epic", "shop", "uji/plat$i.webp", "uji/plat$i.webp", null, 1f, 100, null, false, false)
    val board = LeaderBoard(List(10) { LeaderEntry(it + 1, "u$it", names[it], names[it].lowercase().take(9).replace(' ', '.'), "https://contoh/${it + 40}.png", it == 0, "user", "rank", 209_284L / (it + 1), 900_000L / (it * it + 1)) },
        LeaderEntry(27, "saya", "Rexxa", "rexxa", "", false, "user", "rank", 1_250, 4_800))
    val worn = mapOf("u0" to 1, "u1" to 2, "u3" to 3, "u4" to 1, "u6" to 2, "saya" to 3).mapValues { Equipped(nameplate = plate(it.value)) }
    val people = board.items.map { Person.of(it, worn[it.uid]) }

    /** Sampul bergaris tepi: kalau ada yang terpotong, garisnya hilang dan langsung kelihatan. Tiap kelima bentuknya melebar. */
    val images = ImageFetch { url ->
        val n = url.substringAfterLast('/').substringBefore('.').toIntOrNull() ?: return@ImageFetch null
        val wide = n >= 5000       // gambar latar 16:9
        val w = if (wide) 1280 else if (n % 5 == 4) 640 else 460; val h = if (wide) 720 else if (n % 5 == 4) 480 else 650
        val hue = (n * 47 % 360).toFloat()
        val (a, b) = java.awt.Color.HSBtoRGB(hue / 360, .62f, .85f) to java.awt.Color.HSBtoRGB((hue + 50) % 360 / 360, .75f, .28f)
        Surface.makeRasterN32Premul(w, h).use { s ->
            s.canvas.drawPaint(Paint().apply { shader = Shader.makeLinearGradient(Point(0f, 0f), Point(w * .6f, h.toFloat()), intArrayOf(a, b), null, GradientStyle.DEFAULT) })
            s.canvas.drawCircle(w * .62f, h * .38f, w * .2f, Paint().apply { color = 0x66FFFFFF })
            s.canvas.drawRect(org.jetbrains.skia.Rect.makeLTRB(6f, 6f, w - 6f, h - 6f), Paint().apply { color = -1; mode = org.jetbrains.skia.PaintMode.STROKE; strokeWidth = 5f })
            s.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)!!.bytes
        }
    }
}
