package com.ninonime.app.ui.screens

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

enum class DetailTab(val label: String) { EPISODE("EPISODE"), CAST("KARAKTER & STAFF"), OST("SOUNDTRACK") }

enum class CastMode { CHARS, STAFF }

enum class Load { IDLE, LOADING, OK, ERROR }

/** Keadaan tab tambahan satu halaman Detail (dibuat per anime). */
@Stable
class DetailExtras {
    var mal by mutableStateOf<MalMatch?>(null); private set
    var malState by mutableStateOf(Load.IDLE); private set

    var chars by mutableStateOf<List<CastCharacter>>(emptyList()); private set
    var staff by mutableStateOf<List<StaffMember>>(emptyList()); private set
    var castState by mutableStateOf(Load.IDLE); private set
    var castErr by mutableStateOf(""); private set

    var themes by mutableStateOf<List<ThemeSong>>(emptyList()); private set
    var themesState by mutableStateOf(Load.IDLE); private set
    var themesErr by mutableStateOf(""); private set

    var mode by mutableStateOf(CastMode.CHARS)
    var lang by mutableStateOf("Japanese")

    private val notFound = "Anime ini belum ditemukan di MyAnimeList."
    private fun msg(e: Exception) = e.message?.takeIf { it.isNotBlank() } ?: "Gagal memuat data."

    /** mal_id: dari katalog MAL langsung, selain itu dicari sekali & dicache. null + [malState] OK = memang tidak ketemu. */
    private suspend fun malId(a: Anime, force: Boolean): Int? {
        if (!force && malState == Load.OK) return mal?.malId
        malState = Load.LOADING
        return try {
            val m = AnimeExtras.malOf(a, force); mal = m; malState = Load.OK; m?.malId
        } catch (e: CancellationException) { malState = Load.IDLE; throw e }
        catch (e: Exception) { malState = Load.ERROR; null }
    }

    suspend fun loadCast(a: Anime, force: Boolean = false) {
        if (castState == Load.LOADING || (!force && castState == Load.OK)) return
        castState = Load.LOADING
        try {
            val id = malId(a, force && mal == null)
            if (id == null) { castErr = if (malState == Load.ERROR) "Tidak ada koneksi ke MyAnimeList." else notFound; castState = Load.ERROR; return }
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
            if (id == null) { themesErr = if (malState == Load.ERROR) "Tidak ada koneksi ke MyAnimeList." else notFound; themesState = Load.ERROR; return }
            themes = AnimeExtras.themes(id, force); themesState = Load.OK
        } catch (e: CancellationException) { themesState = Load.IDLE; throw e }
        catch (e: Exception) { themesErr = msg(e); themesState = Load.ERROR }
    }

    /** Tombol ↻: muat ulang tab yang terbuka; tab lainnya ikut dimuat ulang saat dibuka berikutnya. */
    suspend fun refresh(a: Anime, tab: DetailTab) {
        when (tab) {
            DetailTab.CAST -> { if (themesState != Load.LOADING) themesState = Load.IDLE; castState = Load.IDLE; loadCast(a, force = true) }
            DetailTab.OST -> { if (castState != Load.LOADING) castState = Load.IDLE; themesState = Load.IDLE; loadThemes(a, force = true) }
            DetailTab.EPISODE -> Unit
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Baris tab
// ---------------------------------------------------------------------------------------------------------------------

@Composable
fun DetailTabBar(selected: DetailTab, onSelect: (DetailTab) -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth()) {
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(1.dp).background(Nn.Line))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
            for (t in DetailTab.entries) {
                val on = t == selected
                Column(Modifier.clickable { onSelect(t) }) {
                    Text(
                        t.label, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp, maxLines = 1, softWrap = false,
                        color = if (on) Nn.Tx else Nn.Mu, modifier = Modifier.padding(top = 12.dp, bottom = 10.dp),
                    )
                    Box(Modifier.height(2.5.dp).fillMaxWidth().clip(RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp)).background(if (on) Nn.Red else androidx.compose.ui.graphics.Color.Transparent))
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Bagian bersama
// ---------------------------------------------------------------------------------------------------------------------

@Composable
private fun MalRow(x: DetailExtras, onRefresh: () -> Unit, modifier: Modifier = Modifier) {
    val label = when {
        x.mal != null -> "MAL: ${x.mal?.title.orEmpty()}"
        x.malState == Load.LOADING || x.malState == Load.IDLE -> "MAL: mencari…"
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
    item(key = "x_mal") { MalRow(x, onRefresh, Modifier.padding(horizontal = side)) }
    when (x.castState) {
        Load.IDLE, Load.LOADING -> skeleton("x_sk", 4, 84.dp, side)
        Load.ERROR -> item(key = "x_err") { StatusBox(x.castErr, true, onRefresh) }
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
    item(key = "x_mal") { MalRow(x, onRefresh, Modifier.padding(horizontal = side)) }
    when (x.themesState) {
        Load.IDLE, Load.LOADING -> skeleton("x_sk", 4, 68.dp, side)
        Load.ERROR -> item(key = "x_err") { StatusBox(x.themesErr, true, onRefresh) }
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
