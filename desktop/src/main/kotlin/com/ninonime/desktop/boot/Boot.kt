package com.ninonime.desktop.boot

import android.content.Context
import com.ninonime.app.data.Account
import com.ninonime.app.data.AnimeApi
import com.ninonime.app.data.HomeStore
import com.ninonime.app.data.Leader
import com.ninonime.app.data.ScheduleCache
import com.ninonime.app.data.SettingsSync
import com.ninonime.app.data.Supa
import com.ninonime.app.data.WatchHistory
import com.ninonime.app.data.WatchSync
import com.ninonime.app.data.config.RemoteConfig
import com.ninonime.app.data.download.Downloads
import com.ninonime.app.data.komik.KomikLibrary
import com.ninonime.app.data.source.MetadataCache
import com.ninonime.app.data.source.animasu.AnimasuSource
import com.ninonime.app.data.source.samehadaku.SamehadakuSource
import com.ninonime.desktop.account.Looks
import com.ninonime.desktop.images.ImageDisk
import com.ninonime.desktop.komik.ComicCovers
import com.ninonime.desktop.komik.Comics
import com.ninonime.desktop.komik.Reader
import com.ninonime.desktop.platform.Dirs
import com.ninonime.desktop.player.Player
import com.ninonime.desktop.social.Talk
import com.ninonime.desktop.update.Updates
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Menyalakan logika bersama saat aplikasi dibuka, dengan urutan yang sama seperti MainActivity di HP. */
object Boot {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    lateinit var context: Context
        internal set

    fun start() {
        context = Context(Dirs.data, Dirs.cache)
        Supa.init(context)
        AnimeApi.init(context)
        HomeStore.init(context)
        ScheduleCache.init(context)
        MetadataCache.init(context)
        AnimasuSource.init(context)
        SamehadakuSource.init(context)
        Downloads.init(context)
        RemoteConfig.init(context)
        Account.loadCached()
        States.ready()                                 // sebelum pekerjaan latar pertama
        com.ninonime.desktop.music.ChimeBox.install()
        SettingsSync.onApplied = { Player.loadPrefs(); Reader.loadPrefs(); KomikLibrary.readPrefs(true); Comics.loadSource(); com.ninonime.app.ui.common.ChatWalls.load() }
        scope.launch { SettingsSync.watch() }
        scope.launch { runCatching { RemoteConfig.refresh() } }
        scope.launch { ImageDisk.trim() }
        scope.launch { ComicCovers.load() }
        WatchHistory.ensure()
        Updates.start()
    }

    /** Dipanggil tiap sesi berganti: nilai tersimpan tampil dulu, lalu disegarkan dari server (sama dengan App() di HP). */
    suspend fun onSession() {
        if (Supa.session == null) { Account.clear(); Leader.clear(); Talk.clear(); Looks.start(); return }
        Account.loadCached()
        WatchHistory.ensure()
        WatchSync.onForeground(force = true)
        Account.afterSignIn()
        Looks.start()
        SettingsSync.sync(force = true)
    }

    fun stop() = context.flush()
}
