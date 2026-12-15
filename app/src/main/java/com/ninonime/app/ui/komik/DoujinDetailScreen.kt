package com.ninonime.app.ui.komik

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.komik.DoujinChapter
import com.ninonime.app.data.komik.DoujinDetail
import com.ninonime.app.data.komik.DoujinDownloads
import com.ninonime.app.data.komik.DoujinLibrary
import com.ninonime.app.data.komik.DoujinTaxTerm
import com.ninonime.app.data.komik.DoujindesuSource
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons

/**
 * Layar Detail Komik 18+ di dalam Folder 18+ Ninokuu:
 * - Kartu **Series Information** lengkap (`Type`, `Status`, `Alternative Titles`, `Authors`, `Groups`, `Series`, `Characters`, `Genres`).
 * - Seluruh nilai `Genres`, `Authors`, `Groups`, `Series`, dan `Characters` interaktif (klik -> daftar komik terfilter).
 * - Favorit 18+ terisolasi (`DoujinLibrary`) dengan pelacakan terakhir dibaca.
 * - Unduh chapter privat ke `context.filesDir/ninokuu_18/` (`.nomedia`), dilarang menulis ke `Documents/Ninokuu`.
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

    Column(Modifier.fillMaxSize().background(Nn.Bg)) {
        // Header atas
        Row(
            Modifier.fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                Modifier.size(40.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(DoujinGlassBg)
                    .border(1.dp, DoujinGlassBorder, RoundedCornerShape(13.dp))
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(NnIcons.get("back", 2f), "Kembali", tint = Nn.Tx, modifier = Modifier.size(20.dp))
            }
            Text(
                detail?.title ?: "Detail Komik",
                color = Nn.Tx,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            detail?.let { d ->
                Box(
                    Modifier.size(40.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(if (saved) DoujinAccent.copy(alpha = 0.22f) else DoujinGlassBg)
                        .border(1.dp, if (saved) DoujinAccent.copy(alpha = 0.65f) else DoujinGlassBorder, RoundedCornerShape(13.dp))
                        .clickable {
                            val on = DoujinLibrary.toggleFav(d.slug, d.title, d.cover, d.type)
                            NnToast.show(if (on) "Disimpan di Favorit 18+" else "Dihapus dari Favorit 18+")
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        NnIcons.get(if (saved) "heartF" else "heart", 2f),
                        "Favorit 18+",
                        tint = if (saved) DoujinAccent else Nn.Tx,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }

        when {
            loading && detail == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = DoujinAccent, strokeWidth = 2.4.dp, modifier = Modifier.size(28.dp))
            }
            error != null && detail == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                KomikMessage(error ?: "Gagal memuat detail.", retry = { reload++ })
            }
            detail != null -> {
                val d = detail!!
                val resumeCh = d.chapters.firstOrNull { it.id == track?.lastChapterId }
                val firstCh = d.chapters.lastOrNull() ?: d.chapters.firstOrNull()
                val targetCh = resumeCh ?: firstCh

                Column(
                    Modifier.weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Kartu Hero: Sampul + Judul + Aksi Baca & Favorit
                    Row(
                        Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Box(
                            Modifier.width(114.dp)
                                .aspectRatio(0.72f)
                                .clip(RoundedCornerShape(14.dp))
                                .border(1.dp, DoujinGlassBorder, RoundedCornerShape(14.dp)),
                        ) {
                            DoujinCover(d.cover, d.title, Modifier.fillMaxSize(), smallVeil = false)
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                DoujinTag(9.5f)
                                if (d.type.isNotBlank()) {
                                    Text(
                                        d.type,
                                        color = Nn.Soft,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Nn.S2)
                                            .padding(horizontal = 7.dp, vertical = 2.dp),
                                    )
                                }
                                if (d.rating.isNotBlank()) {
                                    Text(
                                        "★ ${d.rating}",
                                        color = Nn.Gold,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                            Text(
                                d.title,
                                color = Nn.Tx,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                                lineHeight = 22.sp,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (d.status.isNotBlank()) {
                                Text(
                                    "Status: ${d.status} · ${d.chapters.size} chapter",
                                    color = Nn.Mu,
                                    fontSize = 12.sp,
                                )
                            }
                            if (targetCh != null) {
                                Spacer(Modifier.height(2.dp))
                                Row(
                                    Modifier.fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Brush.horizontalGradient(listOf(DoujinAccent, Color(0xFFC8232C))))
                                        .clickable { onRead(d.slug, targetCh.id) }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(NnIcons.get("play", 2f), null, tint = Color.White, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(7.dp))
                                    Text(
                                        if (resumeCh != null) "Lanjut Ch. ${resumeCh.number.ifBlank { "?" }}"
                                        else "Mulai Baca Ch. ${targetCh.number.ifBlank { "1" }}",
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }

                    // Sinopsis (jika tersedia)
                    if (d.description.isNotBlank()) {
                        Column(
                            Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(DoujinGlassBg)
                                .border(1.dp, DoujinGlassBorder, RoundedCornerShape(16.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text("SINOPSIS", color = Nn.Mu, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                            Text(d.description, color = Nn.Soft, fontSize = 13.sp, lineHeight = 19.sp)
                        }
                    }

                    // Kartu Series Information (seluruh taksonomi klikable -> filter)
                    SeriesInformationCard(detail = d, onOpenTaxonomy = onOpenTaxonomy)

                    // Daftar Chapter + Unduh Privat (filesDir/ninokuu_18)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Daftar Chapter", color = Nn.Tx, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                            Text(
                                "${d.chapters.size} chapter · unduhan privat",
                                color = Nn.Mu,
                                fontSize = 11.5.sp,
                            )
                        }
                        if (d.chapters.isEmpty()) {
                            KomikMessage("Belum ada chapter yang tersedia.")
                        } else {
                            d.chapters.forEach { ch ->
                                val isLast = track?.lastChapterId == ch.id
                                val isRead = track?.readChapters?.contains(ch.id) == true
                                val dlKey = "${d.slug}|${ch.id}"
                                val dlProg = DoujinDownloads.downloading[dlKey]
                                val isDl = DoujinDownloads.isDownloaded(ctx, d.slug, ch.id)
                                DoujinChapterRow(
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

                    Spacer(Modifier.height(28.dp).navigationBarsPadding())
                }
            }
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

@Composable
private fun DoujinChapterRow(
    chapter: DoujinChapter,
    isLastRead: Boolean,
    isRead: Boolean,
    downloadProgress: Float?,
    isDownloaded: Boolean,
    onRead: () -> Unit,
    onDownload: () -> Unit,
) {
    val shape = RoundedCornerShape(13.dp)
    val label = buildString {
        append("Chapter ")
        append(chapter.number.ifBlank { "?" })
        if (chapter.title.isNotBlank() && !chapter.title.equals("Chapter ${chapter.number}", true)) {
            append(" · ")
            append(chapter.title)
        }
    }
    Row(
        Modifier.fillMaxWidth()
            .clip(shape)
            .background(if (isLastRead) DoujinAccent.copy(alpha = 0.14f) else DoujinGlassBg)
            .border(
                width = 1.dp,
                color = if (isLastRead) DoujinAccent.copy(alpha = 0.55f) else DoujinGlassBorder,
                shape = shape,
            )
            .clickable(onClick = onRead)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    label,
                    color = when {
                        isLastRead -> DoujinAccent
                        isRead -> Color(0xFF7D8594)
                        else -> Nn.Tx
                    },
                    fontSize = 13.5.sp,
                    fontWeight = if (isLastRead) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (isLastRead) {
                    Text(
                        "TERAKHIR",
                        color = Color.White,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(DoujinAccent)
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            }
            val meta = buildList {
                if (chapter.createdAt.isNotBlank()) add(chapter.createdAt.take(10))
                if (isDownloaded) add("Tersimpan privat")
                else if (isRead && !isLastRead) add("Sudah dibaca")
            }.joinToString(" · ")
            if (meta.isNotBlank()) {
                Text(meta, color = if (isRead && !isLastRead) Color(0xFF5D6574) else Nn.Mu, fontSize = 11.sp, maxLines = 1)
            }
        }

        // Tombol unduh privat / status selesai
        Box(
            Modifier.size(34.dp)
                .clip(CircleShape)
                .background(if (isDownloaded) Nn.Ok.copy(alpha = 0.16f) else Color(0x14FFFFFF))
                .border(
                    0.8.dp,
                    if (isDownloaded) Nn.Ok.copy(alpha = 0.5f) else DoujinGlassBorder,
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
                isDownloaded -> Icon(NnIcons.get("check", 2.3f), "Tersimpan privat", tint = Nn.Ok, modifier = Modifier.size(15.dp))
                else -> Icon(KomikIcons.get("download"), "Unduh privat", tint = Nn.Soft, modifier = Modifier.size(15.dp))
            }
        }
    }
}
