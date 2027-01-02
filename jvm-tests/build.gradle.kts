plugins { kotlin("jvm") version "2.0.21" }

kotlin { jvmToolchain(17) }

// Hanya berkas murni (tanpa API Android/Compose) yang boleh masuk daftar ini. Menambah berkas ke sini = berkas itu wajib tetap murni.
val app = "../app/src/main/java/com/ninonime/app/data"
sourceSets.main {
    kotlin {
        srcDir(app)
        srcDir("../app/src/main/java/com/ninonime/app/ui/player")
        include(
            "ContentCategory.kt", "OwnDomain.kt", "GenreArt.kt", "PixelBlur.kt", "EpisodeImages.kt", "source/CoverHd.kt", "MediaConfig.kt", "GiphyRules.kt", "SeasonLogic.kt", "Mascot.kt", "FinishRules.kt", "BirthdayLogic.kt", "PeopleLogic.kt", "IconMood.kt", "QrCode.kt", "RadioLogic.kt", "EnterFx.kt", "FlashbackLogic.kt", "PresenceBook.kt", "LeaderRules.kt", "WatchSync.kt", "ExpQueue.kt", "SettingsSync.kt", "ChatWall.kt", "OwnWall.kt", "BubbleFeat.kt", "BubbleArt.kt", "NameLook.kt", "SkipTimes.kt", "komik/KomikLast.kt", "komik/KomikPicks.kt", "komik/ChapterFind.kt", "komik/ChapterBatch.kt", "source/GenreLogic.kt", "source/drama/DramaShelf.kt", "source/drama/DramaScore.kt",
            "source/drama/DramaTransition.kt", "source/drama/MovieBoxMatch.kt", "source/drama/MovieBoxLang.kt",
            "source/drama/MovieBoxPlay.kt", "source/drama/SeriesBasePolicy.kt", "source/drama/VipKeys.kt", "source/drama/VipEmbeds.kt", "source/drama/VipEpisodes.kt", "source/drama/DramaEpisodeMerge.kt",
            "SubtitleTracks.kt", "AudioTracks.kt", "ServerNames.kt", "ServerWait.kt", "SeekGesture.kt", "PlayShapes.kt", "PlayerExtrasLogic.kt", "ResolutionRows.kt", "VideoRes.kt", "config/RemoteUrl.kt", "config/RemoteConfigRules.kt", "config/DomainProbe.kt", "source/drama/StreamScope.kt", "clip/ClipMath.kt", "clip/SubtitleCues.kt", "BotTrigger.kt", "NameFallback.kt", "source/SourceRanges.kt", "source/samehadaku/SameTv.kt", "source/samehadaku/SearchLogic.kt", "RealName.kt",
            "source/kuronime/KuronimeCrypto.kt", "source/TitleNorm.kt", "source/SearchFilter.kt", "source/AnimeMerge.kt", "source/AnimeComplement.kt", "source/TypeCatalog.kt", "source/ProgressiveSearch.kt", "source/SourceBlock.kt", "source/kuronime/KuronimeJson.kt", "komik/KomikGate.kt", "komik/KomikModels.kt", "komik/KomikuParser.kt", "komik/KiryuuParser.kt", "komik/KomikProbe.kt", "komik/KomikBackup.kt", "komik/KomikStorageLogic.kt", "komik/DoujindesuParser.kt", "komik/ZoomMath.kt", "komik/ReaderStrip.kt", "komik/ComicLink.kt", "TitleLink.kt", "TitleKey.kt", "CoverTone.kt", "BotTitles.kt", "SceneLogic.kt", "SoonLogic.kt", "TrailerPage.kt", "komik/ChapterReact.kt", "komik/PageSpread.kt", "komik/ShareMath.kt", "ProfileThemeMath.kt", "ProfilePalette.kt", "ColorPick.kt", "BannerRules.kt", "Mp4Metadata.kt", "RecapSync.kt", "AnimeExtrasLogic.kt", "MangaNextLogic.kt", "MangaMatch.kt", "AnimeNextLogic.kt", "NotifLogic.kt", "cast/CastPayload.kt", "cast/CastModels.kt", "UpdateFile.kt", "UpdateNotice.kt", "UpdateListState.kt", "SearchHints.kt", "GachaLogic.kt", "GachaMotion.kt", "BinaryPatch.kt", "Spectrum.kt", "MatureGuard.kt", "PcLoginCode.kt",
            "source/EpisodeMerge.kt", "source/RegularBackup.kt", "source/mynimeku/MyNimekuParser.kt", "source/animeindo/AnimeIndoParser.kt",
            "source/nekopoi/OuoBypass.kt", "source/nekopoi/NekopoiDownloads.kt",
            "source/samehadaku/MediaFire.kt", "source/alqanime/AlqanimeParser.kt", "source/alqanime/AlqanimeHosters.kt",
            "source/alqanime/AlqanimeAdult.kt",
            "source/kusonime/KusonimeParser.kt",
            "source/tap2play/Tap2PlayParser.kt", "source/drama/DramaPriority.kt", "source/drama/DramaCoverFinder.kt",
            "download/DownloadPopLogic.kt", "download/ArchiveExtractLogic.kt", "download/BatchArchiveLogic.kt", "download/OfflineEpisodes.kt", "download/OfflineSubtitleMatch.kt",
        )
    }
}

dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
    implementation("org.jsoup:jsoup:1.18.3")
    implementation("com.github.junrar:junrar:8.1.2")
    implementation("org.slf4j:slf4j-nop:2.0.17")
    implementation("org.apache.commons:commons-compress:1.26.2")
    implementation("commons-io:commons-io:2.16.1")
    implementation("org.apache.commons:commons-lang3:3.14.0")
    implementation("org.tukaani:xz:1.10")
    testImplementation(kotlin("test-junit"))
}

tasks.test { useJUnit(); outputs.upToDateWhen { false }; testLogging { events("passed", "failed", "skipped"); showStandardStreams = false } }
