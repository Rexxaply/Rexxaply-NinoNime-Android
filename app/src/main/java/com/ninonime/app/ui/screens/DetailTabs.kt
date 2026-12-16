package com.ninonime.app.ui.screens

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
import com.ninonime.app.data.MalMatch
import com.ninonime.app.data.StaffMember
import com.ninonime.app.data.ThemeKind
import com.ninonime.app.data.ThemeSong
import com.ninonime.app.ui.player.ThemeAudio
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.CancellationException

// ---------------------------------------------------------------------------------------------------------------------
// Tab halaman Detail: EPISODE · KARAKTER & STAFF · SOUNDTRACK. Data tab kedua & ketiga dimuat malas (saat tabnya dibuka) dari Jikan/AnimeThemes,
// jadi daftar episode tetap instan. Logika murni (pencocokan mal_id, pembaca JSON) di data/AnimeExtrasLogic.kt.
// ---------------------------------------------------------------------------------------------------------------------

enum class DetailTab(val label: String) { EPISODE("EPISODE"), CAST("KARAKTER & STAFF"), OST("SOUNDTRACK"), SEASON("SEASON"), COVER("COVER") }

enum class CastMode { CHARS, STAFF }

enum class Load { IDLE, LOADING, OK, ERROR }

/** Keadaan tab tambahan satu halaman Detail (dibuat per anime). */
@Stable
class DetailExtras {
    var mal by mutableStateOf<MalMatch?>(null); private set
    var malState by mutableStateOf(Load.IDLE); private set
    var malErr by mutableStateOf(""); private set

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

    var pics by mutableStateOf<List<String>>(emptyList()); private set
    var picsState by mutableStateOf(Load.IDLE); private set
    var picsErr by mutableStateOf(""); private set
    /** Gambar yang sedang dibuka layar penuh di tab COVER. */
    var viewing by mutableStateOf<String?>(null)

    var mode by mutableStateOf(CastMode.CHARS)
    var lang by mutableStateOf("Japanese")

    private val notFound = "Anime ini belum ditemukan di MyAnimeList."
    /** Sebab asli galat, singkat: "HTTP 429 (Rate limit)", "Network: …", "Parse error: …". */
    private fun msg(e: Exception) = e.message?.takeIf { it.isNotBlank() } ?: "Galat: ${e.javaClass.simpleName}"

    /** mal_id: dari katalog MAL langsung, selain itu dicari sekali & dicache. null + [malState] OK = memang tidak ketemu. */
    private suspend fun malId(a: Anime, force: Boolean): Int? {
        if (!force && malState == Load.OK) return mal?.malId
        malState = Load.LOADING
        return try {
            val m = AnimeExtras.malOf(a, force); mal = m; malState = Load.OK; m?.malId
        } catch (e: CancellationException) { malState = Load.IDLE; throw e }
        catch (e: Exception) { malErr = msg(e); malState = Load.ERROR; null }
    }

    suspend fun loadCast(a: Anime, force: Boolean = false) {
        if (castState == Load.LOADING || (!force && castState == Load.OK)) return
        castState = Load.LOADING
        try {
            val id = malId(a, force && mal == null)
            if (id == null) { castErr = if (malState == Load.ERROR) malErr else notFound; castState = Load.ERROR; return }
            val c = AnimeExtras.characters(id, force); val s = AnimeExtras.staff(id, force)
            chars = c; staff = s; castState = Load.OK
            val langs = AnimeExtrasLogic.languages(c)
            if (lang !in langs && langs.isNotEmpty()) lang = langs.first()
        } catch (e: CancellationException) { castState = Load.IDLE; throw e }
        catch (e: Exception) { castErr = msg(e); castState = Load.ERROR }
    }

    suspend fun loadThemes(a: Anime, force: Boolean = false) {
        if (themesState == Load.LOADING || (!force && themesState == Load.OK)) return
        themesState = Load.LOADING
        try {
            val id = malId(a, force && mal == null)
            if (id == null) { themesErr = if (malState == Load.ERROR) malErr else notFound; themesState = Load.ERROR; return }
            themes = AnimeExtras.themes(id, force); themesState = Load.OK
        } catch (e: CancellationException) { themesState = Load.IDLE; throw e }
        catch (e: Exception) { themesErr = msg(e); themesState = Load.ERROR }
    }

    suspend fun loadRelations(a: Anime, force: Boolean = false) {
        if (relState == Load.LOADING || (!force && relState == Load.OK)) return
        relState = Load.LOADING
        try {
            val id = malId(a, force && mal == null)
            if (id == null) { relErr = if (malState == Load.ERROR) malErr else notFound; relState = Load.ERROR; return }
            relations = AnimeExtras.relations(id, force); relState = Load.OK
        } catch (e: CancellationException) { relState = Load.IDLE; throw e }
        catch (e: Exception) { relErr = msg(e); relState = Load.ERROR }
    }

    suspend fun loadPictures(a: Anime, force: Boolean = false) {
        if (picsState == Load.LOADING || (!force && picsState == Load.OK)) return
        picsState = Load.LOADING
        try {
            val id = malId(a, force && mal == null)
            if (id == null) { picsErr = if (malState == Load.ERROR) malErr else notFound; picsState = Load.ERROR; return }
            pics = AnimeExtras.pictures(id, force); picsState = Load.OK
        } catch (e: CancellationException) { picsState = Load.IDLE; throw e }
        catch (e: Exception) { picsErr = msg(e); picsState = Load.ERROR }
    }

    /** Tombol ↻: muat ulang tab yang terbuka; tab lainnya ikut dimuat ulang saat dibuka berikutnya. */
    suspend fun refresh(a: Anime, tab: DetailTab) {
        // tab lain (yang tidak sedang memuat) dikembalikan ke IDLE supaya dimuat ulang saat dibuka
        fun idleOthers(keep: DetailTab) {
            if (keep != DetailTab.CAST && castState != Load.LOADING) castState = Load.IDLE
            if (keep != DetailTab.OST && themesState != Load.LOADING) themesState = Load.IDLE
            if (keep != DetailTab.SEASON && relState != Load.LOADING) relState = Load.IDLE
            if (keep != DetailTab.COVER && picsState != Load.LOADING) picsState = Load.IDLE
        }
        idleOthers(tab)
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
private fun MalRow(x: DetailExtras, busy: Boolean, onRefresh: () -> Unit, modifier: Modifier = Modifier) {
    val label = when {
        busy -> "MAL: memuat..."                                      // tab ini sedang (memuat ulang) data
        x.mal != null -> "MAL: ${x.mal?.title.orEmpty()}"
        x.malState == Load.LOADING || x.malState == Load.IDLE -> "MAL: memuat..."
        x.malState == Load.ERROR -> "MAL: gagal dimuat"
        else -> "MAL: tidak ditemukan"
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

private fun LazyListScope.skeleton(prefix: String, count: Int, h: Dp, side: Dp) {
    items(count, key = { "$prefix$it" }) { Box(Modifier.padding(horizontal = side).card().height(h)) }
}

// ---------------------------------------------------------------------------------------------------------------------
// Tab KARAKTER & STAFF
// ---------------------------------------------------------------------------------------------------------------------

fun LazyListScope.castItems(x: DetailExtras, side: Dp, onRefresh: () -> Unit) {
    item(key = "x_mal") { MalRow(x, x.castState == Load.LOADING, onRefresh, Modifier.padding(horizontal = side)) }
    when (x.castState) {
        Load.IDLE, Load.LOADING -> skeleton("x_sk", 4, 84.dp, side)
        Load.ERROR -> item(key = "x_err") { StatusBox(errText(x.castErr), true, onRefresh) }
        Load.OK -> {
            item(key = "x_ctl") { CastControls(x, Modifier.padding(horizontal = side)) }
            if (x.mode == CastMode.CHARS) {
                if (x.chars.isEmpty()) item(key = "x_none") { StatusBox("Belum ada data karakter di MyAnimeList.", false, onRefresh) }
                val langs = AnimeExtrasLogic.languages(x.chars)
                val lang = if (x.lang in langs) x.lang else langs.firstOrNull() ?: x.lang
                items(x.chars, key = { "x_c${it.id}" }) { c -> CharacterCard(c, lang, Modifier.padding(horizontal = side)) }
            } else {
                if (x.staff.isEmpty()) item(key = "x_none") { StatusBox("Belum ada data staff di MyAnimeList.", false, onRefresh) }
                items(x.staff, key = { "x_s${it.person.id}" }) { s -> StaffCard(s, Modifier.padding(horizontal = side)) }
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

fun LazyListScope.soundtrackItems(x: DetailExtras, side: Dp, onRefresh: () -> Unit) {
    item(key = "x_mal") { MalRow(x, x.themesState == Load.LOADING, onRefresh, Modifier.padding(horizontal = side)) }
    when (x.themesState) {
        Load.IDLE, Load.LOADING -> skeleton("x_sk", 4, 68.dp, side)
        Load.ERROR -> item(key = "x_err") { StatusBox(errText(x.themesErr), true, onRefresh) }
        Load.OK -> {
            if (x.themes.isEmpty()) item(key = "x_none") { StatusBox("Daftar lagu belum tersedia di MyAnimeList.", false, onRefresh) }
            for (kind in ThemeKind.entries) {
                val list = x.themes.filter { it.kind == kind }
                if (list.isEmpty()) continue
                item(key = "x_h${kind.name}") {
                    Text(
                        (if (kind == ThemeKind.OP) "Opening (OP) " else "Ending (ED) ") + "(${list.size})", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Nn.Tx,
                        modifier = Modifier.padding(horizontal = side).padding(top = 4.dp),
                    )
                }
                items(list, key = { "x_t${it.kind.name}${it.no}" }) { t -> ThemeCard(t, Modifier.padding(horizontal = side)) }
            }
        }
    }
}

private fun epsLabel(raw: String): String {
    val t = raw.trim().replaceFirst(Regex("""^eps?\.?\s*""", RegexOption.IGNORE_CASE), "")
    return if (t.isEmpty()) "" else "Episode $t"
}

@Composable
private fun ThemeCard(t: ThemeSong, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val current = t.audio.isNotEmpty() && ThemeAudio.url == t.audio
    val shape = CardShape
    Row(
        modifier.fillMaxWidth().clip(shape).background(Nn.S1).border(BorderStroke(1.dp, if (current) Nn.Red.copy(alpha = 0.6f) else Nn.Line), shape).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "${t.kind.name}${t.no}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Nn.RedT, textAlign = TextAlign.Center, maxLines = 1, softWrap = false,
            modifier = Modifier.width(38.dp).clip(RoundedCornerShape(8.dp)).background(Nn.Red.copy(alpha = 0.14f)).padding(vertical = 6.dp),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(t.title.ifEmpty { "(tanpa judul)" }, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Nn.Tx, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (t.artist.isNotEmpty()) Text(t.artist, fontSize = 12.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis)
            epsLabel(t.eps).takeIf { it.isNotEmpty() }?.let { Text(it, fontSize = 11.5.sp, color = Nn.Mu.copy(alpha = 0.8f), maxLines = 1) }
        }
        if (t.audio.isNotEmpty()) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(if (current) Nn.Red else Nn.S2).clickable { ThemeAudio.toggle(ctx, t.audio) },
                contentAlignment = Alignment.Center,
            ) {
                if (current && ThemeAudio.loading) CircularProgressIndicator(Modifier.size(18.dp), color = androidx.compose.ui.graphics.Color.White, strokeWidth = 2.dp)
                else Icon(
                    NnIcons.get(if (current && ThemeAudio.playing) "pause" else "play", 2f), if (current && ThemeAudio.playing) "Jeda" else "Putar",
                    tint = if (current) androidx.compose.ui.graphics.Color.White else Nn.Tx, modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Tab SEASON (relasi / urutan musim)
// ---------------------------------------------------------------------------------------------------------------------

/** [onOpen] menerima judul entri yang diketuk; pemanggil membukanya lewat pencarian dalam aplikasi. */
fun LazyListScope.seasonItems(x: DetailExtras, side: Dp, onOpen: (String) -> Unit, onRefresh: () -> Unit) {
    item(key = "x_mal") { MalRow(x, x.relState == Load.LOADING, onRefresh, Modifier.padding(horizontal = side)) }
    when (x.relState) {
        Load.IDLE, Load.LOADING -> skeleton("x_sk", 3, 64.dp, side)
        Load.ERROR -> item(key = "x_err") { StatusBox(errText(x.relErr), true, onRefresh) }
        Load.OK -> {
            if (x.relations.isEmpty()) item(key = "x_none") { StatusBox("Tidak ada musim atau relasi anime lain di MyAnimeList.", false, onRefresh) }
            items(x.relations, key = { "x_r${it.malId}" }) { r -> RelationCard(r, Modifier.padding(horizontal = side)) { onOpen(r.title) } }
        }
    }
}

@Composable
private fun RelationCard(r: RelatedAnime, modifier: Modifier = Modifier, onClick: () -> Unit) {
    // Prequel / Sequel / Parent story = alur utama (aksen merah); relasi lain (Side story, Spin-off, …) abu-abu
    val main = r.relation.lowercase() in setOf("prequel", "sequel", "parent story")
    Row(
        modifier.card().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            r.relation.ifEmpty { "Terkait" }, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
            color = if (main) Nn.RedT else Nn.Mu,
            modifier = Modifier.clip(CircleShape).background(if (main) Nn.Red.copy(alpha = 0.16f) else Nn.S2).padding(horizontal = 10.dp, vertical = 5.dp),
        )
        Text(r.title.ifEmpty { "(tanpa judul)" }, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Nn.Tx, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text("›", fontSize = 18.sp, color = Nn.Mu)
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Tab COVER (galeri gambar poster dari MyAnimeList)
// ---------------------------------------------------------------------------------------------------------------------

fun LazyListScope.coverItems(x: DetailExtras, fallback: String, side: Dp, onRefresh: () -> Unit) {
    item(key = "x_mal") {
        Column {
            MalRow(x, x.picsState == Load.LOADING, onRefresh, Modifier.padding(horizontal = side))
            x.viewing?.let { CoverViewer(it) { x.viewing = null } }
        }
    }
    when (x.picsState) {
        Load.IDLE, Load.LOADING -> skeleton("x_sk", 2, 200.dp, side)
        Load.ERROR -> item(key = "x_err") { StatusBox(errText(x.picsErr), true, onRefresh) }
        Load.OK -> {
            val list = x.pics.ifEmpty { listOfNotNull(fallback.takeIf { it.isNotEmpty() }) }
            if (list.isEmpty()) item(key = "x_none") { StatusBox("Belum ada gambar di MyAnimeList.", false, onRefresh) }
            items(list.chunked(2), key = { "x_p${it.first()}" }) { row ->
                Row(Modifier.fillMaxWidth().padding(horizontal = side), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (u in row) CoverCell(u, Modifier.weight(1f)) { x.viewing = u }
                    repeat(2 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun CoverCell(url: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val shape = RoundedCornerShape(12.dp)
    Box(modifier.aspectRatio(2f / 3f).clip(shape).background(Nn.S2).border(BorderStroke(1.dp, Nn.Line), shape).clickable(onClick = onClick)) {
        AsyncImage(
            model = ImageRequest.Builder(ctx).data(url).crossfade(true).size(360, 540).build(), contentDescription = "Sampul",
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
