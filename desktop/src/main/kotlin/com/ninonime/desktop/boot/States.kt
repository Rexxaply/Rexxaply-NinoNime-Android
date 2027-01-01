package com.ninonime.desktop.boot

import com.ninonime.app.data.Bubbles
import com.ninonime.app.data.Testers
import com.ninonime.app.data.Roadmap
import com.ninonime.app.data.Flashbacks
import com.ninonime.app.data.Enters
import com.ninonime.app.data.Account
import com.ninonime.app.data.AnimeLists
import com.ninonime.app.data.Birthday
import com.ninonime.app.data.Chat
import com.ninonime.app.data.Chimes
import com.ninonime.app.data.Cosmetics
import com.ninonime.app.data.Exp
import com.ninonime.app.data.FinishParty
import com.ninonime.app.data.Leader
import com.ninonime.app.data.Library
import com.ninonime.app.data.MangaStart
import com.ninonime.app.data.MentionNames
import com.ninonime.app.data.NameLooks
import com.ninonime.app.data.ScheduleCache
import com.ninonime.app.data.ShopNews
import com.ninonime.app.data.Social
import com.ninonime.app.data.Style
import com.ninonime.app.data.Supa
import com.ninonime.app.data.Wallet
import com.ninonime.app.data.WatchHistory
import com.ninonime.app.data.download.BatchDownload
import com.ninonime.app.data.download.DownloadPop
import com.ninonime.app.data.download.Downloads
import com.ninonime.app.data.komik.KomikFacts
import com.ninonime.app.data.komik.KomikLibrary
import com.ninonime.app.data.komik.KomikReadMarks
import com.ninonime.app.data.komik.KomikSourceConfig
import com.ninonime.app.data.source.MetadataCache
import com.ninonime.app.ui.common.ChatWalls
import com.ninonime.app.ui.screens.FxClock
import com.ninonime.desktop.account.Looks
import com.ninonime.desktop.account.Profiles
import com.ninonime.desktop.komik.ComicCovers
import com.ninonime.desktop.komik.Comics
import com.ninonime.desktop.komik.ReadWindow
import com.ninonime.desktop.komik.Reader
import com.ninonime.desktop.link.Link
import com.ninonime.desktop.music.ThemePlayer
import com.ninonime.desktop.nav.InputKind
import com.ninonime.desktop.platform.WindowControl
import com.ninonime.desktop.player.Player
import com.ninonime.desktop.social.Talk
import com.ninonime.desktop.ui.auth.AuthCovers
import com.ninonime.desktop.ui.common.Toasts
import com.ninonime.desktop.ui.download.PopLast
import com.ninonime.desktop.ui.drama.DramaModel
import com.ninonime.desktop.ui.favorites.FavoritesModel
import com.ninonime.desktop.ui.favorites.FavoritesView
import com.ninonime.desktop.ui.home.HomeModel
import com.ninonime.desktop.ui.schedule.ScheduleModel
import com.ninonime.desktop.ui.search.SearchQuery
import com.ninonime.desktop.update.Updates

/**
 * Objek tunggal yang menyimpan state tampilan. Objek Kotlin baru dibuat saat pertama disebut; bila itu terjadi di latar belakang tepat saat
 * layar pertama sedang disusun, state-nya belum terlihat oleh layar itu dan Compose berhenti ("state that was created after the snapshot").
 * Karena itu semuanya dibuat di sini, sebelum jendela dan pekerjaan latar apa pun dimulai. Objek baru wajib didaftarkan (dijaga StatesTest).
 */
internal object States {
    val all: List<Any> by lazy {
        listOf(
            // aplikasi HP
            Account, AnimeLists, Birthday, Bubbles, Chat, ChatWalls, Chimes, Cosmetics, Enters, Exp, FinishParty, Flashbacks, FxClock, KomikFacts, KomikLibrary, KomikReadMarks, KomikSourceConfig, Leader, Library, MangaStart, MentionNames, MetadataCache, NameLooks,
            Roadmap, ScheduleCache, ShopNews, Social, Style, Supa, Testers, Wallet, WatchHistory,
            // aplikasi PC
            AuthCovers, BatchDownload, ComicCovers, Comics, DownloadPop, Downloads, DramaModel, FavoritesModel, FavoritesView, Fresh, HomeModel, InputKind, Link, Looks, Player, PopLast, Profiles,
            ReadWindow, Reader, ScheduleModel, SearchQuery, Talk, ThemePlayer, Toasts, Updates, WindowControl,
        )
    }

    fun ready() { all.size }
}
