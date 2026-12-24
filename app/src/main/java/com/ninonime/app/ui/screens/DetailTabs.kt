package com.ninonime.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.State
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ninonime.app.data.RelatedAnime
import kotlin.math.roundToInt
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.graphics.Brush
import com.ninonime.app.data.ThemeMeta
import kotlinx.coroutines.delay
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimeExtras
import com.ninonime.app.data.AnimeExtrasLogic
import com.ninonime.app.data.CastCharacter
import com.ninonime.app.data.AniMatch
import com.ninonime.app.data.CoverImage
import com.ninonime.app.data.StaffMember
import com.ninonime.app.data.ThemeKind
import com.ninonime.app.data.ThemeSong
import com.ninonime.app.data.YouTubeAudio
import com.ninonime.app.ui.player.ThemeAudio
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.CancellationException

// ---------------------------------------------------------------------------------------------------------------------
// Tab halaman Detail: EPISODE · KARAKTER & STAFF · SOUNDTRACK. Data tab kedua & ketiga dimuat malas (saat tabnya dibuka) dari AniList/AnimeThemes,
// jadi daftar episode tetap instan. Logika murni (pencocokan judul → AniList, pembaca JSON) di data/AnimeExtrasLogic.kt.
// ---------------------------------------------------------------------------------------------------------------------

enum class DetailTab(val label: String) { EPISODE("EPISODE"), CAST("KARAKTER & STAFF"), OST("SOUNDTRACK"), SEASON("SEASON"), COVER("COVER") }

enum class CastMode { CHARS, STAFF }

enum class Load { IDLE, LOADING, OK, ERROR }

/** Keadaan tab tambahan satu halaman Detail (dibuat per anime). Sumber data: AniList + AnimeThemes. */
@Stable
class DetailExtras {
    var ani by mutableStateOf<AniMatch?>(null); private set
    var aniState by mutableStateOf(Load.IDLE); private set
    var aniErr by mutableStateOf(""); private set

    var chars by mutableStateOf<List<CastCharacter>>(emptyList()); private set
    var staff by mutableStateOf<List<StaffMember>>(emptyList()); private set
    var castState by mutableStateOf(Load.IDLE); private set
    var castErr by mutableStateOf(""); private set

    var themes by mutableStateOf<List<ThemeSong>>(emptyList()); private set
    var themesState by mutableStateOf(Load.IDLE); private set
    var themesErr by mutableStateOf(""); private set

    var relations by mutableStateOf<List<RelatedAnime>>(emptyList()); private set
    var relState by mutableStateOf(Load.IDLE); private set
    var relErr by mutableStateOf(""); private set

    var pics by mutableStateOf<List<CoverImage>>(emptyList()); private set
    var picsState by mutableStateOf(Load.IDLE); private set
    var picsErr by mutableStateOf(""); private set
    /** Gambar yang sedang dibuka layar penuh di tab COVER. */
    var viewing by mutableStateOf<String?>(null)

    var mode by mutableStateOf(CastMode.CHARS)
    var lang by mutableStateOf("Japanese")

    private val notFound = "Anime ini belum ditemukan di AniList."
    /** Sebab asli galat, singkat: "HTTP 429 (Rate limit)", "Network: …", "Parse error: …", "AniList: …". */
    private fun msg(e: Exception) = e.message?.takeIf { it.isNotBlank() } ?: "Galat: ${e.javaClass.simpleName}"

    /** Entri AniList: dari katalog MAL (idMal) atau dicari sekali & dicache. null + [aniState] OK = memang tidak ketemu. */
    private suspend fun aniOf(a: Anime, force: Boolean): AniMatch? {
        if (!force && aniState == Load.OK) return ani
        aniState = Load.LOADING
        return try {
            val m = AnimeExtras.matchOf(a, force); ani = m; aniState = Load.OK; m
        } catch (e: CancellationException) { aniState = Load.IDLE; throw e }
        catch (e: Exception) { aniErr = msg(e); aniState = Load.ERROR; null }
    }

    /** Kerangka satu tab: cari entri AniList, jalankan [work], dan PASTI berakhir di OK / ERROR (dengan sebab) / IDLE bila dibatalkan, tidak pernah macet. */
    private suspend fun guarded(a: Anime, force: Boolean, set: (Load, String) -> Unit, work: suspend (AniMatch) -> Unit) {
        set(Load.LOADING, "")
        try {
            val m = aniOf(a, force && ani == null)
            if (m == null) { set(Load.ERROR, if (aniState == Load.ERROR) aniErr else notFound); return }
            work(m); set(Load.OK, "")
        } catch (e: CancellationException) { set(Load.IDLE, ""); throw e }
        catch (e: Exception) { set(Load.ERROR, msg(e)) }
    }

    suspend fun loadCast(a: Anime, force: Boolean = false) {
        if (castState == Load.LOADING || (!force && castState == Load.OK)) return
        guarded(a, force, { s, e -> castState = s; castErr = e }) { m ->
            val (c, st) = AnimeExtras.cast(m.anilistId, force)
            chars = c; staff = st
            val langs = AnimeExtrasLogic.languages(c)
            if (lang !in langs && langs.isNotEmpty()) lang = langs.first()
        }
    }

    suspend fun loadThemes(a: Anime, force: Boolean = false) {
        if (themesState == Load.LOADING || (!force && themesState == Load.OK)) return
        guarded(a, force, { s, e -> themesState = s; themesErr = e }) { m -> themes = AnimeExtras.themes(m, force) }
    }

    suspend fun loadRelations(a: Anime, force: Boolean = false) {
        if (relState == Load.LOADING || (!force && relState == Load.OK)) return
        guarded(a, force, { s, e -> relState = s; relErr = e }) { m -> relations = AnimeExtras.relations(m.anilistId, force) }
    }

    suspend fun loadPictures(a: Anime, force: Boolean = false) {
        if (picsState == Load.LOADING || (!force && picsState == Load.OK)) return
        guarded(a, force, { s, e -> picsState = s; picsErr = e }) { m -> pics = AnimeExtras.covers(m.anilistId, a.cover, force) }
    }

    /** Tombol ↻: muat ulang tab yang terbuka; tab lainnya ikut dimuat ulang saat dibuka berikutnya. */
    suspend fun refresh(a: Anime, tab: DetailTab) {
        // tab lain (yang tidak sedang memuat) dikembalikan ke IDLE supaya dimuat ulang saat dibuka
        if (tab != DetailTab.CAST && castState != Load.LOADING) castState = Load.IDLE
        if (tab != DetailTab.OST && themesState != Load.LOADING) themesState = Load.IDLE
        if (tab != DetailTab.SEASON && relState != Load.LOADING) relState = Load.IDLE
        if (tab != DetailTab.COVER && picsState != Load.LOADING) picsState = Load.IDLE
        when (tab) {
            DetailTab.CAST -> { castState = Load.IDLE; loadCast(a, force = true) }
            DetailTab.OST -> { themesState = Load.IDLE; loadThemes(a, force = true) }
            DetailTab.SEASON -> { relState = Load.IDLE; loadRelations(a, force = true) }
            DetailTab.COVER -> { picsState = Load.IDLE; loadPictures(a, force = true) }
            DetailTab.EPISODE -> Unit
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Baris tab
// ---------------------------------------------------------------------------------------------------------------------

private class TabDir(var last: Int, var dir: Int = 0, var placed: Boolean = false)

/**
 * Baris tab yang bisa digeser + garis bawah "Stretchy Underline": ujung kiri & kanan garis memakai pegas berbeda, sehingga garis
 * memanjang ke arah tujuan lalu menyusut (pindah ke kanan: ujung kanan cepat, ujung kiri lambat; ke kiri sebaliknya).
 * Tab aktif otomatis digulir ke tengah. Skala animasi sistem 0 = garis langsung pindah.
 */
@Composable
fun DetailTabBar(selected: DetailTab, onSelect: (DetailTab) -> Unit, modifier: Modifier = Modifier) {
    val tabs = DetailTab.entries
    val sel = tabs.indexOf(selected)
    val ctx = LocalContext.current
    val density = LocalDensity.current
    val scroll = rememberScrollState()
    val bounds = remember { mutableStateMapOf<Int, Pair<Int, Int>>() }      // px: kiri & kanan tiap tab di dalam isi yang digulir
    var viewW by remember { mutableIntStateOf(0) }

    // arah perpindahan dihitung sekali per perubahan pilihan (objek biasa, bukan state, supaya tidak memicu komposisi ulang)
    val h = remember { TabDir(sel) }
    if (sel != h.last) { h.dir = if (sel > h.last) 1 else -1; h.last = sel }
    val still = remember { runCatching { android.provider.Settings.Global.getFloat(ctx.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false) }
    val b = bounds[sel]
    val instant = still || b == null || !h.placed                           // pertama kali terukur & animasi dimatikan: langsung, tanpa meluncur dari 0
    SideEffect { if (b != null) h.placed = true }
    val right = h.dir >= 0
    val startSpec: AnimationSpec<Dp> = if (instant) snap() else spring(dampingRatio = 0.85f, stiffness = if (right) 200f else 600f)
    val endSpec: AnimationSpec<Dp> = if (instant) snap() else spring(dampingRatio = 0.85f, stiffness = if (right) 600f else 200f)
    val iStart by animateDpAsState(with(density) { (b?.first ?: 0).toDp() }, startSpec, label = "tabStart")
    val iEnd by animateDpAsState(with(density) { (b?.second ?: 0).toDp() }, endSpec, label = "tabEnd")

    // tab aktif digulir ke tengah bila daftar tab lebih lebar dari layar
    LaunchedEffect(sel, b, viewW) {
        val bb = b ?: return@LaunchedEffect
        if (viewW <= 0 || scroll.maxValue <= 0) return@LaunchedEffect
        val target = ((bb.first + bb.second) / 2 - viewW / 2).coerceIn(0, scroll.maxValue)
        if (still) scroll.scrollTo(target) else scroll.animateScrollTo(target)
    }

    Box(modifier.fillMaxWidth()) {
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(1.dp).background(Nn.Line))
        Box(Modifier.fillMaxWidth().onSizeChanged { viewW = it.width }.horizontalScroll(scroll)) {
            Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                tabs.forEachIndexed { i, t ->
                    val on = i == sel
                    Column(
                        Modifier.onGloballyPositioned { c ->
                            val x = c.positionInParent().x.roundToInt()
                            val v = x to x + c.size.width
                            if (bounds[i] != v) bounds[i] = v
                        }.clickable { onSelect(t) },
                    ) {
                        Text(
                            t.label, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp, maxLines = 1, softWrap = false,
                            color = if (on) Nn.Tx else Nn.Mu, modifier = Modifier.padding(top = 12.dp, bottom = 10.dp),
                        )
                        Spacer(Modifier.height(3.dp))
                    }
                }
            }
            if (b != null) Box(
                Modifier.align(Alignment.BottomStart).offset(x = iStart).width((iEnd - iStart).coerceAtLeast(0.dp)).height(3.dp)
                    .clip(CircleShape).background(Nn.Red),
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Bagian bersama
// ---------------------------------------------------------------------------------------------------------------------

@Composable
private fun AniRow(x: DetailExtras, busy: Boolean, onRefresh: () -> Unit, modifier: Modifier = Modifier) {
    val label = when {
        busy -> "AniList: memuat..."                                  // tab ini sedang (memuat ulang) data
        x.ani != null -> "AniList: ${x.ani?.title.orEmpty()}"
        x.aniState == Load.LOADING || x.aniState == Load.IDLE -> "AniList: memuat..."
        x.aniState == Load.ERROR -> "AniList: gagal dimuat"
        else -> "AniList: tidak ditemukan"
    }
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 12.5.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Box(Modifier.size(36.dp).clip(CircleShape).clickable(onClick = onRefresh), contentAlignment = Alignment.Center) {
            Icon(NnIcons.get("refresh", 2f), contentDescription = "Muat ulang", tint = Nn.Mu, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun Portrait(url: String, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    Box(modifier.background(Nn.S2), contentAlignment = Alignment.Center) {
        if (url.isEmpty()) Icon(NnIcons.get("user", 2f), null, tint = Nn.Mu.copy(alpha = 0.45f), modifier = Modifier.size(22.dp))
        else AsyncImage(
            model = ImageRequest.Builder(ctx).data(url).crossfade(true).size(180, 252).build(), contentDescription = null,
            modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
        )
    }
}

private val CardShape = RoundedCornerShape(14.dp)
private fun Modifier.card() = this.fillMaxWidth().clip(CardShape).background(Nn.S1).border(BorderStroke(1.dp, Nn.Line), CardShape)

/** Galat teknis diberi awalan supaya jelas; pesan "tidak ditemukan" apa adanya. */
private fun errText(e: String) = if (e.startsWith("HTTP") || e.startsWith("Network") || e.startsWith("Parse") || e.startsWith("Galat")) "Gagal memuat — $e" else e

@Composable
private fun StatusBox(text: String, retry: Boolean, onRefresh: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(text, fontSize = 13.sp, color = Nn.Mu, textAlign = TextAlign.Center)
        if (retry) Text(
            "Coba lagi", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Nn.RedT,
            modifier = Modifier.clip(CircleShape).clickable(onClick = onRefresh).padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

/** Skeleton shimmer satu item (semua kartu berbagi satu animasi); hilang dengan fade halus; kartu asli masuk dengan fade 280 ms (animateItem). */
private fun LazyListScope.skeleton(prefix: String, kind: Skel, count: Int, side: Dp) {
    item(key = prefix) { SkeletonList(kind, count, Modifier.padding(horizontal = side).animateItem(fadeInSpec = null, placementSpec = null, fadeOutSpec = tween(200))) }
}

// ---------------------------------------------------------------------------------------------------------------------
// Tab KARAKTER & STAFF
// ---------------------------------------------------------------------------------------------------------------------

fun LazyListScope.castItems(x: DetailExtras, side: Dp, onRefresh: () -> Unit) {
    item(key = "x_mal") { AniRow(x, x.castState == Load.LOADING, onRefresh, Modifier.padding(horizontal = side)) }
    when (x.castState) {
        Load.IDLE, Load.LOADING -> skeleton("x_sk", Skel.CAST, 4, side)
        Load.ERROR -> item(key = "x_err") { StatusBox(errText(x.castErr), true, onRefresh) }
        Load.OK -> {
            item(key = "x_ctl") { CastControls(x, Modifier.padding(horizontal = side)) }
            if (x.mode == CastMode.CHARS) {
                if (x.chars.isEmpty()) item(key = "x_none") { StatusBox("Belum ada data karakter di AniList.", false, onRefresh) }
                val langs = AnimeExtrasLogic.languages(x.chars)
                val lang = if (x.lang in langs) x.lang else langs.firstOrNull() ?: x.lang
                items(x.chars, key = { "x_c${it.id}" }) { c -> CharacterCard(c, lang, Modifier.padding(horizontal = side).animateItem(fadeInSpec = tween(280), placementSpec = null, fadeOutSpec = null)) }
            } else {
                if (x.staff.isEmpty()) item(key = "x_none") { StatusBox("Belum ada data staff di AniList.", false, onRefresh) }
                items(x.staff, key = { "x_s${it.person.id}" }) { s -> StaffCard(s, Modifier.padding(horizontal = side).animateItem(fadeInSpec = tween(280), placementSpec = null, fadeOutSpec = null)) }
            }
        }
    }
}

@Composable
private fun CastControls(x: DetailExtras, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.clip(CircleShape).background(Nn.S1).border(BorderStroke(1.dp, Nn.Line), CircleShape).padding(3.dp)) {
            Segment("Karakter (${x.chars.size})", x.mode == CastMode.CHARS) { x.mode = CastMode.CHARS }
            Segment("Staff (${x.staff.size})", x.mode == CastMode.STAFF) { x.mode = CastMode.STAFF }
        }
        if (x.mode == CastMode.CHARS) LangMenu(x)
    }
}

@Composable
private fun Segment(label: String, on: Boolean, onClick: () -> Unit) {
    Text(
        label, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false,
        color = if (on) androidx.compose.ui.graphics.Color.White else Nn.Mu,
        modifier = Modifier.clip(CircleShape).background(if (on) Nn.Red else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(onClick = onClick).padding(horizontal = 13.dp, vertical = 7.dp),
    )
}

@Composable
private fun LangMenu(x: DetailExtras) {
    val langs = remember(x.chars) { AnimeExtrasLogic.languages(x.chars) }
    var open by remember { mutableStateOf(false) }
    val shown = if (x.lang in langs) x.lang else langs.firstOrNull() ?: x.lang
    Box {
        Text(
            "$shown ▾", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.Tx, maxLines = 1, softWrap = false,
            modifier = Modifier.clip(CircleShape).background(Nn.S1).border(BorderStroke(1.dp, Nn.Line), CircleShape)
                .clickable(enabled = langs.size > 1) { open = true }.padding(horizontal = 13.dp, vertical = 9.dp),
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.background(Nn.S2)) {
            for (l in langs) DropdownMenuItem(
                text = { Text(l, fontSize = 13.sp, color = if (l == shown) Nn.RedT else Nn.Tx) },
                onClick = { x.lang = l; open = false },
            )
        }
    }
}

/** Kartu terbelah: kiri karakter (foto di tepi kiri), garis tengah 1dp, kanan pengisi suara (foto di tepi kanan). */
@Composable
private fun CharacterCard(c: CastCharacter, lang: String, modifier: Modifier = Modifier) {
    val va = AnimeExtrasLogic.voiceFor(c, lang)
    Row(modifier.card().height(84.dp)) {
        Row(Modifier.weight(1f).fillMaxHeight()) {
            Portrait(c.image, Modifier.width(60.dp).fillMaxHeight())
            Column(Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 10.dp), verticalArrangement = Arrangement.Center) {
                Text(c.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Nn.Tx, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    if (c.main) "Main" else "Supporting", fontSize = 11.5.sp, fontWeight = if (c.main) FontWeight.Bold else FontWeight.Normal,
                    color = if (c.main) Nn.RedT else Nn.Mu, modifier = Modifier.padding(top = 3.dp),
                )
            }
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(Nn.Line))
        Row(Modifier.weight(1f).fillMaxHeight()) {
            Column(Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 10.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.End) {
                if (va != null) {
                    Text(va.person.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Nn.Tx, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End)
                    Text(va.language, fontSize = 11.5.sp, color = Nn.Mu, textAlign = TextAlign.End, modifier = Modifier.padding(top = 3.dp))
                } else Text("—", fontSize = 13.sp, color = Nn.Mu, textAlign = TextAlign.End)
            }
            Portrait(va?.person?.image.orEmpty(), Modifier.width(60.dp).fillMaxHeight())
        }
    }
}

@Composable
private fun StaffCard(s: StaffMember, modifier: Modifier = Modifier) {
    Row(modifier.card().height(84.dp)) {
        Portrait(s.person.image, Modifier.width(60.dp).fillMaxHeight())
        Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.Center) {
            Text(s.person.name, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.Tx, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (s.positions.isNotEmpty()) Text(s.positions.joinToString(", "), fontSize = 12.sp, color = Nn.Mu, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Tab SOUNDTRACK
// ---------------------------------------------------------------------------------------------------------------------

fun LazyListScope.soundtrackItems(x: DetailExtras, poster: String, side: Dp, onRefresh: () -> Unit) {
    item(key = "x_mal") { AniRow(x, x.themesState == Load.LOADING, onRefresh, Modifier.padding(horizontal = side)) }
    when (x.themesState) {
        Load.IDLE, Load.LOADING -> skeleton("x_sk", Skel.THEME, 4, side)
        Load.ERROR -> item(key = "x_err") { StatusBox(errText(x.themesErr), true, onRefresh) }
        Load.OK -> {
            if (x.themes.isEmpty()) item(key = "x_none") { StatusBox("Daftar lagu belum tersedia.", false, onRefresh) }
            for (kind in ThemeKind.entries) {
                val list = x.themes.filter { it.kind == kind }
                if (list.isEmpty()) continue
                item(key = "x_h${kind.name}") {
                    Row(Modifier.fillMaxWidth().padding(horizontal = side).padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(if (kind == ThemeKind.OP) "OPENING" else "ENDING", fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp, color = Nn.Tx)
                        Text("${list.size} lagu", fontSize = 12.5.sp, color = Nn.Mu)
                    }
                }
                items(list, key = { "x_t${it.kind.name}${it.no}" }) { t -> ThemeCard(t, poster, Modifier.padding(horizontal = side).animateItem(fadeInSpec = tween(280), placementSpec = null, fadeOutSpec = null)) }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Animasi memuat tab SOUNDTRACK
// ---------------------------------------------------------------------------------------------------------------------

/** Satu putaran 0..1 linear (ms); hanya dipanggil saat sesuatu memang sedang memuat, jadi animasinya berhenti sendiri begitu selesai. */
@Composable
private fun rememberLoopPhase(ms: Int): State<Float> =
    rememberInfiniteTransition(label = "loop").animateFloat(0f, 1f, infiniteRepeatable(tween(ms, easing = LinearEasing), RepeatMode.Restart), label = "p")

/** Kilau menyapu dari kiri ke kanan di atas blok placeholder; [phase] dibaca hanya saat menggambar (tanpa recompose per frame). */
private fun Modifier.shimmer(phase: State<Float>): Modifier = this.drawBehind {
    val w = size.width.coerceAtLeast(1f)
    val x = (phase.value * 2.4f - 0.7f) * w
    drawRect(
        Brush.horizontalGradient(
            0f to Color.Transparent, 0.5f to Color.White.copy(alpha = 0.08f), 1f to Color.Transparent,
            startX = x - w * 0.35f, endX = x + w * 0.35f,
        ),
    )
}

internal enum class Skel { CAST, THEME, SEASON, COVER }

/**
 * Skeleton shimmer yang meniru bentuk kartu asli tiap tab: CAST (avatar + nama/peran + avatar pengisi suara), THEME (cover 56dp, badge,
 * judul & artis, lingkaran Play 40dp), SEASON (banner 128dp sudut 14dp dengan badge/judul/metadata di kiri), COVER (banner 19:6 + dua poster 2:3).
 * Semua kartu berbagi SATU animasi kilau (satu rememberInfiniteTransition per daftar) yang berhenti sendiri begitu data tiba.
 */
@Composable
private fun SkeletonList(kind: Skel, count: Int, modifier: Modifier = Modifier) {
    val phase = rememberLoopPhase(1300)
    val block = Color.White.copy(alpha = 0.06f)
    fun Modifier.ph(shape: androidx.compose.ui.graphics.Shape) = this.clip(shape).background(block).shimmer(phase)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(if (kind == Skel.COVER) 10.dp else 8.dp)) {
        when (kind) {
            Skel.COVER -> {
                Box(Modifier.fillMaxWidth().aspectRatio(19f / 6f).ph(RoundedCornerShape(12.dp)))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    repeat(2) { Box(Modifier.weight(1f).aspectRatio(2f / 3f).ph(RoundedCornerShape(12.dp))) }
                }
            }
            else -> repeat(count) { i ->
                val wide = i % 2 == 0
                when (kind) {
                    Skel.SEASON -> Box(Modifier.fillMaxWidth().height(128.dp).clip(CardShape).background(Nn.S1).border(BorderStroke(1.dp, Nn.Line), CardShape)) {
                        Box(Modifier.fillMaxSize().shimmer(phase))
                        Column(Modifier.align(Alignment.CenterStart).fillMaxWidth(0.7f).padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.width(64.dp).height(20.dp).ph(CircleShape).background(Nn.Red.copy(alpha = 0.12f)))
                            Box(Modifier.fillMaxWidth(if (wide) 0.9f else 0.7f).height(14.dp).ph(CircleShape))
                            Box(Modifier.fillMaxWidth(0.5f).height(11.dp).ph(CircleShape))
                        }
                    }
                    else -> Row(
                        Modifier.fillMaxWidth().card().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(Modifier.size(56.dp).ph(RoundedCornerShape(10.dp)))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (kind == Skel.THEME) Box(Modifier.width(54.dp).height(16.dp).ph(RoundedCornerShape(6.dp)).background(Nn.Red.copy(alpha = 0.12f)))
                            Box(Modifier.fillMaxWidth(if (wide) 0.82f else 0.64f).height(13.dp).ph(CircleShape))
                            Box(Modifier.fillMaxWidth(if (wide) 0.46f else 0.58f).height(11.dp).ph(CircleShape))
                        }
                        Box(Modifier.size(if (kind == Skel.THEME) 40.dp else 44.dp).ph(CircleShape))
                    }
                }
            }
        }
    }
}

/** Cincin merah yang berputar halus (busur 100° di atas lintasan tipis) untuk tombol Play 40dp saat audio disiapkan. */
@Composable
private fun LoadingRing(modifier: Modifier = Modifier) {
    val phase = rememberLoopPhase(900)
    Canvas(modifier.size(26.dp)) {
        val sw = 2.6.dp.toPx()
        val inset = sw / 2
        val box = Size(size.width - sw, size.height - sw)
        drawCircle(Color.White.copy(alpha = 0.14f), radius = box.width / 2, style = Stroke(sw))
        drawArc(
            Nn.Red, startAngle = phase.value * 360f - 90f, sweepAngle = 100f, useCenter = false,
            topLeft = Offset(inset, inset), size = box, style = Stroke(sw, cap = StrokeCap.Round),
        )
    }
}

/** Bilah indeterminate tipis berwarna merah + teks "Memuat audio..."; tinggi sama dengan seekbar (24dp + baris teks) supaya kartu tidak melompat. */
@Composable
private fun LoadingAudioBar() {
    val phase = rememberLoopPhase(1200)
    Column {
        Box(Modifier.fillMaxWidth().height(24.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)).drawBehind {
                    val w = size.width; val seg = w * 0.38f
                    val start = -seg + (w + seg) * phase.value
                    drawRoundRect(
                        Brush.horizontalGradient(0f to Color.Transparent, 0.5f to Nn.Red, 1f to Color.Transparent, startX = start, endX = start + seg),
                        topLeft = Offset(start, 0f), size = Size(seg, size.height), cornerRadius = CornerRadius(size.height / 2),
                    )
                },
            )
        }
        Text("Memuat audio...", fontSize = 11.sp, color = Nn.Mu)
    }
}

private fun epsLabel(raw: String): String {
    val t = raw.trim().replaceFirst(Regex("""^eps?\.?\s*""", RegexOption.IGNORE_CASE), "")
    return if (t.isEmpty()) "" else "Ep $t"
}

private fun clock(ms: Long): String { val s = (ms / 1000).coerceAtLeast(0); return "%d:%02d".format(s / 60, s % 60) }

/**
 * Bilah progres tipis (4dp, ujung bulat, tanpa thumb) yang tetap bisa diketuk / digeser untuk seek. Area sentuh 24dp supaya mudah dijangkau jari.
 * [onSeek] dipanggil terus saat jari bergerak (0..1); [onDone] saat jari diangkat / diketuk.
 */
@Composable
private fun ThemeProgress(frac: Float, enabled: Boolean, onSeek: (Float) -> Unit, onDone: () -> Unit) {
    var w by remember { mutableIntStateOf(1) }
    Box(
        Modifier.fillMaxWidth().height(24.dp).onSizeChanged { w = it.width.coerceAtLeast(1) }
            .pointerInput(enabled) { if (enabled) detectTapGestures { o -> onSeek((o.x / w).coerceIn(0f, 1f)); onDone() } }
            .pointerInput(enabled) {
                if (enabled) detectHorizontalDragGestures(
                    onDragStart = { o -> onSeek((o.x / w).coerceIn(0f, 1f)) }, onDragEnd = onDone, onDragCancel = onDone,
                ) { change, _ -> change.consume(); onSeek((change.position.x / w).coerceIn(0f, 1f)) }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f))) {
            Box(Modifier.fillMaxWidth(frac.coerceIn(0f, 1f)).fillMaxHeight().clip(CircleShape).background(if (enabled) Nn.Red else Nn.Red.copy(alpha = 0.4f)))
        }
    }
}

/**
 * Kartu lagu: cover album 56dp (iTunes, cadangan poster anime) · badge OP1/ED1 + keterangan episode · judul (merah saat aktif) · artis · tombol
 * Play/Pause 40dp. Saat lagu aktif (diputar/dijeda) muncul seekbar merah yang bisa digeser dengan waktu `mm:ss / mm:ss`.
 * Audio berurutan saat Play: (1) lagu penuh YouTube, (2) video yang sama lewat pemutar resmi YouTube yang tampil di kartu ini, (3) versi TV dari
 * AnimeThemes, (4) cuplikan 30 dtk iTunes.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun ThemeCard(t: ThemeSong, poster: String, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val songKey = "${t.kind.name}${t.no}:${t.title}"
    val active = ThemeAudio.key == songKey
    val loadingNow = active && ThemeAudio.loading                   // menyiapkan sumber / buffering: audio belum berbunyi
    val shape = CardShape
    val borderColor by animateColorAsState(if (active) Nn.Red.copy(alpha = if (loadingNow) 0.85f else 0.6f) else Nn.Line, tween(250), label = "border")
    val tint by animateColorAsState(if (loadingNow) Nn.Red.copy(alpha = 0.07f) else Color.Transparent, tween(250), label = "tint")

    // cover album dicari malas hanya untuk kartu yang tampil; gagal/tidak cocok → poster anime
    var meta by remember(songKey) { mutableStateOf<ThemeMeta?>(null) }
    LaunchedEffect(songKey) { meta = AnimeExtras.themeMeta(t.title, t.artist) }

    // posisi & durasi: dibaca tiap 250 ms hanya saat diputar (sekali saat dijeda)
    var pos by remember { mutableLongStateOf(0L) }
    var dur by remember { mutableLongStateOf(0L) }
    var drag by remember { mutableFloatStateOf(-1f) }
    LaunchedEffect(active, ThemeAudio.playing, ThemeAudio.loading) {
        if (!active) { pos = 0L; dur = 0L; return@LaunchedEffect }
        while (true) {
            if (drag < 0f) pos = ThemeAudio.positionMs()
            dur = ThemeAudio.durationMs()
            if (!ThemeAudio.playing) break
            delay(250)
        }
    }

    Column(
        modifier.fillMaxWidth().clip(shape).background(Nn.S1).background(tint).border(BorderStroke(1.dp, borderColor), shape).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val coverShape = RoundedCornerShape(10.dp)
            Box(Modifier.size(56.dp).clip(coverShape).background(Nn.S2)) {
                val url = meta?.cover?.takeIf { it.isNotEmpty() } ?: poster
                if (url.isNotEmpty()) AsyncImage(
                    model = ImageRequest.Builder(ctx).data(url).crossfade(true).size(168, 168).build(), contentDescription = null,
                    modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "${t.kind.name} ${t.no}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Nn.RedT, maxLines = 1, softWrap = false,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Nn.Red.copy(alpha = 0.14f)).padding(horizontal = 7.dp, vertical = 3.dp),
                    )
                    epsLabel(t.eps).takeIf { it.isNotEmpty() }?.let { Text(it, fontSize = 11.5.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
                Text(
                    t.title.ifEmpty { "(tanpa judul)" }, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (active) Nn.Red else Nn.Tx,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                if (t.artist.isNotEmpty()) Text(t.artist, fontSize = 12.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            AnimatedVisibility(active && !loadingNow && ThemeAudio.playing, enter = fadeIn(tween(200)), exit = fadeOut(tween(120))) { EqualizerBars(ThemeAudio.playing, ThemeAudio.tap, width = 44.dp, height = 32.dp) }
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(if (active && !loadingNow) Nn.Red else Nn.S2)
                    .clickable {
                        ThemeAudio.toggle(ctx, songKey,
                            // 1) lagu penuh dari YouTube (innerTube, dicari saat Play; tidak ada → sumber berikutnya)
                            ThemeAudio.TrackSource {
                                when (val r = YouTubeAudio.resolve(t.title, t.artist)) {
                                    is YouTubeAudio.Found -> r.stream.let { s -> ThemeAudio.Audio(s.url, s.userAgent, s.isHls, s.id, onFail = { YouTubeAudio.failed(s) }) }
                                    is YouTubeAudio.Missing -> throw ThemeAudio.NoAudio(
                                        when (r.why) {
                                            YouTubeAudio.Why.NOT_FOUND -> "Lagu ini belum ada di YouTube maupun iTunes."
                                            YouTubeAudio.Why.REFUSED -> "YouTube menolak audio lagu ini. Coba lagi sebentar lagi."
                                            YouTubeAudio.Why.OFFLINE -> "Tidak bisa menghubungi YouTube. Periksa internet, lalu coba lagi."
                                        },
                                    )
                                }
                            },
                            // 2) pemutar resmi YouTube: calon berikutnya hanya bila videonya tidak bisa diputar di aplikasi
                            ThemeAudio.TrackSource { YouTubeAudio.video(t.title, t.artist, 0)?.let { ThemeAudio.Audio("yt", id = it, embed = true) } },
                            ThemeAudio.TrackSource { YouTubeAudio.video(t.title, t.artist, 1)?.let { ThemeAudio.Audio("yt", id = it, embed = true) } },
                            // 3) versi TV dari AnimeThemes
                            ThemeAudio.TrackSource("Versi TV") { t.audio.takeIf { it.isNotBlank() }?.let { ThemeAudio.Audio(it) } },
                            // 4) cuplikan 30 dtk iTunes
                            ThemeAudio.TrackSource("Cuplikan 30 dtk") {
                                (meta?.preview?.takeIf { it.isNotEmpty() }
                                    ?: AnimeExtras.themeMeta(t.title, t.artist)?.preview?.takeIf { it.isNotEmpty() })
                                    ?.let { ThemeAudio.Audio(it) }
                            },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (loadingNow) LoadingRing()
                else Icon(
                    NnIcons.get(if (active && ThemeAudio.playing) "pause" else "play", 2f), if (active && ThemeAudio.playing) "Jeda" else "Putar",
                    tint = if (active) Color.White else Nn.Tx, modifier = Modifier.size(18.dp),
                )
            }
        }
        if (active) ThemeAudio.embed?.let { id ->
            com.ninonime.app.ui.player.YtFrame(id, Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp)))
        }
        AnimatedVisibility(active, enter = fadeIn(tween(200)) + expandVertically(tween(220)), exit = fadeOut(tween(120)) + shrinkVertically(tween(160))) {
            Crossfade(loadingNow, animationSpec = tween(250), label = "audioState") { loading ->
                if (loading) LoadingAudioBar()
                else Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    ThemeProgress(
                        frac = if (drag >= 0f) drag else if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f, enabled = dur > 0,
                        onSeek = { drag = it; pos = (it * dur).toLong() },
                        onDone = { if (drag >= 0f && dur > 0) ThemeAudio.seekTo((drag * dur).toLong()); drag = -1f },
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(ThemeAudio.note, fontSize = 11.sp, color = Nn.Mu)
                        Text("${clock(pos)} / ${clock(dur)}", fontSize = 11.sp, color = Nn.Mu)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Tab SEASON (relasi / urutan musim)
// ---------------------------------------------------------------------------------------------------------------------

/** [onOpen] menerima entri yang diketuk; pemanggil langsung membuka Info anime itu. [busyId] = id AniList yang sedang dibuka (spinner, ketukan diabaikan). */
fun LazyListScope.seasonItems(x: DetailExtras, busyId: Int, side: Dp, onOpen: (RelatedAnime) -> Unit, onRefresh: () -> Unit) {
    item(key = "x_mal") { AniRow(x, x.relState == Load.LOADING, onRefresh, Modifier.padding(horizontal = side)) }
    when (x.relState) {
        Load.IDLE, Load.LOADING -> skeleton("x_sk", Skel.SEASON, 3, side)
        Load.ERROR -> item(key = "x_err") { StatusBox(errText(x.relErr), true, onRefresh) }
        Load.OK -> {
            if (x.relations.isEmpty()) item(key = "x_none") { StatusBox("Tidak ada musim atau relasi anime lain di AniList.", false, onRefresh) }
            items(x.relations, key = { "x_r${it.id}" }) { r -> RelationCard(r, r.id == busyId, Modifier.padding(horizontal = side).animateItem(fadeInSpec = tween(280), placementSpec = null, fadeOutSpec = null)) { if (busyId == 0) onOpen(r) } }
        }
    }
}

/** Kartu banner lebar 128dp: banner (cadangan sampul) + scrim gelap kiri & bawah, badge relasi, judul maks 2 baris, `format · tahun · N eps`. */
@Composable
private fun RelationCard(r: RelatedAnime, busy: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val ctx = LocalContext.current
    // Prequel / Sequel / Parent story = alur utama (badge merah); relasi lain (Side story, Spin-off, …) abu gelap transparan
    val main = r.relation.lowercase() in setOf("prequel", "sequel", "parent story")
    val shape = CardShape
    val img = r.banner.ifEmpty { r.cover }
    Box(modifier.fillMaxWidth().height(128.dp).clip(shape).background(Nn.S1).border(BorderStroke(1.dp, Nn.Line), shape).clickable(onClick = onClick)) {
        if (img.isNotEmpty()) AsyncImage(
            model = ImageRequest.Builder(ctx).data(img).crossfade(true).size(720, 256).build(), contentDescription = null,
            modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
        )
        // scrim: gelap di kiri (teks) dan di bawah, memudar ke kanan/atas
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color(0xF20B1018), 0.55f to Color(0xB30B1018), 1f to Color(0x1A0B1018))))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to Color(0xCC0B1018))))
        Column(Modifier.align(Alignment.CenterStart).fillMaxWidth(0.78f).padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                r.relation.ifEmpty { "Terkait" }, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
                color = if (main) Color.White else Nn.Tx,
                modifier = Modifier.clip(CircleShape).background(if (main) Nn.Red else Color.Black.copy(alpha = 0.55f)).padding(horizontal = 10.dp, vertical = 4.dp),
            )
            Text(r.title.ifEmpty { "(tanpa judul)" }, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Tx, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 19.sp)
            r.meta.takeIf { it.isNotEmpty() }?.let { Text(it, fontSize = 11.5.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        if (busy) CircularProgressIndicator(Modifier.align(Alignment.CenterEnd).padding(end = 16.dp).size(22.dp), color = Nn.Red, strokeWidth = 2.dp)
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Tab COVER (sampul & banner dari AniList)
// ---------------------------------------------------------------------------------------------------------------------

fun LazyListScope.coverItems(x: DetailExtras, side: Dp, onRefresh: () -> Unit) {
    item(key = "x_mal") {
        Column {
            AniRow(x, x.picsState == Load.LOADING, onRefresh, Modifier.padding(horizontal = side))
            x.viewing?.let { CoverViewer(it) { x.viewing = null } }
        }
    }
    when (x.picsState) {
        Load.IDLE, Load.LOADING -> skeleton("x_sk", Skel.COVER, 1, side)
        Load.ERROR -> item(key = "x_err") { StatusBox(errText(x.picsErr), true, onRefresh) }
        Load.OK -> {
            if (x.pics.isEmpty()) item(key = "x_none") { StatusBox("Belum ada gambar di AniList.", false, onRefresh) }
            // banner (lebar) satu per baris, poster 2 kolom
            items(x.pics.filter { it.wide }, key = { "x_w${it.url}" }) { w -> CoverCell(w.url, 19f / 6f, Modifier.padding(horizontal = side).animateItem(fadeInSpec = tween(280), placementSpec = null, fadeOutSpec = null)) { x.viewing = w.url } }
            items(x.pics.filter { !it.wide }.chunked(2), key = { "x_p${it.first().url}" }) { row ->
                Row(Modifier.fillMaxWidth().padding(horizontal = side).animateItem(fadeInSpec = tween(280), placementSpec = null, fadeOutSpec = null), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (u in row) CoverCell(u.url, 2f / 3f, Modifier.weight(1f)) { x.viewing = u.url }
                    repeat(2 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun CoverCell(url: String, ratio: Float, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val shape = RoundedCornerShape(12.dp)
    Box(modifier.fillMaxWidth().aspectRatio(ratio).clip(shape).background(Nn.S2).border(BorderStroke(1.dp, Nn.Line), shape).clickable(onClick = onClick)) {
        AsyncImage(
            model = ImageRequest.Builder(ctx).data(url).crossfade(true).size(if (ratio > 1f) 960 else 360, if (ratio > 1f) 300 else 540).build(), contentDescription = "Sampul",
            modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
        )
    }
}

/** Pratinjau layar penuh; ketuk di mana saja atau tombol kembali untuk menutup. */
@Composable
private fun CoverViewer(url: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.92f)).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                model = ImageRequest.Builder(ctx).data(url).crossfade(true).build(), contentDescription = "Sampul",
                modifier = Modifier.fillMaxWidth().padding(16.dp), contentScale = ContentScale.Fit,
            )
        }
    }
}
