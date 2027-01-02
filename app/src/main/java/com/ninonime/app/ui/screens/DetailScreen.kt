package com.ninonime.app.ui.screens

import com.ninonime.app.ui.cover.uprightCover
import com.ninonime.app.ui.cover.PosterImage
import com.ninonime.app.ui.cover.EpisodeBadge
import com.ninonime.app.ui.cover.CoverTitle
import com.ninonime.app.ui.cover.CoverShape
import com.ninonime.app.ui.cover.COVER_RATIO
import com.ninonime.app.data.source.EpisodeMerge
import com.ninonime.app.data.source.drama.DramaTransition
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Animatable
import android.os.Build
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.animateContentSize
import androidx.compose.runtime.State
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.ninonime.app.BuildConfig
import com.ninonime.app.R
import com.ninonime.app.data.CommentJump
import com.ninonime.app.data.Anime
import com.ninonime.app.data.WatchHistory
import com.ninonime.app.data.EpCode
import com.ninonime.app.data.SeasonLogic
import com.ninonime.app.data.source.SourceRegistry
import com.ninonime.app.ui.player.PlayerHost
import com.ninonime.app.data.AnimeCache
import com.ninonime.app.data.AnimeExtras
import com.ninonime.app.data.DetailExtras
import com.ninonime.app.data.DetailTab
import com.ninonime.app.data.MangaNext
import com.ninonime.app.data.RelatedAnime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.DAYS_ID
import com.ninonime.app.data.EpInfo
import com.ninonime.app.data.EpState
import com.ninonime.app.data.fmtDate
import com.ninonime.app.data.fmtScore
import com.ninonime.app.data.airedCount
import com.ninonime.app.data.agoText
import com.ninonime.app.data.epAirTime
import com.ninonime.app.data.fmtDateMs
import com.ninonime.app.data.hhmm
import com.ninonime.app.data.statusName
import com.ninonime.app.data.wibSlot
import com.ninonime.app.ui.common.CoverImage
import com.ninonime.app.ui.common.LocalOpenAnime
import com.ninonime.app.ui.common.LocalAnimScope
import com.ninonime.app.ui.common.rememberFlyZoom
import com.ninonime.app.ui.common.anIn
import com.ninonime.app.ui.common.coverKey
import com.ninonime.app.ui.common.sharedCover
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.min

private val SIDE = 20.dp                       // sama dengan Beranda
private const val GRID_COLS = 3
private val PinkWatched = Color(0xFFD4768A)    // episode yang sudah ditonton (sama dengan Beranda)

/** Pilihan tampilan episode diingat selama aplikasi hidup (seperti epDesc/epGridView di web). */
private object DetailPrefs { var desc = false; var grid = false }

/**
 * Info anime: hero berlatar sampul buram dengan efek parallax, sinopsis, daftar episode (daftar/kotak, urut naik/turun),
 * dan Anime Terkait. Sampul poster tersambung ke kartu asalnya lewat animasi bersama ([from] = asal kartu).
 * Tombol Tonton & ketuk episode menunggu pemutar (tahap 6); Simpan, lonceng, dan komentar lewat supabase/nn-social.sql.
 */
@Composable
fun DetailScreen(id: Int, from: String, category: ContentCategory = ContentCategory.ANIME, sourceId: String = "", onBack: () -> Unit, preset: Anime? = null) {
    // belum tayang: halaman Segera Tayang, yang berganti sendiri ke sini (dengan [preset]) setelah episodenya ada di sumber streaming
    if (preset == null && com.ninonime.app.data.SoonStore.isSoon(id, sourceId)) { SoonDetail(id, from, onBack); return }
    if (preset != null) remember(id) { if (AnimeCache.get(id)?.sourceKey.isNullOrEmpty()) AnimeCache.put(preset) }
    val open = LocalOpenAnime.current
    // halaman dipulihkan setelah aplikasi dimatikan sistem: cache RAM kosong → ambil sumber & kunci judul dari riwayat/favorit di HP
    remember(id) { if (AnimeCache.get(id) == null) com.ninonime.app.data.storedAnime(id)?.let { AnimeCache.put(it) } }
    var a by remember(id) { mutableStateOf(AnimeCache.get(id)) }
    var full by remember(id) { mutableStateOf(false) }
    var err by remember(id) { mutableStateOf<String?>(null) }
    var eps by remember(id) { mutableStateOf<List<EpInfo>>(emptyList()) }
    var thumbs by remember(id) { mutableStateOf<Map<Int, String>>(emptyMap()) }
    var related by remember(id) { mutableStateOf<List<Anime>?>(null) }
    var kick by remember(id) { mutableIntStateOf(0) }
    var desc by remember { mutableStateOf(DetailPrefs.desc) }
    var grid by remember { mutableStateOf(DetailPrefs.grid) }
    var epSearch by remember(id) { mutableStateOf(false) }      // kotak cari episode terbuka
    var epQ by remember(id) { mutableStateOf("") }
    var batch by remember(id) { mutableStateOf(false) }                       // mode pilih banyak episode (Unduh Batch)
    var sel by remember(id) { mutableStateOf<Set<Int>>(emptySet()) }
    var askBatch by remember(id) { mutableStateOf(false) }

    LaunchedEffect(id, kick) {
        err = null
        val hadKey = AnimeCache.get(id)?.sourceKey.orEmpty().isNotEmpty()
        // semua lewat lapisan sumber (data/source/SourceRegistry): sumber judul ditentukan sourceId/kategori, kuncinya dari AnimeCache
        runCatching { SourceRegistry.infoFor(id, category, sourceId, AnimeCache.get(id)?.sourceKey.orEmpty(), AnimeCache.get(id)?.title.orEmpty()) }
            .onSuccess {
                // sampul dari kartu sudah ada di cache gambar; mengganti ke URL lain membuat poster kosong sesaat (kedip) saat pertama dibuka
                val keep = a?.cover.orEmpty()
                val v = if (keep.isNotEmpty() && it.cover != keep) it.copy(cover = keep) else it
                a = v; full = true; AnimeCache.put(v)
            }
            .onFailure { err = it.message ?: "Gagal memuat info anime." }
        val got = a?.takeIf { full } ?: return@LaunchedEffect
        if (!hadKey) launch { com.ninonime.app.data.Social.registerSource(got) }       // kunci baru ditemukan lewat judul: catat untuk pengguna lain
        launch { runCatching { SourceRegistry.episodes(got) }.onSuccess { eps = it } }
        launch { runCatching { SourceRegistry.thumbs(got) }.onSuccess { thumbs = it } }
        launch { related = runCatching { SourceRegistry.related(got) }.getOrDefault(emptyList()) }
    }

    // animasi masuk bertahap (anIn, seperti web) hanya untuk isi yang tampil saat halaman baru dibuka; yang muncul belakangan (digulir) langsung tampil
    var intro by remember(id) { mutableStateOf(true) }
    LaunchedEffect(id) { delay(1500); intro = false }

    // dibuka dari Hero Banner Hub Drama: fade + zoom-out tipis + blur→tajam (blur hanya Android 12+), sekali per masuk.
    // Penanda selalu dikonsumsi (agar tak bocor) dan wajib cocok dengan from="dh-ban".
    val fromBanner = rememberSaveable(id) { DramaTransition.consumeFromBanner() && from == "dh-ban" }
    var enterDone by rememberSaveable(id) { mutableStateOf(!fromBanner) }
    val enter = remember(id) { Animatable(if (enterDone) 1f else 0f) }
    LaunchedEffect(id) { if (!enterDone) { enter.animateTo(1f, tween(380, easing = FastOutSlowInEasing)); enterDone = true } }
    val enterFx = if (enterDone) Modifier else Modifier.graphicsLayer {
        val p = enter.value
        alpha = p; scaleX = 1.04f - 0.04f * p; scaleY = scaleX
        val r = 16.dp.toPx() * (1f - p)
        renderEffect = if (Build.VERSION.SDK_INT >= 31 && r >= 0.5f) BlurEffect(r, r, TileMode.Decal) else null
    }

    val list = rememberLazyListState()
    // dibuka dari "Komentar" di Beranda: langsung ke ruang komentar anime/episode itu
    val jump = remember(id) { CommentJump.take(id) }
    LaunchedEffect(id, full) {
        if (jump == null || !full) return@LaunchedEffect
        delay(650)                                         // tunggu halaman mendarat & daftar episode terisi
        val n = list.layoutInfo.totalItemsCount
        if (n >= 2) list.animateScrollToItem(n - 2)        // "comments" selalu tepat sebelum "related"
    }

    val density = LocalDensity.current
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    // jarak gulir hero (px); setelah hero lewat dianggap sangat jauh. Dibaca di fase gambar → tanpa komposisi ulang tiap frame
    val off = { if (list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset.toFloat() else 100_000f }
    val solid by remember { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > with(density) { 260.dp.toPx() } } }
    val barA = animateFloatAsState(if (solid) 1f else 0f, tween(250), label = "detailBar")

    // poster halaman ini besar: sampul yang lebih tajam dicari setelah halamannya mendarat
    val here = LocalContext.current
    LaunchedEffect(a?.id, full) { val x = a; if (x != null && full) { delay(500); com.ninonime.app.ui.cover.SharpCovers.want(here, listOf(x)) } }

    val tone = rememberPageTone(a)
    androidx.compose.runtime.CompositionLocalProvider(com.ninonime.app.ui.common.LocalPageTone provides tone) {
    Box(Modifier.fillMaxSize().background(tone.back).then(enterFx)) {   // latar di luar layer: tidak ikut transparan
        val cur = a
        when {
            // Drama masih "Coming Soon" (build global): judul Drama lama dari Riwayat/Favorit/tautan tidak bisa dibuka
            com.ninonime.app.data.source.drama.DramaConfig.teaser && (category == ContentCategory.DRAMA || a?.category == ContentCategory.DRAMA) -> ComingSoonScreen(onBack)
            // sakelar 18+ mati: judul 18+ tidak boleh tampil sama sekali
            (category == ContentCategory.MATURE || cur?.category == ContentCategory.MATURE) && !com.ninonime.app.data.MatureMode.show ->
                ErrorBox("Konten 18+ sedang dimatikan.\nNyalakan dulu di Akun.", mascot = false) { onBack() }
            cur == null && err != null -> ErrorBox(err.orEmpty(), mascot = category != ContentCategory.MATURE) { kick++ }
            cur == null -> HeroSkeleton(top)
            else -> {
                val isDrama = cur.category == ContentCategory.DRAMA
                // DRAMA: nomor episode = kode season (S2E5 = 2005), jadi daftar diambil dari kode sumber, bukan 1..total
                val dramaCodes = remember(eps) { eps.map { it.n }.distinct().sorted() }
                // episode tersimpan offline (Batch Offline) ikut tampil di daftar meski sumber online belum memilikinya
                val offlineEps = if (isDrama || cur.category == ContentCategory.MATURE) emptyList()
                    else com.ninonime.app.data.download.Downloads.items
                        .filter { it.animeId == cur.id && it.category != ContentCategory.MATURE.name }
                        .map { it.episode }.filter { it > 0 }.distinct().sorted()
                val total = if (isDrama) dramaCodes.size
                    else com.ninonime.app.data.download.OfflineEpisodes.total(airedCount(cur, eps.size), offlineEps)
                val groups = remember(dramaCodes) { if (isDrama) SeasonLogic.group(dramaCodes) else emptyList() }
                val single = isDrama && SeasonLogic.isSingle(cur.type, dramaCodes.size)   // Movie: satu item putar, tanpa daftar episode
                val lastCode = if (isDrama) dramaCodes.lastOrNull() else total
                val lastSeen = remember(cur.id, WatchHistory.entries) { WatchHistory.entries.firstOrNull { it.animeId == cur.id }?.episode }
                var season by remember(cur.id, groups) { mutableStateOf(SeasonLogic.initialSeason(groups, lastSeen)) }
                val epMap = remember(eps) { eps.associateBy { it.n } }
                val now = remember(cur, eps) { System.currentTimeMillis() }
                val tamat = statusName(cur) == "Tamat"
                // waktu tayang tiap episode: rumus jadwal yang sama dengan Beranda, kalau tidak ada pakai tanggal dari sumber
                fun airOf(n: Int): Long? = epAirTime(cur, n, epMap[n]?.aired)
                fun ageOf(n: Int): Long? = airOf(n)?.let { (now - it) / 3_600_000L }?.takeIf { it >= 0 }
                fun freshOf(n: Int): Boolean = (ageOf(n) ?: Long.MAX_VALUE) < 24
                // episode yang sudah terunduh / sedang antre dilewati di mode batch
                fun skipOf(n: Int): Boolean = com.ninonime.app.data.download.Downloads.item(cur.id, n) != null || com.ninonime.app.data.download.Downloads.job(cur.id, n) != null
                fun toggleSel(n: Int) { if (!skipOf(n)) sel = if (n in sel) sel - n else sel + n }
                // cari episode: angka = tepat episode itu ("1" hanya episode 1, "12" hanya episode 12); selain angka = potongan judul dari sumber
                val nums = remember(total, desc, epQ, epMap, dramaCodes, season, groups, offlineEps) {
                    val q = epQ.trim().lowercase().removePrefix("episode").removePrefix("eps").removePrefix("ep").trim()
                    val base = if (!isDrama) com.ninonime.app.data.download.OfflineEpisodes.merge(airedCount(cur, eps.size), offlineEps)
                    else if (SeasonLogic.isFlat(groups)) dramaCodes else dramaCodes.filter { EpCode.season(it) == season }
                    // angka dicocokkan dengan nomor di dalam season (S2 E5 → "5")
                    fun numOf(n: Int) = (if (isDrama) EpCode.no(n) else n).toString()
                    base.let { if (desc) it.asReversed() else it }
                        .let { all -> if (q.isEmpty()) all else all.filter { n -> if (q.all { it.isDigit() }) numOf(n) == q.trimStart('0') else epMap[n]?.title.orEmpty().lowercase().contains(q) } }
                }
                val phone = com.ninonime.app.ui.cover.phoneLayout()
                var synOpen by remember(id) { mutableStateOf(false) }
                // Tab EPISODE / KARAKTER & STAFF / SOUNDTRACK: hanya untuk Anime & Donghua (Drama bukan dari MAL; 18+ tidak boleh memanggil layanan luar)
                val tabsOn = cur.category == ContentCategory.ANIME || cur.category == ContentCategory.DONGHUA
                var tab by rememberSaveable(id) { mutableStateOf(DetailTab.EPISODE) }
                val extras = remember(id) { DetailExtras() }
                val tabScope = rememberCoroutineScope()
                // "Lanjut ke Manga": dicari setelah halamannya tampil, dan tidak pernah menahan info maupun daftar episode
                val manga = remember(id) { MangaNext() }
                val mangaOn = tabsOn && full && com.ninonime.app.data.komik.KomikConfig.open
                LaunchedEffect(mangaOn, cur.id) { if (mangaOn) { delay(700); extras.loadRelations(cur) } }
                LaunchedEffect(mangaOn, extras.manga) { if (mangaOn) manga.load(cur, extras) }
                // data tab lain dimuat saat tabnya dibuka (lazy), jadi tab EPISODE tetap instan
                LaunchedEffect(tab, tabsOn, cur.id) {
                    if (!tabsOn) return@LaunchedEffect
                    when (tab) {
                        DetailTab.CAST -> extras.loadCast(cur); DetailTab.OST -> extras.loadThemes(cur)
                        DetailTab.SEASON -> extras.loadRelations(cur); DetailTab.COVER -> extras.loadPictures(cur); DetailTab.EPISODE -> Unit
                    }
                }
                // lagu OP/ED berhenti saat tab SOUNDTRACK ditinggalkan / halaman ditutup, dan dijeda saat aplikasi ke latar belakang
                DisposableEffect(tab) { onDispose { if (tab == DetailTab.OST) com.ninonime.app.ui.player.ThemeAudio.stop() } }
                val lifeOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
                DisposableEffect(lifeOwner) {
                    val ob = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) com.ninonime.app.ui.player.ThemeAudio.pause() }
                    lifeOwner.lifecycle.addObserver(ob)
                    onDispose { lifeOwner.lifecycle.removeObserver(ob) }
                }
                val onEpisodes = !tabsOn || tab == DetailTab.EPISODE
                // ketuk kartu relasi → langsung buka Info anime itu (dicari diam-diam di sumber yang sama; spinner di kartu selama mencari)
                var openingId by remember(id) { mutableIntStateOf(0) }
                val goOpen = { r: RelatedAnime ->
                    openingId = r.id
                    tabScope.launch {
                        val target = try { AnimeExtras.resolveRelated(cur, r) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { null }
                        openingId = 0
                        if (target != null) open(target, "rel") else com.ninonime.app.ui.common.NnToast.show("Anime ini belum tersedia di aplikasi.")
                    }
                    Unit
                }
                // di luar daftar: di dalamnya keadaan ini hilang tiap kali tombolnya digulir keluar, lalu animasi hatinya terputar lagi
                val saveHere = if (com.ninonime.app.ui.cover.phoneLayout() && cur.category != ContentCategory.MATURE) rememberSaveState(cur.id) else null
                val shownAt = remember(tab, extras.castState, extras.mode, extras.themesState, extras.relState, extras.picsState) { android.os.SystemClock.uptimeMillis() }
                androidx.compose.runtime.CompositionLocalProvider(LocalShownAt provides shownAt) {
                LazyColumn(
                    state = list, modifier = Modifier.fillMaxSize().imePadding(),      // menyusut saat keyboard muncul (kolom balas tetap terlihat)
                    contentPadding = PaddingValues(bottom = 120.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item(key = "hero") { Hero(cur, coverKey(id, from), top, off, intro, !full) }
                    item(key = "cta") {
                        Column(Modifier.padding(horizontal = SIDE), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            if (err != null) Text(
                                if (err == SourceRegistry.NOT_FOUND_MSG) err.orEmpty() else "Info lengkapnya gagal dimuat. Ketuk untuk coba lagi.", color = Nn.RedT, style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.clickable { kick++ },
                            )
                            // lanjut dari episode terakhir di Riwayat (18+: selalu dari episode 1, riwayatnya terpisah & tanpa posisi)
                            val last = if (isDrama) lastSeen?.takeIf { it in dramaCodes } else lastSeen?.takeIf { it in 1..total }
                            val first = if (isDrama) dramaCodes.firstOrNull() ?: 1 else 1
                            // "episode 3" untuk nomor biasa, "S2 · E5" untuk Drama bersesi
                            fun ctaEp(c: Int) = if (isDrama && EpCode.season(c) > 0) EpCode.short(cur.category, c) else EpisodeMerge.label(epMap[c]?.noText.orEmpty(), "episode ${EpCode.short(cur.category, c)}")
                            val ctaText = when {
                                single -> if (last != null) "Lanjutkan film" else "Putar film"
                                last != null -> "Lanjutkan ${ctaEp(last)}"
                                else -> "Tonton ${ctaEp(first)}"
                            }
                            PlayButton(ctaText, Modifier.anIn(260, intro), enabled = total > 0) {
                                PlayerHost.open(cur, last ?: first, total, epMap)
                            }
                            val listable = full && com.ninonime.app.data.AnimeLists.fits(cur); val listed = rememberListed(cur); var listing by remember(id) { mutableStateOf(false) }
                            if (listing) ListPickSheet(cur) { listing = false }
                            if (phone && cur.category != ContentCategory.MATURE) {
                                val save = saveHere ?: rememberSaveState(cur.id)
                                val batchOn = { batch = !batch; sel = emptySet() }
                                InfoActionRow(
                                    listOfNotNull(
                                        InfoAction(if (batch) "Batal pilih" else "Unduh batch", on = batch, enabled = total > 0 || batch, draw = { BatchIcon(batch) }, onClick = batchOn),
                                        saveAction(save, cur),
                                        if (listable) InfoAction("Koleksi", "layers", listed) { listing = true } else null,
                                        // lonceng hanya untuk Anime/Donghua; Drama tidak punya pengecek episode
                                        if (com.ninonime.app.data.notifyAllowed(cur.category)) InfoAction(if (save.st.notify) "Notif aktif" else "Beri tahu", "bell", save.st.notify, fx = com.ninonime.app.ui.common.ReactKind.BELL) { save.toggleBell(cur) } else null,
                                        if (manga.rel != null) mangaAction(manga) else null,
                                    ),
                                    Modifier.anIn(280, intro),
                                )
                                if (manga.rel != null) manga.note?.let { Text(it, color = Nn.Mu, fontSize = 12.sp, lineHeight = 17.sp) }
                                PlainSynopsis(cur.synopsis, synOpen, Modifier.anIn(300, intro)) { synOpen = !synOpen }
                            } else {
                                // Unduh Batch: nonaktif untuk konten 18+ (isolasi 18+ hanya di RAM)
                                // Drama: sebaris dengan Simpan dan selalu tampil sejak awal (redup sampai episode termuat), jadi tata letak tidak bergeser
                                if (cur.category != ContentCategory.MATURE && !isDrama && total > 0) BatchButton(batch, Modifier.anIn(270, intro)) { batch = !batch; sel = emptySet() }
                                val dramaBatch: (@Composable RowScope.() -> Unit)? =
                                    if (isDrama) ({ BatchButton(batch, Modifier.weight(1f), compact = true, enabled = total > 0 || batch) { batch = !batch; sel = emptySet() } }) else null
                                // 18+: Favorit lokal saja (tidak ke nn_saved, tanpa lonceng)
                                if (cur.category == ContentCategory.MATURE) MatureSaveBar(cur, Modifier.anIn(280, intro)) else SaveBar(cur, Modifier.anIn(280, intro), extra = dramaBatch)
                                if (listable) ListButton(listed, Modifier.anIn(285, intro)) { listing = true }
                                if (manga.rel != null) MangaNextButton(manga)
                                Synopsis(cur.synopsis, synOpen, Modifier.anIn(300, intro)) { synOpen = !synOpen }
                            }
                        }
                    }
                    val archive: () -> Unit = {
                        if (onEpisodes && !isDrama && cur.category != ContentCategory.MATURE) item(key = "archive_batch") { AlqanimeBatchSection(cur, Modifier.padding(horizontal = SIDE)) }
                    }
                    if (!phone) archive()
                    if (tabsOn) item(key = "tabs") { DetailTabBar(tab, { tab = it }, Modifier.padding(horizontal = SIDE)) }
                    if (phone) archive()          // di bawah tab, supaya baris tab tidak terdorong ke luar layar
                    if (!single && onEpisodes) item(key = "eph") {
                        Row(Modifier.fillMaxWidth().padding(horizontal = SIDE).padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                buildAnnotatedString {
                                    append("Episode "); withStyle(SpanStyle(color = Nn.Mu, fontWeight = FontWeight.SemiBold)) { append("($total)") }
                                },
                                style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SquareBtn("search", epSearch, "Cari episode") { epSearch = !epSearch; if (!epSearch) epQ = "" }
                                SquareBtn(if (grid) "list" else "grid", false, if (grid) "Tampilan daftar" else "Tampilan kotak") { grid = !grid; DetailPrefs.grid = grid }
                                SquareBtn("sort", desc, if (desc) "Episode terbaru di atas. Ketuk untuk membalik" else "Episode pertama di atas. Ketuk untuk membalik") { desc = !desc; DetailPrefs.desc = desc }
                            }
                        }
                    }
                    if (!single && onEpisodes && !SeasonLogic.isFlat(groups)) item(key = "seasons") {
                        com.ninonime.app.ui.common.SeasonChips(groups, season, { season = it }, Modifier.padding(horizontal = SIDE))
                    }
                    if (!single && onEpisodes && epSearch && total > 0) item(key = "esearch") {
                        com.ninonime.app.ui.common.NnField(
                            "", epQ, { if (it.length <= 40) epQ = it }, Modifier.fillMaxWidth().padding(horizontal = SIDE).padding(top = 2.dp),
                            placeholder = "Cari nomor atau judul episode",
                        )
                    }
                    if (tabsOn && tab == DetailTab.CAST) castItems(extras, SIDE) { tabScope.launch { extras.refresh(cur, DetailTab.CAST) } }
                    if (tabsOn && tab == DetailTab.OST) soundtrackItems(extras, cur.cover, SIDE) { tabScope.launch { extras.refresh(cur, DetailTab.OST) } }
                    if (tabsOn && tab == DetailTab.SEASON) seasonItems(extras, openingId, SIDE, goOpen) { tabScope.launch { extras.refresh(cur, DetailTab.SEASON) } }
                    if (tabsOn && tab == DetailTab.COVER) coverItems(extras, SIDE) { tabScope.launch { extras.refresh(cur, DetailTab.COVER) } }
                    when {
                        single || !onEpisodes -> Unit
                        total > 0 && nums.isEmpty() -> item(key = "enone") { Text("Episode \"${epQ.trim()}\" tidak ditemukan.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = SIDE)) }
                        total == 0 -> item(key = "eempty") { Text("Belum ada episode.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = SIDE)) }
                        grid -> itemsIndexed(nums.chunked(GRID_COLS), key = { ri, r -> "g${r.first()}_$ri" }) { ri, row ->
                            Row(Modifier.fillMaxWidth().padding(horizontal = SIDE), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                row.forEachIndexed { ci, n -> EpCell(cur, n, epMap[n], freshOf(n), Modifier.weight(1f).anIn(min(ri * GRID_COLS + ci, 24) * 18, intro, 400), batch, n in sel, skipOf(n)) { if (batch) toggleSel(n) else PlayerHost.open(cur, n, total, epMap) } }
                                repeat(GRID_COLS - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                        else -> itemsIndexed(nums, key = { idx, n -> "e${n}_$idx" }) { i, n ->
                            EpRowItem(cur, n, epMap[n], thumbs[n] ?: cur.cover, airOf(n), ageOf(n), last = tamat && n == lastCode, modifier = Modifier.anIn(min(i, 16) * 35, intro, 400).padding(horizontal = SIDE), batch = batch, picked = n in sel, skip = skipOf(n)) {
                                if (batch) toggleSel(n) else PlayerHost.open(cur, n, total, epMap)
                            }
                        }
                    }
                    if (cur.studios.isNotEmpty()) item(key = "studio") {
                        Text(
                            "Studio: " + cur.studios.joinToString(", ") + if (cur.duration.isNotEmpty()) " · ${cur.duration}" else "",
                            style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = SIDE),
                        )
                    }
                    // 18+: tanpa Komentar publik / Diskusi
                    if (cur.category != ContentCategory.MATURE) item(key = "comments") { CommentSection(cur, total, Modifier.padding(horizontal = SIDE), startRoom = jump ?: 0) }
                    item(key = "related") { RelatedSection(related) { open(it, "rel") } }
                }
                }
                if (batch) {
                    val pickable = (if (isDrama) dramaCodes else (1..total).toList()).filter { !skipOf(it) }
                    BatchBar(
                        sel.size, pickable.isNotEmpty() && sel.size >= pickable.size,
                        onAll = { sel = if (sel.size >= pickable.size) emptySet() else pickable.toSet() },
                        onCancel = { batch = false; sel = emptySet() },
                        onDownload = { askBatch = true },
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
                if (askBatch) BatchDialog(cur, sel.sorted().map { it to (epMap[it]?.key.orEmpty()) }, { askBatch = false }) { askBatch = false; batch = false; sel = emptySet() }
            }
        }
        TopBar(a?.title.orEmpty(), barA, onBack) { a?.takeIf { it.category != ContentCategory.MATURE }?.let { ShareTool(if (full) com.ninonime.app.data.TitleShare.of(it) else null, it.title, it.cover, barA) } }
    }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Hero: latar sampul buram bergeser setengah kecepatan gulir (parallax), poster bergeser lebih lambat & memudar saat tergulir.
// ---------------------------------------------------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Hero(a: Anime, key: String, top: Dp, off: () -> Float, intro: Boolean, loading: Boolean = false) {
    // tinggi hero dijaga mulus: selagi info lengkap dimuat, baris yang belum ada diberi penanda kosong supaya latar tidak "turun" saat data tiba
    Box(Modifier.fillMaxWidth().clipToBounds().animateContentSize(tween(260))) {
        // hanya gambar yang bergeser/membesar (parallax kuat: latar hanya bergerak ±15% dari kecepatan gulir); gradasi pelebur di bawah TIDAK ikut diskala,
        // supaya ujung bawah hero selalu tepat menyatu dengan warna halaman (tanpa garis tepi)
        Backdrop(
            a, Modifier.matchParentSize().graphicsLayer {
                val o = off()
                translationY = o * 0.85f
                val z = 1.3f + (o / 900f).coerceIn(0f, 0.22f)
                scaleX = z; scaleY = z; transformOrigin = TransformOrigin(0.5f, 0f)
            },
        )
        Box(Modifier.matchParentSize().background(com.ninonime.app.ui.common.LocalPageTone.current.fade))
        Column(
            Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = top + 70.dp, bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.graphicsLayer { val o = off(); translationY = o * 0.3f; alpha = (1f - o / 700f).coerceIn(0f, 1f) }) { Poster(a, key) }
            Spacer(Modifier.height(2.dp))
            Text(a.title, style = MaterialTheme.typography.titleLarge.copy(fontSize = 21.sp, lineHeight = 27.sp), textAlign = TextAlign.Center, modifier = Modifier.anIn(100, intro))
            if (a.alt.isNotEmpty()) Text(a.alt, style = MaterialTheme.typography.bodySmall, color = Nn.Mu, textAlign = TextAlign.Center)
            val parts = listOfNotNull(
                a.studios.firstOrNull()?.let { it to true }, a.type.ifEmpty { null }?.let { it to false },
                statusName(a).ifEmpty { null }?.let { it to false }, fmtDate(a.from).ifEmpty { null }?.let { it to false },
            )
            if (loading && parts.isEmpty()) Box(Modifier.padding(vertical = 1.dp).size(220.dp, 16.dp).clip(CircleShape).background(Color(0x14FFFFFF)))
            if (parts.isNotEmpty()) Text(
                buildAnnotatedString {
                    parts.forEachIndexed { i, (t, studio) ->
                        if (i > 0) withStyle(SpanStyle(color = Nn.Mu.copy(alpha = 0.6f))) { append("  |  ") }
                        if (studio) withStyle(SpanStyle(color = Nn.Gold, fontWeight = FontWeight.Bold)) { append(t) } else append(t)
                    }
                },
                fontSize = 12.5.sp, color = Nn.Soft, textAlign = TextAlign.Center, lineHeight = 18.sp, modifier = Modifier.anIn(160, intro),
            )
            if (loading && a.genres.isEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(64, 78, 58).forEach { w -> Box(Modifier.size(w.dp, 25.dp).clip(CircleShape).background(Color(0x14FFFFFF))) }
            }
            if (a.genres.isNotEmpty()) FlowRow(Modifier.anIn(220, intro), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val openCat = com.ninonime.app.ui.common.LocalOpenCategory.current
                a.genres.take(5).forEach { g ->
                    val page = genrePage(a.category, g)
                    Text(
                        g, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.Tx,
                        modifier = Modifier.clip(CircleShape).background(Color(0x14FFFFFF)).border(1.dp, Color(0x1AFFFFFF), CircleShape)
                            .then(if (page != null) Modifier.clickable { openCat(page.first, page.second, page.third) } else Modifier).padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            if (statusName(a) != "Tamat") wibSlot(a.bc)?.let { s ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Icon(NnIcons.get("clock", 2f), null, tint = Nn.Ok, modifier = Modifier.size(12.dp))
                    Text("Tayang tiap ${DAYS_ID[s.day]} ${hhmm(s.min)} WIB", fontSize = 11.5.sp, color = Nn.Ok)
                }
            }
        }
    }
}

/** Gradasi halus ke warna halaman: gelap merata di atas, lalu melebur lewat banyak titik berhenti (kurva mulus) sehingga tidak ada garis tepi. */

/** Sampul buram sungguhan: diminta kecil lalu diberi blur (Android 12+ lewat RenderEffect; di bawahnya tetap buram karena ukuran kecil). */
@Composable
internal fun Backdrop(a: Anime, modifier: Modifier) {
    val ctx = LocalContext.current
    val model: Any? = if (BuildConfig.DEMO_DATA) R.drawable.demo_cover else uprightCover(a, sharp = false).ifEmpty { null }
    Box(modifier.background(Nn.S1)) {
        if (model != null) AsyncImage(
            model = ImageRequest.Builder(ctx).data(model).size(48, 68).build(), contentDescription = null,
            modifier = Modifier.fillMaxSize().blur(22.dp, BlurredEdgeTreatment.Unbounded), contentScale = ContentScale.Crop, filterQuality = FilterQuality.Low,
            colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1.4f) }),
        )
    }
}

/** Poster kepala halaman: di HP sedikit lebih kecil supaya tab EPISODE terlihat tanpa menggulir jauh. */
@Composable
private fun posterSize(): Modifier = if (com.ninonime.app.ui.cover.phoneLayout()) Modifier.size(156.dp, 234.dp) else Modifier.size(186.dp, 279.dp)

@Composable
private fun Poster(a: Anime, key: String) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        Modifier.sharedCover(key).then(posterSize())
            .shadow(24.dp, shape, ambientColor = Color.Black, spotColor = Color.Black).clip(shape).background(Nn.S2)
            .border(1.dp, Color(0x14FFFFFF), shape),
    ) {
        // datang dari kartu 10 Hot Anime (sampulnya di-zoom 1,24): gambar mengecil 1,24 → 1,0 selama terbang, jadi menyambung dengan kartu
        val zoom = rememberFlyZoom(key, if (key.startsWith("cover/hot/")) CARD_ZOOM else 1f, onCard = false)
        PosterImage(uprightCover(a), a.title, Modifier.fillMaxSize().graphicsLayer { scaleX = zoom.value; scaleY = zoom.value })
        // seperti versi web: yang terbang hanya gambar sampul; lencana skor muncul setelah poster mendarat, hilang cepat saat kembali
        val anim = LocalAnimScope.current
        val landed = anim == null || (anim.transition.currentState == EnterExitState.Visible && anim.transition.targetState == EnterExitState.Visible)
        val badge = animateFloatAsState(if (landed) 1f else 0f, if (landed) tween(300, delayMillis = 40) else tween(90), label = "posterBadge")
        val t = fmtScore(a.score)
        if (t.isNotEmpty()) Row(
            Modifier.align(Alignment.TopEnd).padding(10.dp).graphicsLayer { alpha = badge.value }.clip(RoundedCornerShape(10.dp)).background(Color(0xCC0B1018)).padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(NnIcons.get("star", 2f), null, tint = Nn.Gold, modifier = Modifier.size(12.dp))
            Text(t, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Tx)
        }
    }
}

@Composable
internal fun HeroSkeleton(top: Dp) {
    Column(Modifier.fillMaxWidth().padding(top = top + 70.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(posterSize().clip(RoundedCornerShape(18.dp)).background(Nn.S1))
        Box(Modifier.fillMaxWidth(0.7f).height(18.dp).clip(RoundedCornerShape(9.dp)).background(Nn.S1))
        Box(Modifier.fillMaxWidth(0.45f).height(14.dp).clip(RoundedCornerShape(7.dp)).background(Nn.S1))
    }
}

@Composable
internal fun ErrorBox(msg: String, mascot: Boolean = true, onRetry: () -> Unit) {
    if (mascot) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { com.ninonime.app.ui.common.MascotNote("Belum bisa dimuat", msg, failed = true, action = "Coba lagi", onAction = onRetry) }; return }
    Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(msg, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
        Text(
            "Coba lagi", color = Nn.Tx, style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(top = 14.dp).clip(RoundedCornerShape(14.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(14.dp)).clickable(onClick = onRetry).padding(horizontal = 22.dp, vertical = 12.dp),
        )
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Bilah atas: tombol kembali melayang; setelah hero lewat, latar menjadi pekat dan judul muncul.
// ---------------------------------------------------------------------------------------------------------------------

@Composable
internal fun TopBar(title: String, barA: State<Float>, onBack: () -> Unit, tool: @Composable () -> Unit = {}) {
    val tone = com.ninonime.app.ui.common.LocalPageTone.current
    Box(Modifier.fillMaxWidth().drawBehind { drawRect(tone.back.copy(alpha = .97f), alpha = barA.value); drawRect(tone.line, topLeft = Offset(0f, size.height - 1f), size = Size(size.width, 1f), alpha = barA.value) }) {
        Row(Modifier.statusBarsPadding().padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            BarTool("back", "Kembali", barA, onClick = onBack)
            Text(
                title, style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp), maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).graphicsLayer { alpha = barA.value; translationY = (1f - barA.value) * 6.dp.toPx() },
            )
            tool()
        }
    }
}

/** Tombol di bilah atas: berlatar gelap selagi melayang di atas sampul, polos begitu bilahnya pekat. */
@Composable
private fun BarTool(icon: String, label: String, barA: State<Float>, busy: Boolean = false, onClick: () -> Unit) = Box(
    Modifier.size(42.dp).drawBehind { drawRoundRect(Color(0x730B1018), cornerRadius = CornerRadius(14.dp.toPx()), alpha = 1f - barA.value) }
        .clip(RoundedCornerShape(14.dp)).clickable(enabled = !busy, onClick = onClick),
    contentAlignment = Alignment.Center,
) {
    if (busy) CircularProgressIndicator(Modifier.size(19.dp), color = Nn.Tx, strokeWidth = 2.dp) else Icon(NnIcons.get(icon, 2f), label, tint = Nn.Tx, modifier = Modifier.size(22.dp))
}

/** Bagikan di kanan atas; tetap ada di bilah judul saat halamannya digulir. [ref] null = infonya belum termuat. */
@Composable
internal fun ShareTool(ref: com.ninonime.app.data.TitleRef?, title: String, cover: String, barA: State<Float>) {
    val (busy, go) = rememberShare(ref, title, cover)
    BarTool("send", "Bagikan", barA, busy, go)
}

// ---------------------------------------------------------------------------------------------------------------------
// Isi
// ---------------------------------------------------------------------------------------------------------------------

@Composable
private fun PlayButton(label: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp); val tone = com.ninonime.app.ui.common.LocalPageTone.current; val ink = if (enabled) tone.onButton else Color.White
    Row(
        modifier.fillMaxWidth().clip(shape).background(if (enabled) tone.button else Nn.S2).clickable(enabled = enabled, onClick = onClick).padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(NnIcons.get("play", 2f), null, tint = ink, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = ink)
    }
}

@Composable
private fun Synopsis(text: String, open: Boolean, modifier: Modifier = Modifier, onToggle: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    val body = text.ifBlank { "Belum ada sinopsis." }
    Column(
        modifier.fillMaxWidth().clip(shape).background(com.ninonime.app.ui.common.LocalPageTone.current.card).border(1.dp, com.ninonime.app.ui.common.LocalPageTone.current.line, shape).padding(horizontal = 16.dp, vertical = 14.dp).animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Sinopsis", style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp))
        Text(body, fontSize = 13.sp, lineHeight = 21.sp, color = Nn.Mu, maxLines = if (open) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis)
        if (body.length > 220) Row(Modifier.clickable(onClick = onToggle), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(if (open) "Sembunyikan" else "Lihat selengkapnya", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Nn.RedT)
            Icon(NnIcons.get("chev", 2.2f), null, tint = Nn.RedT, modifier = Modifier.size(14.dp).rotate(if (open) -90f else 90f))
        }
    }
}

@Composable
private fun SquareBtn(icon: String, on: Boolean, label: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp); val tone = com.ninonime.app.ui.common.LocalPageTone.current
    Box(
        Modifier.size(38.dp).clip(shape).background(tone.card).border(1.dp, if (on) Nn.RedT.copy(alpha = 0.45f) else tone.line, shape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(NnIcons.get(icon, 2f), label, tint = if (on) Nn.RedT else Nn.Tx, modifier = Modifier.size(17.dp)) }
}

/** Label episode khusus (OVA, Special, atau desimal dari [EpInfo.noText]) atau label nomor biasa. */
internal fun epDisplayLabel(category: ContentCategory, n: Int, info: EpInfo?, short: Boolean = false): String =
    EpisodeMerge.label(info?.noText.orEmpty(), if (short) EpCode.eps(category, n) else EpCode.label(category, n))

/**
 * Satu baris episode: gambar kecil 16:9, judul + label (NEW bila tayang < 24 jam, TAMAT pada episode terakhir anime yang tamat),
 * tanggal tayang di bawahnya, dan di kanan sudah berapa lama rilis (hanya bila bukan NEW). Aturan sama dengan baris episode Beranda.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EpRowItem(a: Anime, n: Int, info: EpInfo?, thumb: String, airMs: Long?, ageH: Long?, last: Boolean, modifier: Modifier = Modifier, batch: Boolean = false, picked: Boolean = false, skip: Boolean = false, onPlay: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    val fresh = ageH != null && ageH < 24
    val label = epDisplayLabel(a.category, n, info)
    val t = info?.title.orEmpty().takeIf { it.isNotEmpty() && !Regex("^episode\\s*\\d+$", RegexOption.IGNORE_CASE).matches(it) && !it.equals(label, true) }.orEmpty()
    val sub = listOf(t, airMs?.let { fmtDateMs(it) }.orEmpty()).filter { it.isNotEmpty() }.joinToString(" · ")
    Row(
        modifier.fillMaxWidth().clip(shape).background(com.ninonime.app.ui.common.LocalPageTone.current.card).border(1.dp, com.ninonime.app.ui.common.LocalPageTone.current.line, shape).clickable(onClick = onPlay).padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(118.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(11.dp)).background(Nn.S2)) {
            CoverImage(thumb, a.title, Modifier.fillMaxSize())
            Box(
                Modifier.align(Alignment.BottomEnd).padding(6.dp).size(26.dp).clip(CircleShape).background(Color(0xB80B1018)),
                contentAlignment = Alignment.Center,
            ) { Icon(NnIcons.get("play", 2.4f), null, tint = Color.White, modifier = Modifier.size(14.dp)) }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(label, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (EpState.watched(a.id, n)) PinkWatched else Nn.Tx, maxLines = 1, softWrap = false)
                if (fresh) NewTag(9f, Modifier.padding(top = 2.dp))
                if (last) SmallTag("END", Nn.Ok, Color(0x295DD39E), 9f, Modifier.padding(top = 2.dp))
            }
            if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (!fresh && ageH != null) Text("${agoText(ageH)} lalu", fontSize = 11.5.sp, color = Nn.Mu, maxLines = 1, softWrap = false)
            if (batch) BatchMark(picked, skip) else EpDownloadButton(a, n, info, size = 32.dp)
            if (info?.filler == true) Text(
                "Filler", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Gold,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0x26F2B33D)).padding(horizontal = 7.dp, vertical = 3.dp),
            )
        }
    }
}

/** Kotak episode di tampilan grid: "Eps N" di tengah, penanda emas kecil di pojok kanan atas (seperti referensi). */
/** Label kecil seperti NEW / TAMAT di Beranda. */
@Composable
private fun SmallTag(text: String, fg: Color, bg: Color, size: Float, modifier: Modifier = Modifier) = Text(
    text, fontSize = size.sp, lineHeight = (size * 1.25f).sp, fontWeight = FontWeight.Medium, color = fg, maxLines = 1, softWrap = false,
    modifier = modifier.clip(RoundedCornerShape(4.dp)).background(bg).padding(horizontal = 4.dp, vertical = 1.dp),
)
@Composable
private fun NewTag(size: Float, modifier: Modifier = Modifier) = SmallTag("NEW", Color(0xFFE5484D), Color(0x29E5484D), size, modifier)

@Composable
private fun EpCell(a: Anime, n: Int, info: EpInfo?, fresh: Boolean, modifier: Modifier = Modifier, batch: Boolean = false, picked: Boolean = false, skip: Boolean = false, onPlay: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    val label = epDisplayLabel(a.category, n, info, short = true)
    Box(
        modifier.height(44.dp).clip(shape).background(com.ninonime.app.ui.common.LocalPageTone.current.card).border(1.dp, com.ninonime.app.ui.common.LocalPageTone.current.line, shape).clickable(onClick = onPlay),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (EpState.watched(a.id, n)) PinkWatched else Nn.Tx, maxLines = 1)
        if (batch) BatchMark(picked, skip, Modifier.align(Alignment.TopEnd).padding(top = 3.dp, end = 3.dp).size(18.dp))
        else if (fresh) NewTag(8f, Modifier.align(Alignment.TopEnd).padding(top = 3.dp, end = 4.dp)) else Box(Modifier.align(Alignment.TopEnd).padding(top = 5.dp, end = 7.dp).size(7.dp).graphicsLayer { rotationZ = 45f }.clip(RoundedCornerShape(2.dp)).background(Nn.Gold))
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Anime Terkait: rekomendasi MyAnimeList, baris yang bisa digeser. Ketuk → Info anime itu (sampulnya juga beranimasi).
// ---------------------------------------------------------------------------------------------------------------------

@Composable
private fun RelatedSection(items: List<Anime>?, onOpen: (Anime) -> Unit) {
    if (items != null && items.isEmpty()) return
    Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Anime Terkait", style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp), modifier = Modifier.padding(horizontal = SIDE))
        if (items == null) Row(Modifier.padding(horizontal = SIDE), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            repeat(3) { Box(Modifier.width(112.dp).aspectRatio(COVER_RATIO).clip(CoverShape).background(Nn.S1)) }
        } else LazyRow(contentPadding = PaddingValues(horizontal = SIDE), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(items.distinctBy { it.id }, key = { it.id }) { r ->
                Column(Modifier.width(112.dp).clickable { onOpen(r) }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.fillMaxWidth().sharedCover(coverKey(r.id, "rel")).aspectRatio(COVER_RATIO).clip(CoverShape).background(Nn.S2)) {
                        PosterImage(uprightCover(r), r.title, Modifier.fillMaxSize())
                        EpisodeBadge(r, null, null, Modifier.align(Alignment.TopStart).padding(6.dp))
                    }
                    CoverTitle(r.title)
                }
            }
        }
    }
}

/** Halaman genre untuk chip [g] (kind, id, nama): genre di Genre Pilihan memakai halaman yang sama dengan Beranda. null = tidak bisa dibuka (18+). */
private fun genrePage(cat: ContentCategory, g: String): Triple<String, Int, String>? {
    val logic = com.ninonime.app.data.source.GenreLogic
    if (cat == ContentCategory.MATURE || logic.slug(g).isEmpty() || logic.isAdult(g)) return null
    return when (cat) {
        ContentCategory.DRAMA -> Triple(com.ninonime.app.data.source.drama.DramaShelf.GENRE, 0, g)
        ContentCategory.DONGHUA -> Triple(logic.TAG_DONGHUA, 0, g)
        else -> com.ninonime.app.data.GENRE_LIST.firstOrNull { logic.slug(it.name) == logic.slug(g) }?.let { Triple("genre", it.id, it.name) } ?: Triple(logic.TAG, 0, g)
    }
}
