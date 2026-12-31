package com.ninonime.app.ui.komik

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.ui.cover.ComicImage
import com.ninonime.app.ui.cover.ComicItem
import com.ninonime.app.ui.cover.COVER_RATIO
import com.ninonime.app.data.komik.KOMIK_SOURCES
import com.ninonime.app.data.komik.KomikLibrary
import com.ninonime.app.data.komik.KomikApi
import com.ninonime.app.data.komik.KomikChapter
import com.ninonime.app.data.komik.KomikDetail
import com.ninonime.app.data.komik.KomikDownloads
import com.ninonime.app.data.komik.KomikError
import com.ninonime.app.data.komik.KomikItem
import com.ninonime.app.data.komik.KomikTime
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch

/**
 * Detail komik (mengikuti Ninokuu): hero blur, baris aksi, "Cari di sumber lain", genre, sinopsis, daftar chapter
 * (BARU / TERAKHIR DIBACA / ikon unduh), "Mirip ini", Komentar, dan bar bawah. Pembaca chapter, favorit, notifikasi & komentar
 * disambungkan di Tahap 2; tombolnya sudah ada dan hanya mengubah tampilan.
 */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.animation.ExperimentalAnimationApi::class)
@Composable
fun KomikDetailScreen(src: String, id: String, onBack: () -> Unit, onDownload: () -> Unit, onOpen: (String, String) -> Unit, onChapters: () -> Unit, onRead: (String) -> Unit = {}, watch: WatchLink? = null, onGenre: (String) -> Unit = {}) {
    // detail yang baru saja dibuka disimpan di KomikCache: kembali dari daftar chapter / membuka lagi langsung tampil (posisi gulir ikut utuh)
    var d by remember { mutableStateOf(KomikCache.detail(src, id)) }
    var err by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableStateOf(0) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    // Favorit & lonceng = baris Koleksi di akun (sama dengan web Ninokuu); dimuat sekali, lalu mengikuti KomikLibrary
    val favScope = androidx.compose.runtime.rememberCoroutineScope()
    LaunchedEffect(Unit) { KomikLibrary.refresh() }
    val libRow = KomikLibrary.lib.firstOrNull { it.src == src && it.id == id }
    val fav = libRow != null
    val bell = libRow?.notify == true
    var like by remember(src, id) { mutableStateOf(false) }
    var likeCount by remember(src, id) { mutableStateOf(0) }
    var likeBusy by remember(src, id) { mutableStateOf(false) }
    LaunchedEffect(src, id, com.ninonime.app.data.Supa.session?.userId) {
        val info = runCatching { KomikApi.likeInfo(src, id) }.getOrNull()
        if (info != null) { like = info.liked; likeCount = info.count }
    }
    var similar by remember { mutableStateOf<List<KomikItem>>(emptyList()) }
    var similarByGenre by remember { mutableStateOf(false) }
    var otherSheet by remember { mutableStateOf(false) }
    val now = remember { System.currentTimeMillis() }
    val list = rememberLazyListState()

    LaunchedEffect(src, id, tick) {
        if (tick == 0) KomikCache.detail(src, id)?.let { d = it; return@LaunchedEffect }
        d = null; err = null
        try { d = KomikApi.detail(src, id).also { KomikCache.putDetail(src, id, it) } } catch (e: KomikError) { err = e.message } catch (e: Exception) { err = "Gagal memuat komik." }
    }
    // "Mirip ini": genre pertama seri ini di sumber yang sama (id genre dari daftar filter sumber); bila tidak ada → populer
    LaunchedEffect(d?.id) {
        val x = d ?: return@LaunchedEffect
        val gid = runCatching { KomikApi.filters(src).genres }.getOrNull().orEmpty()
            .firstOrNull { g -> x.tags.any { it.equals(g.name, true) && it.lowercase() !in com.ninonime.app.data.komik.KomikFilters.TYPES } }?.id
        similarByGenre = gid != null
        similar = runCatching { KomikApi.browse(src, sort = "popular", limit = 14, genres = listOfNotNull(gid)).items.filter { it.id != id }.take(12) }.getOrDefault(emptyList())
    }
    val x = d
    val chapters = x?.chapters.orEmpty()
    val first = chapters.lastOrNull()      // chapter paling awal (daftar dari server: terbaru di atas)
    val saved = remember(src, id, KomikDownloads.saved.size) { KomikDownloads.savedChapters(src, id) }
    val readVer = com.ninonime.app.data.komik.KomikReadMarks.version
    LaunchedEffect(d?.id, chapters.size) { com.ninonime.app.data.komik.KomikReadMarks.sync(src, id, chapters) }
    val readIds = com.ninonime.app.data.komik.KomikReadMarks.ids(src, id)
    // terakhir dibaca = riwayat akun (HP, PC, dan web Ninokuu); tanpa akun memakai catatan di HP ini
    val histChNum = KomikLibrary.hist.firstOrNull { it.src == src && it.id == id }?.chapter.orEmpty()
    val lastCh = remember(chapters, histChNum, readVer) { com.ninonime.app.data.komik.KomikReader.last(src, id, chapters)?.id }
    // tombol Bagikan di bilah atas: hanya di HP, susunan tablet tidak berubah
    val phone = com.ninonime.app.ui.cover.phoneLayout()
    val (sharing, share) = com.ninonime.app.ui.screens.rememberShare(remember(src, id, x == null) { if (x == null) null else com.ninonime.app.data.TitleShare.ofComic(src, id) }, x?.title.orEmpty(), x?.cover.orEmpty())
    val openCh = { c: com.ninonime.app.data.komik.KomikChapter -> com.ninonime.app.data.komik.KomikReader.adopt(src, id, c); onRead(c.id) }
    // sumber kebenaran tunggal untuk tombol utama, bar bawah, dan pratinjau TERAKHIR DIBACA
    val resumeChapter = remember(chapters, lastCh) { lastCh?.let { lc -> chapters.firstOrNull { it.id == lc } } }
    // dibuka lewat "Lanjut ke Manga": mulai dari chapter lanjutan animenya, selama belum pernah dibaca
    val startChapter = remember(chapters) { com.ninonime.app.data.MangaStart.of(src, id, chapters) }
    val targetChapter = resumeChapter ?: startChapter ?: first
    val isResume = resumeChapter != null
    val readSoon = {
        val t = targetChapter
        if (t != null) openCh(t) else NnToast.show("Belum ada chapter untuk dibaca.")
    }
    // pratinjau chapter (menurun: terbaru di atas): 3 terbaru di atas + TERAKHIR DIBACA di paling bawah (tanpa duplikat)
    // tablet miring: 12 chapter dalam tiga kolom
    val wide = com.ninonime.app.ui.screens.isWideWindow()
    val rows = remember(chapters, lastCh, wide) { if (wide) widePreview(chapters, lastCh).chunked(WIDE_CHAPTERS) else com.ninonime.app.data.komik.KomikModels.previewChapters(chapters, lastCh).chunked(1) }
    // progres scroll kontinu 0f..1f dari puncak sampai melewati area header (halus, tanpa patah boolean)
    val rawTopBarProgress by remember {
        derivedStateOf {
            if (list.firstVisibleItemIndex > 0) 1f
            else (list.firstVisibleItemScrollOffset / 520f).coerceIn(0f, 1f)
        }
    }
    val topBarProgress by androidx.compose.animation.core.animateFloatAsState(
        targetValue = rawTopBarProgress,
        animationSpec = tween(200, easing = androidx.compose.animation.core.FastOutSlowInEasing),
        label = "topBarProgress",
    )

    Box(Modifier.fillMaxSize().background(Nn.Bg)) {
        // latar blur sampul DIAM di belakang (parallax lembut: bergeser 30% dari gulir kepala), gradasi gelap ke bawah
        if (x != null) Box(
            Modifier.fillMaxWidth().height(420.dp).graphicsLayer {
                val off = if (list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset.toFloat() else 2000f
                translationY = -off * 0.3f
                alpha = (1f - off / 1400f).coerceIn(0.25f, 1f)
            },
        ) {
            KomikCover(x.cover, x.src, x.title, Modifier.fillMaxSize().blur(28.dp).alpha(.6f))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x800B1018), 0.55f to Color(0xD90B1018), 1f to Nn.Bg)))
        }
        when {
            err != null -> Box(Modifier.fillMaxSize().statusBarsPadding().padding(top = 64.dp)) { KomikMessage(err!!, retry = { tick++ }) }
            x == null -> DetailSkeleton()
            else -> {
            val upd = chapters.firstOrNull()?.at?.let { KomikTime.ago(it, now) }.orEmpty()
            val actions: @Composable () -> Unit = {
                Column {
                    // baris aksi: [Mulai baca] [Favorit] [Lonceng] [Like]
                    Row(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(
                            Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(24.dp)).background(Nn.Red).border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(24.dp)).clickable(onClick = readSoon),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(NnIcons.get("play", 2f), null, tint = Color.White, modifier = Modifier.size(ACTION_ICON))
                            Text(if (isResume) "  Lanjut baca" else if (startChapter != null) "  Mulai ch. ${startChapter.ch}" else "  Mulai baca", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                        RoundBtn("heart", "Favorit", 48.dp, on = fav, fx = com.ninonime.app.ui.common.ReactKind.HEART) {
                            if (com.ninonime.app.data.Supa.session == null) { NnToast.show("Masuk dulu supaya favoritmu tersimpan."); return@RoundBtn }
                            favScope.launch {
                                if (fav) runCatching { KomikLibrary.remove(listOf(src to id)) }.onSuccess { NnToast.show("Dihapus dari Favorit") }.onFailure { NnToast.show(it.message ?: "Gagal. Coba lagi.") }
                                else runCatching { KomikLibrary.add(src, id, x.title, x.cover) }.onSuccess {
                                    NnToast.show("Ditambahkan ke Favorit")
                                    // EXP simpan-ke-koleksi dicatat server; muat ulang profil supaya pil "+EXP" langsung muncul (seperti like)
                                    launch { runCatching { com.ninonime.app.data.Account.refreshProfile() } }
                                }.onFailure { NnToast.show(it.message ?: "Gagal. Coba lagi.") }
                            }
                        }
                        RoundBtn("bell", "Notifikasi chapter baru", 48.dp, on = bell, fx = com.ninonime.app.ui.common.ReactKind.BELL) {
                            if (!fav) { NnToast.show("Simpan ke Favorit dulu, baru notifikasinya bisa dinyalakan."); return@RoundBtn }
                            favScope.launch {
                                runCatching { KomikLibrary.setNotify(src, id, !bell) }
                                    .onSuccess { NnToast.show(if (!bell) "Notifikasi chapter baru aktif" else "Notifikasi dimatikan") }
                                    .onFailure { NnToast.show(it.message ?: "Gagal. Coba lagi.") }
                            }
                        }
                        LikeBtn(on = like, count = likeCount) {
                            if (com.ninonime.app.data.Supa.session == null) { NnToast.show("Masuk dulu untuk memberi like."); return@LikeBtn }
                            if (likeBusy) return@LikeBtn
                            val oldLiked = like
                            val oldCount = likeCount
                            val next = !oldLiked
                            likeBusy = true
                            like = next
                            likeCount = (oldCount + if (next) 1 else -1).coerceAtLeast(0)
                            favScope.launch {
                                try {
                                    KomikApi.setLike(src, id, "", x.title, next)
                                    if (next) {
                                        NnToast.show("Kamu menyukai komik ini")
                                        launch {
                                            runCatching { com.ninonime.app.data.Account.refreshProfile() }
                                            runCatching { com.ninonime.app.data.Exp.refresh() }
                                        }
                                    }
                                } catch (e: kotlinx.coroutines.CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    like = oldLiked
                                    likeCount = oldCount
                                    NnToast.show(e.message ?: "Gagal menyimpan like. Coba lagi.")
                                } finally {
                                    likeBusy = false
                                }
                            }
                        }
                    }
                    if (watch != null) AnimeNextButton(src, x.title, watch)
                    PlainBtn("updown", "Cari di sumber lain", Modifier.padding(top = 10.dp).fillMaxWidth()) { otherSheet = true }
                }
            }
            LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 130.dp)) {
                if (wide) item(key = "top") {
                    Column {
                        WideHead(x, chapters.size, upd, onGenre, actions)
                        ChapterTitle(chapters.size, onChapters)
                    }
                } else item(key = "top") {
                    Column(Modifier.statusBarsPadding().padding(top = 66.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            ComicImage(x.src, x.id, x.cover, x.title, Modifier.width(124.dp).aspectRatio(COVER_RATIO).clip(RoundedCornerShape(14.dp)).background(Nn.S2))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    listOf(srcName(src), typeName(x.type)).filter { it.isNotEmpty() }.joinToString(" · "), color = Nn.Soft, fontSize = 10.5.sp,
                                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0x66141B27)).padding(horizontal = 9.dp, vertical = 3.dp),
                                )
                                Text(x.title, color = Nn.Tx, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 24.sp, maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
                                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    val sc = scoreText(x.score, src)
                                    if (sc.isNotEmpty()) Text("★ $sc", color = Nn.Gold, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                    val (st, col) = statusLook(x.status)
                                    if (st.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Box(Modifier.size(7.dp).clip(CircleShape).background(col)); Text(st, color = col, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                                if (x.views.isNotEmpty()) InfoLine("eye", fmtViews(x.views))
                                if (x.publisher.isNotEmpty()) InfoLine("building", x.publisher)
                                if (x.author.isNotEmpty()) InfoLine("user", x.author)
                                Text("${chapters.size} chapter" + if (upd.isNotEmpty()) " · update $upd" else "", color = Nn.Mu, fontSize = 11.5.sp, modifier = Modifier.padding(top = 4.dp))
                            }
                        }
                        actions()
                        if (x.tags.isNotEmpty()) FlowChips(x.tags, Modifier.padding(top = 14.dp), onGenre)
                        if (x.desc.isNotEmpty()) Text(
                            buildAnn("Sinopsis ", x.title, x.desc), color = Nn.Soft, fontSize = 13.sp, lineHeight = 19.sp, maxLines = if (expanded) Int.MAX_VALUE else 5, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 14.dp).clickable { expanded = !expanded },
                        )
                        ChapterTitle(chapters.size, onChapters)
                    }
                }
                items(rows.size, key = { i -> "${rows[i][0].id}_$i" }) { i -> ChapterCells(rows[i], if (wide) WIDE_CHAPTERS else 1) { c -> KomikChapterRow(c, chState(c, now, lastCh, readIds), c.ch in saved, KomikTime.ago(c.at, now)) { openCh(c) } } }
                if (similar.isNotEmpty()) item(key = "similar") {
                    Column {
                        Row(Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            SectionTitle("Mirip ini")
                            Text("${srcName(src)} · ${if (similarByGenre) "genre sama" else "populer"}", color = Nn.Mu, fontSize = 11.5.sp)
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(similar.size, key = { i -> "${similar[i].src}|${similar[i].id}_$i" }) { idx -> val it2 = similar[idx]; ComicItem(it2, Modifier.width(112.dp)) { onOpen(it2.src, it2.id) } }
                        }
                    }
                }
                item(key = "comments") {
                    Column(Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            SectionTitle("Komentar")
                            Text("Tulis komentar  ›", color = Nn.RedT, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { NnToast.show("Komentar untuk komik belum dibuka.") }.padding(4.dp))
                        }
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(16.dp)).padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(NnIcons.get("msg", 2f), null, tint = Nn.RedT, modifier = Modifier.size(20.dp))
                            Column {
                                Text("Belum ada komentar", color = Nn.Tx, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Text("Komentar untuk komik belum dibuka.", color = Nn.Mu, fontSize = 11.5.sp)
                            }
                        }
                    }
                }
            }
            }
        }
        // bilah atas lengket: morph alpha kontinu 0f..1f mencakup status bar penuh + hairline tipis bawah + judul meluncur halus saat > 0.75f
        Column(
            Modifier.fillMaxWidth().background(Nn.Bg.copy(alpha = 0.94f * topBarProgress)),
        ) {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RoundBtn("back", "Kembali", 42.dp, onClick = onBack)
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = topBarProgress > 0.75f && x != null,
                        enter = fadeIn(tween(200, easing = androidx.compose.animation.core.FastOutSlowInEasing)) +
                            androidx.compose.animation.slideInVertically(tween(220, easing = androidx.compose.animation.core.FastOutSlowInEasing)) { it / 3 },
                        exit = fadeOut(tween(160, easing = androidx.compose.animation.core.FastOutSlowInEasing)) +
                            androidx.compose.animation.slideOutVertically(tween(180, easing = androidx.compose.animation.core.FastOutSlowInEasing)) { it / 3 },
                    ) {
                        val titleShift = (1f - ((topBarProgress - 0.75f) / 0.25f).coerceIn(0f, 1f))
                        Text(
                            x?.title.orEmpty(),
                            color = Nn.Tx,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.graphicsLayer { translationY = titleShift * 4.dp.toPx() },
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (phone) RoundBtn("send", if (sharing) "Menyiapkan tautan" else "Bagikan", 42.dp, busy = sharing, onClick = share)
                    RoundBtn("download", "Unduh chapter", 42.dp) { if (x != null) onDownload() }
                }
            }
            Box(Modifier.fillMaxWidth().height(0.5.dp).background(Color.White.copy(alpha = 0.10f * topBarProgress)))
        }
        // bar "Mulai baca" (Ninokuu .rfab): meluncur naik dari bawah sekali saat isi siap, kurva iOS (0.32, 0.72, 0, 1) 460 ms + jeda 120 ms;
        // saat kembali ke Beranda/tab ikut meluncur turun bersama halaman
        val barIn = remember { androidx.compose.animation.core.MutableTransitionState(false) }
        barIn.targetState = x != null && (!wide || topBarProgress > 0.75f)      // di layar miring tombolnya sudah ada di kepala halaman
        val anim = com.ninonime.app.ui.common.LocalAnimScope.current
        androidx.compose.animation.AnimatedVisibility(
            barIn, Modifier.align(Alignment.BottomCenter).then(
                if (anim != null) with(anim) { Modifier.animateEnterExit(enter = androidx.compose.animation.EnterTransition.None, exit = androidx.compose.animation.slideOutVertically(tween(300, easing = androidx.compose.animation.core.CubicBezierEasing(.4f, 0f, 1f, 1f))) { it + 120 } + fadeOut(tween(300))) } else Modifier,
            ),
            enter = androidx.compose.animation.slideInVertically(tween(460, delayMillis = 120, easing = RfabEase)) { it + 120 },
            exit = androidx.compose.animation.slideOutVertically(tween(300)) { it + 120 },
        ) {
            ReadFab(
                label = if (isResume) "Lanjut baca" else "Mulai baca",
                ch = targetChapter?.ch.orEmpty().ifEmpty { "1" },
                wide = wide,
                onClick = readSoon,
            )
        }
    }

    if (otherSheet && x != null) OtherSourcesSheet(x, onClose = { otherSheet = false }, onOpen = { s, i -> otherSheet = false; onOpen(s, i) })
}

internal fun statusLook(s: String): Pair<String, Color> = when (s) { "ongoing" -> "Berlangsung" to Nn.Ok; "completed" -> "Tamat" to Nn.Mu; "hiatus" -> "Hiatus" to Nn.Gold; else -> s.replaceFirstChar { it.uppercase() } to Nn.Mu }

@Composable
private fun ChapterTitle(count: Int, onAll: () -> Unit) = Row(Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
    SectionTitle("Chapter")
    Text("Lihat semua ($count)  ›", color = Nn.RedT, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable(onClick = onAll).padding(4.dp))
}

private val RfabEase = androidx.compose.animation.core.CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

/** Bar lengket "Mulai/Lanjut baca · Chapter N" (Ninokuu .rfab-wrap): kapsul kaca 64 dp + gradasi gelap di belakangnya, ditekan mengecil 96%. */
@Composable
private fun ReadFab(label: String, ch: String, wide: Boolean, onClick: () -> Unit) {
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val k by androidx.compose.animation.core.animateFloatAsState(if (pressed) .96f else 1f, androidx.compose.animation.core.spring(.6f, 700f), label = "rfabPress")
    val shape = RoundedCornerShape(32.dp)
    Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xD90B1018), Nn.Bg)))) {
        Row(
            Modifier.align(Alignment.Center).navigationBarsPadding().padding(horizontal = 14.dp).padding(top = 26.dp, bottom = 14.dp).then(if (wide) Modifier.widthIn(max = 520.dp) else Modifier).fillMaxWidth().height(64.dp)
                .graphicsLayer { scaleX = k; scaleY = k }
                .shadow(18.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
                .clip(shape).background(Color(0xEB161C2A))
                .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = .18f), Color.White.copy(alpha = .05f))), shape)
                .clickable(interactionSource = src, indication = null, onClick = onClick).padding(start = 10.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(Color(0x2EE0242B)), contentAlignment = Alignment.Center) {
                Icon(NnIcons.get("play", 2f), null, tint = Nn.RedT, modifier = Modifier.size(18.dp))
            }
            Text(label, color = Nn.RedT, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text("Chapter $ch", color = Nn.Tx, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Icon(NnIcons.get("chev", 2f), null, tint = Nn.RedT, modifier = Modifier.size(20.dp))
        }
    }
}

/** Kerangka Detail saat memuat (seperti Ninokuu): sampul + baris judul, tombol, dan baris-baris chapter yang berkilau. */
@Composable
private fun DetailSkeleton() {
    val b = shimmerBrush()
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 20.dp).padding(top = 66.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.width(124.dp).aspectRatio(COVER_RATIO).clip(RoundedCornerShape(14.dp)).background(b))
            Column(Modifier.weight(1f).padding(top = 40.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.width(70.dp).height(14.dp).clip(RoundedCornerShape(7.dp)).background(b))
                Box(Modifier.fillMaxWidth(.9f).height(20.dp).clip(RoundedCornerShape(8.dp)).background(b))
                Box(Modifier.fillMaxWidth(.6f).height(12.dp).clip(RoundedCornerShape(6.dp)).background(b))
            }
        }
        Box(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(24.dp)).background(b))
        repeat(6) { Box(Modifier.fillMaxWidth().height(if (it == 0) 72.dp else 52.dp).clip(RoundedCornerShape(14.dp)).background(b)) }
    }
}

/** "94rb", "1,9jt" dari angka pembaca; teks lain apa adanya. */
internal fun fmtViews(v: String): String {
    val n = v.replace(".", "").replace(",", "").toLongOrNull() ?: return v
    val id = java.util.Locale("id")
    return when {
        n >= 1_000_000 -> String.format(id, "%.1fjt", n / 1_000_000.0).replace(",0jt", "jt")
        n >= 1_000 -> "${n / 1000}rb"
        else -> "$n"
    }
}

@Composable
private fun InfoLine(icon: String, text: String) {
    Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(KomikIcons.get(icon), null, tint = Nn.Mu, modifier = Modifier.size(13.dp))
        Text(text, color = Nn.Mu, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun buildAnn(label: String, title: String, desc: String): androidx.compose.ui.text.AnnotatedString = androidx.compose.ui.text.buildAnnotatedString {
    withStyle(androidx.compose.ui.text.SpanStyle(color = Nn.Mu)) { append(label) }
    withStyle(androidx.compose.ui.text.SpanStyle(color = Nn.Tx, fontWeight = FontWeight.Bold)) { append(title) }
    append("\n"); append(desc)
}

/* Tombol dan chip di Info komik memakai satu gaya: pil atau bulat, latar lembut [ACTION_BG], garis tepi 1 dp Nn.Line, tulisan dan ikon Nn.Tx.
   Tombol utama hanya beda warna. */
internal val ACTION_BG = Color(0x99141B27)
internal val ACTION_H = 48.dp
internal val ACTION_ICON = 20.dp

@Composable
internal fun RoundBtn(icon: String, desc: String, size: androidx.compose.ui.unit.Dp, on: Boolean = false, fx: com.ninonime.app.ui.common.ReactKind? = null, busy: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.size(size).clip(CircleShape).background(if (on) Color(0x33E0242B) else ACTION_BG).border(1.dp, if (on) Color(0x66E0242B) else Nn.Line, CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val isz = if (size > 44.dp) ACTION_ICON else 19.dp
        if (busy) androidx.compose.material3.CircularProgressIndicator(Modifier.size(isz), color = Nn.Tx, strokeWidth = 2.dp)
        else if (fx != null) com.ninonime.app.ui.common.ReactIcon(fx, on, KomikIcons.get(icon), desc, Nn.RedT, Nn.Tx, isz)
        else Icon(KomikIcons.get(icon), desc, tint = if (on) Nn.RedT else Nn.Tx, modifier = Modifier.size(isz))
    }
}

/** Tombol mendatar polos di bawah baris aksi. */
@Composable
private fun PlainBtn(icon: String, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) = Row(
    modifier.height(ACTION_H).clip(CircleShape).background(ACTION_BG).border(1.dp, Nn.Line, CircleShape).clickable(onClick = onClick).padding(horizontal = 14.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
) { Icon(NnIcons.get(icon, 2f), null, tint = Nn.Tx, modifier = Modifier.size(ACTION_ICON)); Text("  $label", color = Nn.Tx, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1) }

@Composable
private fun LikeBtn(on: Boolean, count: Int, onClick: () -> Unit) {
    Row(
        Modifier
            .height(ACTION_H)
            .widthIn(min = ACTION_H)
            .clip(CircleShape)
            .background(if (on) Color(0x33E0242B) else ACTION_BG)
            .border(1.dp, if (on) Color(0x66E0242B) else Nn.Line, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = if (count > 0) 14.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        com.ninonime.app.ui.common.ReactIcon(com.ninonime.app.ui.common.ReactKind.LIKE, on, KomikIcons.get("like"), "Suka seri ini", Nn.RedT, Nn.Tx, ACTION_ICON)
        if (count > 0) Text(
            if (count >= 1000) "%.1f rb".format(count / 1000.0) else count.toString(),
            color = if (on) Nn.RedT else Nn.Tx,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FlowChips(tags: List<String>, modifier: Modifier, onClick: (String) -> Unit) {
    androidx.compose.foundation.layout.FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tags.forEach { Text(it, color = Nn.Tx, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(CircleShape).background(ACTION_BG).border(1.dp, Nn.Line, CircleShape).clickable { onClick(it) }.padding(horizontal = 13.dp, vertical = 7.dp)) }
    }
}

private val SRC_DOT = mapOf("komiku" to 0xFFFF6B70, "kiryuu" to 0xFF5AA9FF, "shinigami" to 0xFFB08AFF, "westmanga" to 0xFF5DD39E, "bacakomik" to 0xFFF2B33D)
private fun normQ(s: String) = java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFKD)
    .replace(Regex("\\p{M}+"), "").replace(Regex("[\u2019'`]"), "").replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
/** Kata kunci pencarian: judul dipotong sebelum tanda ~ ( [ | – — : dan dibatasi 6 kata (sama dengan Ninokuu). */
private fun titleQ(t: String) = t.split(Regex("\\s[~(\\[|\u2013\u2014:]|\\s-\\s|[~(\\[]")).first().trim().split(Regex("\\s+")).take(6).joinToString(" ")

/**
 * "Cari di sumber lain" (sama dengan Ninokuu): tiap sumber punya titik warna + hasilnya sendiri yang muncul bertahap
 * (Mencari… → sampul + judul + "Buka", atau "Tidak ditemukan"). Urutan: judul persis sama dulu, lalu yang memuat semua kata; maks 4 per sumber.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OtherSourcesSheet(x: KomikDetail, onClose: () -> Unit, onOpen: (String, String) -> Unit) {
    val q = remember(x.id) { titleQ(x.title) }
    val others = remember(x.src) { KOMIK_SOURCES.filter { it.ready && it.id != x.src } }
    val res = remember(x.id) { androidx.compose.runtime.mutableStateMapOf<String, List<KomikItem>?>() }   // tidak ada = mencari, null = gagal
    val failed = remember(x.id) { androidx.compose.runtime.mutableStateMapOf<String, Boolean>() }
    LaunchedEffect(x.id) {
        val want = normQ(x.title); val ws = normQ(q).split(" ").filter { it.isNotEmpty() }
        fun rank(it: KomikItem): Int {
            val t = normQ(it.title); val a = normQ(it.alt)
            if (t == want || a.contains(want)) return 0
            val hay = " $t $a "
            return if (ws.all { w -> hay.contains(" $w") }) 1 else 2
        }
        kotlinx.coroutines.coroutineScope {
            others.forEach { s ->
                launch {
                    runCatching { KomikApi.browse(s.id, q = q, limit = 12).items }
                        .onSuccess { l -> res[s.id] = l.map { rank(it) to it }.filter { it.first < 2 }.sortedBy { it.first }.take(4).map { it.second } }
                        .onFailure { failed[s.id] = true; res[s.id] = emptyList() }
                }
            }
        }
    }
    ModalBottomSheet(onDismissRequest = onClose, containerColor = Color(0xFF121826), scrimColor = Color(0x9E03050A), dragHandle = null, shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp).padding(top = 18.dp, bottom = 16.dp)) {
            Text("Cari di sumber lain", color = Nn.Tx, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp))
            Text("Buka komik ini dari sumber lain. Pencarian: \u201C$q\u201D", color = Nn.Mu, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 10.dp))
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                others.forEach { s ->
                    Column {
                        Row(Modifier.padding(start = 8.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.size(7.dp).clip(RoundedCornerShape(50)).background(Color(SRC_DOT[s.id] ?: 0xFF8A94A6)))
                            Text(s.name.uppercase(), color = Nn.Mu, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.5.sp)
                        }
                        val list = res[s.id]
                        when {
                            !res.containsKey(s.id) -> Text("Mencari\u2026", color = Nn.Mu, fontSize = 12.sp, modifier = Modifier.padding(start = 12.dp, top = 2.dp, bottom = 2.dp))
                            failed[s.id] == true -> Text("Sumber ini sedang tidak bisa dibuka", color = Nn.Mu, fontSize = 12.sp, modifier = Modifier.padding(start = 12.dp, top = 2.dp, bottom = 2.dp))
                            list.isNullOrEmpty() -> Text("Tidak ditemukan", color = Nn.Mu, fontSize = 12.sp, modifier = Modifier.padding(start = 12.dp, top = 2.dp, bottom = 2.dp))
                            else -> list.forEach { m ->
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { onOpen(m.src, m.id) }.padding(6.dp),
                                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    ComicImage(m.src, m.id, m.cover, m.title, Modifier.width(44.dp).height(66.dp).clip(RoundedCornerShape(8.dp)))
                                    Text(m.title, color = Nn.Tx, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    Text("Buka", color = Nn.RedT, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
