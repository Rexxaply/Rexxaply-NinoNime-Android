package com.ninonime.desktop.layar

import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.ChatShare
import com.ninonime.app.data.AnimeTag
import com.ninonime.app.data.BotTitles
import com.ninonime.app.data.ChatMsg
import com.ninonime.app.data.Comment
import com.ninonime.app.data.Discussion
import com.ninonime.app.data.Notif
import com.ninonime.app.data.Photo

/** Obrolan karangan untuk uji tampilan chat, komentar, dan notifikasi. */
object TalkSample {
    private val noon = 1_766_466_000_000L        // 23 Desember 2025, 12.00 WIB
    private fun msg(i: Int, name: String, body: String, exp: Long, role: String = "user", mine: Boolean = false, edit: (ChatMsg) -> ChatMsg = { it }) =
        edit(ChatMsg(i.toLong(), body, noon + i * 95_000L, mine, name, name.lowercase().take(9).replace(' ', '.'), "https://contoh/${i % 5 + 40}.png", role == "developer", exp, role))

    fun card(episode: Int) = ChatShare(3, ContentCategory.ANIME, "mal", "", "Kota Hujan dan Penjaga Menara Senja", "https://contoh/42.png", episode)
    val chat = listOf(
        msg(1, "Bayu Senja", "Selamat pagi semua", 900),
        msg(2, "Bayu Senja", "Ada yang sudah nonton episode baru #Kota Hujan semalam?", 900) { it.copy(tags = listOf(AnimeTag(3, "Kota Hujan"))) },
        msg(3, "Rara", "Sudah, adegan di stasiunnya bagus sekali. Musiknya juga pas, aku sampai mengulang dua kali.", 60_000),
        msg(4, "Rexxa", "Nanti malam aku tonton", 4_000_000, "developer", true) { it.copy(replyTo = 3, replyName = "Rara", replyBody = "Sudah, adegan di stasiunnya bagus sekali.") },
        msg(5, "Kirana Putri Maharani Lestari", "@rexxa jangan lupa tisu", 400_000),
        msg(6, "Kirana Putri Maharani Lestari", "Ini potongan adegannya", 400_000) { it.copy(photo = Photo("5003.png", 1280, 720)) },
        msg(7, "Nadhif", "", 1_500_000, "moderator") { it.copy(sticker = "uji.webp") },
        msg(8, "Tegar", "Coba tonton ini", 3_000_000) { it.copy(share = card(12)) },
        BotTitles.split("Kalau suka yang tenang, coba \"Kota Hujan\" atau \"Penjaga Menara Senja\". Mau yang lebih ramai?").let { (t, l) -> msg(81, "NinoBot", t, 0) { m -> m.copy(tags = l.mapIndexed { i, x -> AnimeTag(-1 - i, x) }) } },
        msg(9, "Rexxa", "Siap, terima kasih rekomendasinya semua. Habis ini lanjut baca komiknya juga di Ninokuu.", 4_000_000, "developer", true),
    )

    private fun comment(i: Int, name: String, body: String, exp: Long, replies: Int = 0, root: Long? = null, to: Long? = null, toName: String = "", mine: Boolean = false, photo: Photo? = null) =
        Comment(i.toLong(), body, name, noon - i * 7_200_000L, mine, to, toName, null, "https://contoh/${i % 7 + 40}.png", i == 1, replies, root, photo, exp)
    val comments = listOf(
        comment(1, "Rara", "Adegan di stasiun itu ternyata sudah diberi petunjuk sejak episode dua. Coba lihat lagi jam di dindingnya.", 60_000, 2),
        comment(2, "Rexxa", "Ini tangkapan layarnya", 4_000_000, mine = true, photo = Photo("5001.png", 1280, 720)),
        comment(3, "Lintang", "Lagu penutupnya siapa yang nyanyi ya?", 700),
    )
    val replies = listOf(comment(11, "Bayu Senja", "Wah, baru sadar!", 900, root = 1, to = 1, toName = "Rara"), comment(12, "Rara", "Iya, jamnya berhenti di waktu yang sama.", 60_000, root = 1, to = 11, toName = "Bayu Senja"))
    val talks = comments.mapIndexed { i, c -> Discussion(c, i + 1, if (i == 1) 0 else 4 + i, listOf("Kota Hujan", "Penjaga Menara Senja", "Pedang Tanpa Nama")[i], "https://contoh/${i + 2}.png") }

    val notices = listOf(
        Notif(1, "Kirana menyebutmu", "@rexxa jangan lupa tisu", null, null, "", false, noon, "chat", 5),
        Notif(2, "Kota Hujan", "Episode 5 sudah tayang", 3, 5, "https://contoh/2.png", false, noon - 3_600_000),
        Notif(-3, "Laut di Atas Awan", "Chapter 21 sudah terbit", null, null, "https://contoh/23.png", true, noon - 90_000_000, "ninokuu", source = "ninokuu"),
    )
}
