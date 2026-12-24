package com.ninonime.app.data

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException

// Keadaan tab halaman Info, dipakai HP dan PC. Tampilannya ada di masing-masing aplikasi.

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
    /** Manga di balik anime ini dan keterangan judulnya; ikut datang bersama relasinya. */
    var manga by mutableStateOf<MangaRel?>(null); private set
    var about by mutableStateOf<AnimeAbout?>(null); private set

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
        guarded(a, force, { s, e -> relState = s; relErr = e }) { m ->
            val r = AnimeExtras.relations(m.anilistId, force)
            about = AnimeExtras.about(m.anilistId)
            // season lanjutan kadang tidak ditautkan ke manganya di AniList: dilihat dari season sebelumnya, sekali saja
            manga = AnimeExtras.manga(m.anilistId) ?: r.firstOrNull { it.relation == "Prequel" }?.let { p -> try { AnimeExtras.manga(p.id) } catch (e: CancellationException) { throw e } catch (e: Exception) { null } }
            relations = r
        }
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
