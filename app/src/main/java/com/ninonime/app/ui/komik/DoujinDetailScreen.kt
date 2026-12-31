package com.ninonime.app.ui.komik

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.ui.cover.COVER_RATIO
import com.ninonime.app.data.komik.DoujinChapter
import com.ninonime.app.data.komik.DoujinDetail
import com.ninonime.app.data.komik.DoujinDownloads
import com.ninonime.app.data.komik.DoujinLibrary
import com.ninonime.app.data.komik.DoujinTaxTerm
import com.ninonime.app.data.komik.DoujindesuParser
import com.ninonime.app.data.komik.DoujindesuSource
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons

/**
 * Layar Detail Komik 18+ di dalam Folder 18+ Ninokuu:
 * - Sinopsis bersih hasil seleksi ketat (fallback `"Tidak ada sinopsis."` bila kosong).
 * - Kartu **Series Information** lengkap (`Type`, `Status`, `Alternative Titles`, `Authors`, `Groups`, `Series`, `Characters`, `Genres`).
 * - Seluruh nilai `Genres`, `Authors`, `Groups`, `Series`, dan `Characters` interaktif (klik -> daftar komik terfilter).
 * - Kartu **List Chapter** bergaya Liquid Glass dengan pencarian real-time, Sort By (`↑↓`), badge nomor, judul multi-line wrap penuh,
 *   caption tanggal singkat (`14 DES`) & jumlah pembaca (`21.138`), serta tombol unduh privat ke `context.filesDir/ninokuu_18/`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DoujinDetailPane(
    slug: String,
    onBack: () -> Unit,
    onOpenTaxonomy: (DoujinTaxTerm) -> Unit,
    onRead: (slug: String, chapterId: String) -> Unit,
) {
    val ctx = LocalContext.current
    remember { DoujinLibrary.ensure() }
    var detail by remember(slug) { mutableStateOf(DoujindesuSource.cachedDetail(slug)) }
    var loading by remember(slug) { mutableStateOf(detail == null) }
    var error by remember(slug) { mutableStateOf<String?>(null) }
    var reload by remember(slug) { mutableIntStateOf(0) }
    var chapterQuery by remember(slug) { mutableStateOf("") }
    var chapterAsc by remember(slug) { mutableStateOf(false) }

    LaunchedEffect(slug, reload) {
        if (detail == null || reload > 0) {
            loading = true
            error = null
            runCatching { DoujindesuSource.detail(slug, force = reload > 0) }
                .onSuccess { detail = it }
                .onFailure { error = it.message ?: "Gagal memuat detail komik 18+." }
            loading = false
        }
    }

    val saved = DoujinLibrary.favs.any { it.slug == slug }
    val track = DoujinLibrary.tracks[slug]
    val pageScroll = rememberScrollState()
    val rawTopBarProgress by remember { derivedStateOf { (pageScroll.value / 420f).coerceIn(0f, 1f) } }
    val topBarProgress by animateFloatAsState(
        targetValue = rawTopBarProgress,
        animationSpec = tween(200, easing = FastOutSlowInEasing),
        label = "doujinTopBar",
    )

    Box(Modifier.fillMaxSize().background(Nn.Bg)) {
        // Latar sampul blur parallax lembut bergaya KomikDetail base Ninokuu
        detail?.let { d ->
            Box(
                Modifier.fillMaxWidth()
                    .height(400.dp)
                    .graphicsLayer {
                        val off = pageScroll.value.toFloat()
                        translationY = -off * 0.28f
                        alpha = (1f - off / 1300f).coerceIn(0.22f, 1f)
                    },
            ) {
                DoujinCover(d.cover, d.title, Modifier.fillMaxSize().blur(26.dp).alpha(0.55f), smallVeil = false)
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(0f to Color(0x800B1018), 0.55f to Color(0xD90B1018), 1f to Nn.Bg),
                    ),
                )
            }
        }

        when {
            loading && detail == null -> {
                val b = shimmerBrush()
                Column(
                    Modifier.fillMaxSize().statusBarsPadding().padding(top = 66.dp, start = 18.dp, end = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Box(Modifier.width(124.dp).aspectRatio(COVER_RATIO).clip(RoundedCornerShape(14.dp)).background(b))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.width(90.dp).height(18.dp).clip(CircleShape).background(b))
                            Box(Modifier.fillMaxWidth().height(20.dp).clip(RoundedCornerShape(6.dp)).background(b))
                            Box(Modifier.fillMaxWidth(0.75f).height(20.dp).clip(RoundedCornerShape(6.dp)).background(b))
                            Box(Modifier.fillMaxWidth(0.55f).height(14.dp).clip(RoundedCornerShape(6.dp)).background(b))
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(24.dp)).background(b))
                    Box(Modifier.fillMaxWidth().height(110.dp).clip(RoundedCornerShape(16.dp)).background(b))
                }
            }
            error != null && detail == null -> Box(Modifier.fillMaxSize().statusBarsPadding().padding(top = 64.dp), contentAlignment = Alignment.Center) {
                KomikMessage(error ?: "Gagal memuat detail.", retry = { reload++ })
            }
            detail != null -> {
                val d = detail!!
                val resumeCh = d.chapters.firstOrNull { it.id == track?.lastChapterId }
                val firstCh = d.chapters.lastOrNull() ?: d.chapters.firstOrNull()
                val targetCh = resumeCh ?: firstCh
                val latestChNum = d.chapters.firstOrNull()?.number.orEmpty()
                val displayedChapters = remember(d.chapters, chapterQuery, chapterAsc) {
                    DoujindesuParser.filterAndSortChapters(d.chapters, chapterQuery, chapterAsc)
                }

                Column(
                    Modifier.fillMaxSize()
                        .verticalScroll(pageScroll)
                        .statusBarsPadding()
                        .padding(top = 66.dp, start = 18.dp, end = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // Kartu Hero bergaya KomikDetail base Ninokuu: sampul 124dp + pill 18+/tipe + judul 20sp + status dot
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Box(
                            Modifier.width(124.dp)
                                .aspectRatio(COVER_RATIO)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Nn.S2)
                                .border(1.dp, DoujinGlassBorder, RoundedCornerShape(14.dp)),
                        ) {
                            DoujinCover(d.cover, d.title, Modifier.fillMaxSize(), smallVeil = false, whole = true)
                        }
                        Column(Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                DoujinTag(9.5f)
                                if (d.type.isNotBlank()) {
                                    Text(
                                        d.type,
                                        color = Nn.Soft,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(Color(0x66141B27))
                                            .border(0.6.dp, DoujinGlassBorder, RoundedCornerShape(50))
                                            .padding(horizontal = 9.dp, vertical = 3.dp),
                                    )
                                }
                            }
                            Text(
                                d.title,
                                color = Nn.Tx,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.ExtraBold,
                                lineHeight = 23.5.sp,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                            Row(
                                Modifier.padding(top = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (d.rating.isNotBlank()) {
                                    Text("★ ${d.rating}", color = Nn.Gold, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                }
                                if (d.status.isNotBlank()) {
                                    val stCol = when (d.status.lowercase()) {
                                        "ongoing" -> Nn.Ok
                                        "hiatus" -> Nn.Gold
                                        else -> Nn.Mu
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Box(Modifier.size(7.dp).clip(CircleShape).background(stCol))
                                        Text(d.status, color = stCol, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                            if (d.views > 0) {
                                Row(
                                    Modifier.padding(top = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(NnIcons.get("eye", 2f), null, tint = Nn.Mu, modifier = Modifier.size(12.dp))
                                    Text(DoujindesuParser.formatViewsCount(d.views), color = Nn.Mu, fontSize = 11.5.sp)
                                }
                            }
                            Text(
                                "${d.chapters.size} chapter",
                                color = Nn.Mu,
                                fontSize = 11.5.sp,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }

                    // Baris aksi seragam KomikDetail: [Mulai / Lanjut baca 48dp pill merah] + [Favorit 18+ 48dp bulat]
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (targetCh != null) {
                            Row(
                                Modifier.weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(Nn.Red)
                                    .clickable { onRead(d.slug, targetCh.id) },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                Icon(KomikIcons.get(KomikIcons.READ, 2f), null, tint = Color.White, modifier = Modifier.size(19.dp))
                                Text(
                                    if (resumeCh != null) "  Lanjut baca · Ch. ${resumeCh.number.ifBlank { "?" }}"
                                    else "  Mulai baca · Ch. ${targetCh.number.ifBlank { "1" }}",
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    softWrap = false,
                                )
                            }
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                        Box(
                            Modifier.size(48.dp)
                                .clip(CircleShape)
                                .background(if (saved) Nn.Red.copy(alpha = 0.2f) else Nn.S1)
                                .border(1.dp, if (saved) Nn.Red.copy(alpha = 0.65f) else Nn.Line, CircleShape)
                                .clickable {
                                    val on = DoujinLibrary.toggleFav(d.slug, d.title, d.cover, d.type, latestChNum)
                                    NnToast.show(if (on) "Disimpan di Favorit 18+" else "Dihapus dari Favorit 18+")
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                NnIcons.get(if (saved) "heartF" else "heart", 2f),
                                "Favorit 18+",
                                tint = if (saved) Nn.Red else Nn.Tx,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    // Sinopsis (bersih hasil seleksi ketat + fallback "Tidak ada sinopsis.")
                    val cleanDesc = d.description.trim()
                    Column(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(DoujinGlassBg)
                            .border(1.dp, DoujinGlassBorder, RoundedCornerShape(16.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text("SINOPSIS", color = Nn.Mu, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        Text(
                            cleanDesc.ifEmpty { "Tidak ada sinopsis." },
                            color = if (cleanDesc.isNotEmpty()) Nn.Soft else Nn.Mu,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                        )
                    }

                    // Kartu Series Information (seluruh taksonomi klikable -> filter)
                    SeriesInformationCard(detail = d, onOpenTaxonomy = onOpenTaxonomy)

                    // Kartu List Chapter bergaya Liquid Glass (Pencarian + Sort By + Wrap Penuh + Caption Tanggal & Views)
                    val listShape = RoundedCornerShape(18.dp)
                    Column(
                        Modifier.fillMaxWidth()
                            .clip(listShape)
                            .background(Brush.verticalGradient(listOf(Color(0xD9161E2E), Color(0xCC101624))))
                            .border(1.dp, DoujinGlassBorder, listShape)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // Header: ikon buku + "List Chapter (N)"
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                Modifier.size(30.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(DoujinAccent.copy(alpha = 0.18f))
                                    .border(0.8.dp, DoujinAccent.copy(alpha = 0.45f), RoundedCornerShape(9.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(KomikIcons.get(KomikIcons.READ, 2f), null, tint = DoujinAccent, modifier = Modifier.size(16.dp))
                            }
                            Text(
                                "List Chapter (${d.chapters.size})",
                                color = Nn.Tx,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                if (chapterAsc) "Terlama" else "Terbaru",
                                color = Nn.Mu,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }

                        // Baris Kontrol: Kolom Pencarian Chapter + Tombol Sort By (↑↓)
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val fieldShape = RoundedCornerShape(12.dp)
                            Row(
                                Modifier.weight(1f)
                                    .height(42.dp)
                                    .clip(fieldShape)
                                    .background(Color(0x990B1018))
                                    .border(1.dp, DoujinGlassBorder, fieldShape)
                                    .padding(horizontal = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(NnIcons.get("search", 2f), null, tint = Nn.Mu, modifier = Modifier.size(16.dp))
                                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                    if (chapterQuery.isEmpty()) {
                                        Text(
                                            "Cari Chapter Ex: 99",
                                            color = Nn.Mu.copy(alpha = 0.7f),
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    BasicTextField(
                                        value = chapterQuery,
                                        onValueChange = { chapterQuery = it.take(40) },
                                        singleLine = true,
                                        textStyle = TextStyle(color = Nn.Tx, fontSize = 13.sp, fontWeight = FontWeight.Medium),
                                        cursorBrush = SolidColor(DoujinAccent),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                if (chapterQuery.isNotEmpty()) {
                                    Box(
                                        Modifier.size(24.dp)
                                            .clip(CircleShape)
                                            .background(Color(0x22FFFFFF))
                                            .clickable { chapterQuery = "" },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(NnIcons.get("x", 2.2f), "Bersihkan", tint = Nn.Soft, modifier = Modifier.size(12.dp))
                                    }
                                }
                            }

                            // Tombol Sort By (↑↓)
                            val sortShape = RoundedCornerShape(12.dp)
                            Box(
                                Modifier.size(42.dp)
                                    .clip(sortShape)
                                    .background(if (chapterAsc) DoujinAccent.copy(alpha = 0.22f) else Color(0x990B1018))
                                    .border(
                                        1.dp,
                                        if (chapterAsc) DoujinAccent.copy(alpha = 0.6f) else DoujinGlassBorder,
                                        sortShape,
                                    )
                                    .clickable { chapterAsc = !chapterAsc },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    NnIcons.get("updown", 2f),
                                    if (chapterAsc) "Urutkan terbaru" else "Urutkan terlama",
                                    tint = if (chapterAsc) DoujinAccent else Nn.Tx,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }

                        // Daftar kartu item chapter dalam wadah scrollable independen (header, search, & sort tetap diam)
                        if (displayedChapters.isEmpty()) {
                            KomikMessage(
                                if (chapterQuery.isNotBlank()) "Chapter \"$chapterQuery\" tidak ditemukan."
                                else "Belum ada chapter yang tersedia.",
                            )
                        } else {
                            val chListState = rememberLazyListState()
                            LaunchedEffect(chapterAsc, chapterQuery) {
                                chListState.scrollToItem(0)
                            }
                            var startedAtTop by remember { mutableStateOf(false) }
                            var startedAtBottom by remember { mutableStateOf(false) }
                            val innerScrollGuard = remember(chListState) {
                                object : NestedScrollConnection {
                                    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                                        if (available.y == 0f) return Offset.Zero
                                        // Hanya teruskan ke halaman induk jika sentuhan memang dimulai saat sudah mentok di atas/bawah
                                        if (available.y > 0f && startedAtTop && !chListState.canScrollBackward) return Offset.Zero
                                        if (available.y < 0f && startedAtBottom && !chListState.canScrollForward) return Offset.Zero
                                        return Offset(0f, available.y)
                                    }

                                    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                                        if (available.y == 0f) return Velocity.Zero
                                        if (available.y > 0f && startedAtTop && !chListState.canScrollBackward) return Velocity.Zero
                                        if (available.y < 0f && startedAtBottom && !chListState.canScrollForward) return Velocity.Zero
                                        return Velocity(0f, available.y)
                                    }
                                }
                            }
                            val sortTag = if (chapterAsc) "a" else "d"
                            LazyColumn(
                                state = chListState,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 460.dp)
                                    .pointerInput(chListState) {
                                        awaitEachGesture {
                                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                            startedAtTop = !chListState.canScrollBackward
                                            startedAtBottom = !chListState.canScrollForward
                                        }
                                    }
                                    .nestedScroll(innerScrollGuard)
                                    .drawWithContent {
                                        drawContent()
                                        val info = chListState.layoutInfo
                                        val total = info.totalItemsCount
                                        val visible = info.visibleItemsInfo.size
                                        if (total > visible && visible > 0) {
                                            val barW = 3.dp.toPx()
                                            val padY = 6.dp.toPx()
                                            val trackH = (size.height - padY * 2f).coerceAtLeast(24f)
                                            val thumbH = (trackH * (visible.toFloat() / total.toFloat())).coerceIn(28.dp.toPx(), trackH * 0.65f)
                                            val maxFirst = (total - visible).coerceAtLeast(1)
                                            val frac = (chListState.firstVisibleItemIndex.toFloat() / maxFirst.toFloat()).coerceIn(0f, 1f)
                                            val topY = padY + (trackH - thumbH) * frac
                                            drawRoundRect(
                                                color = Color(0x55FFFFFF),
                                                topLeft = Offset(size.width - barW, topY),
                                                size = Size(barW, thumbH),
                                                cornerRadius = CornerRadius(barW, barW),
                                            )
                                        }
                                    },
                                contentPadding = PaddingValues(end = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(displayedChapters.size, key = { i -> "${sortTag}_${displayedChapters[i].id}_$i" }) { idx ->
                                    val ch = displayedChapters[idx]
                                    val isLast = track?.lastChapterId == ch.id
                                    val isRead = track?.readChapters?.contains(ch.id) == true
                                    val dlKey = "${d.slug}|${ch.id}"
                                    val dlProg = DoujinDownloads.downloading[dlKey]
                                    val isDl = DoujinDownloads.isDownloaded(ctx, d.slug, ch.id)
                                    DoujinChapterCard(
                                        comicTitle = d.title,
                                        chapter = ch,
                                        isLastRead = isLast,
                                        isRead = isRead,
                                        downloadProgress = dlProg,
                                        isDownloaded = isDl,
                                        onRead = { onRead(d.slug, ch.id) },
                                        onDownload = {
                                            if (isDl) {
                                                DoujinDownloads.deleteChapter(ctx, d.slug, ch.id)
                                                NnToast.show("Unduhan privat dihapus")
                                            } else {
                                                DoujinDownloads.downloadChapter(ctx, d.slug, ch.id) { res ->
                                                    res.onSuccess { NnToast.show("Chapter ${ch.number} tersimpan privat") }
                                                        .onFailure { NnToast.show(it.message ?: "Gagal mengunduh chapter") }
                                                }
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(28.dp).navigationBarsPadding())
                }
            }
        }

        // Sticky Top Bar dengan smooth fade morph + hairline bawah (identik dengan KomikDetail base Ninokuu)
        Column(
            Modifier.align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(Nn.Bg.copy(alpha = 0.94f * topBarProgress)),
        ) {
            Row(
                Modifier.fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    Modifier.size(40.dp)
                        .clip(CircleShape)
                        .background(Color(0x990B1018))
                        .border(1.dp, DoujinGlassBorder, CircleShape)
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(NnIcons.get("back", 2f), "Kembali", tint = Nn.Tx, modifier = Modifier.size(20.dp))
                }
                AnimatedVisibility(
                    visible = topBarProgress > 0.72f,
                    modifier = Modifier.weight(1f),
                    enter = fadeIn(tween(180)) + slideInVertically(tween(180)) { it / 3 },
                    exit = fadeOut(tween(140)) + slideOutVertically(tween(140)) { it / 3 },
                ) {
                    Text(
                        detail?.title ?: "Detail Komik",
                        color = Nn.Tx,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Box(Modifier.fillMaxWidth().height(0.75.dp).background(Color.White.copy(alpha = 0.10f * topBarProgress)))
        }
    }
}

/**
 * Kartu Series Information bergaya Liquid Glass:
 * menampilkan `Type`, `Status`, `Alternative Titles`, serta chip interaktif untuk
 * `Authors`, `Groups`, `Series`, `Characters`, dan `Genres`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SeriesInformationCard(
    detail: DoujinDetail,
    onOpenTaxonomy: (DoujinTaxTerm) -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier.fillMaxWidth()
            .clip(shape)
            .background(
                Brush.verticalGradient(listOf(Color(0xD9161E2E), Color(0xCC101624))),
            )
            .border(1.dp, DoujinGlassBorder, shape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            "SERIES INFORMATION",
            color = Nn.Gold,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.1.sp,
        )

        // Baris metadata teks biasa
        if (detail.type.isNotBlank()) MetaTextRow("Type", detail.type)
        if (detail.status.isNotBlank()) MetaTextRow("Status", detail.status)
        if (detail.altTitles.isNotEmpty()) MetaTextRow("Alternative Titles", detail.altTitles.joinToString(", "))

        // Baris metadata klikable (chip/pill interaktif)
        if (detail.authors.isNotEmpty()) MetaChipSection("Authors", detail.authors, onOpenTaxonomy)
        if (detail.groups.isNotEmpty()) MetaChipSection("Groups", detail.groups, onOpenTaxonomy)
        if (detail.series.isNotEmpty()) MetaChipSection("Series", detail.series, onOpenTaxonomy)
        if (detail.characters.isNotEmpty()) MetaChipSection("Characters", detail.characters, onOpenTaxonomy)
        if (detail.genres.isNotEmpty()) MetaChipSection("Genres", detail.genres, onOpenTaxonomy, accent = true)
    }
}

@Composable
private fun MetaTextRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, color = Nn.Mu, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        Text(value, color = Nn.Tx, fontSize = 13.sp, fontWeight = FontWeight.Medium, lineHeight = 18.sp)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MetaChipSection(
    label: String,
    terms: List<DoujinTaxTerm>,
    onPick: (DoujinTaxTerm) -> Unit,
    accent: Boolean = false,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, color = Nn.Mu, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            terms.forEach { term ->
                val chipShape = RoundedCornerShape(99.dp)
                Text(
                    term.name,
                    color = if (accent) Color(0xFFFFC5C8) else Nn.Tx,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .clip(chipShape)
                        .background(if (accent) DoujinAccent.copy(alpha = 0.18f) else Color(0x1EFFFFFF))
                        .border(
                            0.8.dp,
                            if (accent) DoujinAccent.copy(alpha = 0.5f) else DoujinGlassBorder,
                            chipShape,
                        )
                        .clickable { onPick(term) }
                        .padding(horizontal = 11.dp, vertical = 5.dp),
                )
            }
        }
    }
}

/**
 * Kartu item chapter individual bergaya Liquid Glass:
 * - Kiri: badge kotak rounded beraksen warna menampilkan nomor chapter ringkas (`27`, `7.2`, `6.3`).
 * - Tengah: judul multi-line wrap penuh (tanpa elipsis/terpotong) + caption tanggal singkat (`14 DES`) & jumlah pembaca (`21.138`).
 * - Kanan: tombol lingkaran unduh privat (`filesDir/ninokuu_18/`).
 */
@Composable
private fun DoujinChapterCard(
    comicTitle: String,
    chapter: DoujinChapter,
    isLastRead: Boolean,
    isRead: Boolean,
    downloadProgress: Float?,
    isDownloaded: Boolean,
    onRead: () -> Unit,
    onDownload: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    val badgeShape = RoundedCornerShape(10.dp)
    val numText = chapter.number.ifBlank { "?" }
    val displayTitle = when {
        chapter.title.isNotBlank() && !chapter.title.equals("Chapter $numText", ignoreCase = true) -> chapter.title.trim()
        comicTitle.isNotBlank() -> "$comicTitle Chapter $numText"
        else -> "Chapter $numText"
    }
    val dateLabel = remember(chapter.createdAt) { DoujindesuParser.formatChapterDate(chapter.createdAt) }
    val viewsLabel = remember(chapter.views) { DoujindesuParser.formatViewsCount(chapter.views) }
    val isNew24h = remember(chapter.publishedAtMs) { DoujindesuParser.isChapterNew(chapter.publishedAtMs) }

    Row(
        Modifier.fillMaxWidth()
            .clip(shape)
            .background(if (isLastRead) DoujinAccent.copy(alpha = 0.15f) else Color(0x990B1018))
            .border(
                width = 1.dp,
                color = if (isLastRead) DoujinAccent.copy(alpha = 0.6f) else DoujinGlassBorder,
                shape = shape,
            )
            .clickable(onClick = onRead)
            .padding(horizontal = 11.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        // Kiri: Badge Nomor Chapter beraksen warna
        Box(
            Modifier
                .widthIn(min = 42.dp)
                .height(38.dp)
                .clip(badgeShape)
                .background(
                    if (isLastRead) DoujinAccent
                    else DoujinAccent.copy(alpha = if (isRead) 0.14f else 0.24f),
                )
                .border(
                    0.8.dp,
                    if (isLastRead) DoujinAccent else DoujinAccent.copy(alpha = if (isRead) 0.35f else 0.6f),
                    badgeShape,
                )
                .padding(horizontal = 7.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                numText,
                color = if (isLastRead) Color.White else if (isRead) Color(0xFFFFB5B8).copy(alpha = 0.72f) else Color(0xFFFFC5C8),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                softWrap = false,
            )
        }

        // Tengah: Judul multi-line wrap penuh + Baris Caption Metadata
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(
                displayTitle,
                color = when {
                    isLastRead -> Color.White
                    isRead -> Nn.Tx.copy(alpha = 0.56f)
                    else -> Nn.Tx
                },
                fontSize = 13.sp,
                fontWeight = if (isLastRead) FontWeight.Bold else FontWeight.SemiBold,
                lineHeight = 18.sp,
            )

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    Modifier.weight(1f, fill = false),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    if (dateLabel.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                NnIcons.get("clock", 2f),
                                null,
                                tint = if (isRead && !isLastRead) Nn.Mu.copy(alpha = 0.65f) else Nn.Mu,
                                modifier = Modifier.size(11.dp),
                            )
                            Text(
                                dateLabel,
                                color = if (isRead && !isLastRead) Nn.Mu.copy(alpha = 0.7f) else Nn.Mu,
                                fontSize = 10.sp,
                                lineHeight = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.2.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (viewsLabel.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                NnIcons.get("eye", 2f),
                                null,
                                tint = if (isRead && !isLastRead) Nn.Mu.copy(alpha = 0.65f) else Nn.Mu,
                                modifier = Modifier.size(11.dp),
                            )
                            Text(
                                viewsLabel,
                                color = if (isRead && !isLastRead) Nn.Mu.copy(alpha = 0.7f) else Nn.Mu,
                                fontSize = 10.sp,
                                lineHeight = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                if (isNew24h) {
                    Text(
                        "NEW",
                        color = Color.White,
                        fontSize = 8.sp,
                        lineHeight = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xFF10B981))
                            .padding(horizontal = 4.5.dp, vertical = 1.5.dp),
                    )
                }
                if (isLastRead) {
                    Text(
                        "TERAKHIR",
                        color = Color.White,
                        fontSize = 8.sp,
                        lineHeight = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(DoujinAccent)
                            .padding(horizontal = 4.5.dp, vertical = 1.5.dp),
                    )
                }
            }
        }

        // Kanan: Tombol lingkaran unduh privat (progres -> centang bila tersimpan)
        Box(
            Modifier.size(36.dp)
                .clip(CircleShape)
                .background(if (isDownloaded) Nn.Ok.copy(alpha = 0.16f) else Color(0x18FFFFFF))
                .border(
                    0.8.dp,
                    if (isDownloaded) Nn.Ok.copy(alpha = 0.55f) else DoujinGlassBorder,
                    CircleShape,
                )
                .let { if (downloadProgress == null) it.clickable(onClick = onDownload) else it },
            contentAlignment = Alignment.Center,
        ) {
            when {
                downloadProgress != null -> CircularProgressIndicator(
                    progress = { downloadProgress.coerceIn(0.05f, 1f) },
                    color = DoujinAccent,
                    trackColor = Nn.Line,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp),
                )
                isDownloaded -> Icon(NnIcons.get("check", 2.3f), "Tersimpan privat", tint = Nn.Ok, modifier = Modifier.size(16.dp))
                else -> Icon(KomikIcons.get("download"), "Unduh privat", tint = Nn.Soft, modifier = Modifier.size(16.dp))
            }
        }
    }
}
