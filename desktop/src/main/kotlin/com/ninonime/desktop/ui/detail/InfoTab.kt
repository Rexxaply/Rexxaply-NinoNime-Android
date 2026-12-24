package com.ninonime.desktop.ui.detail

import com.ninonime.app.data.AnimeAbout
import com.ninonime.app.data.CastCharacter
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.CoverImage
import com.ninonime.app.data.DetailExtras
import com.ninonime.app.data.DetailTab
import com.ninonime.app.data.Load
import com.ninonime.app.data.MangaNext
import com.ninonime.app.data.MangaRel
import com.ninonime.app.data.RelatedAnime
import com.ninonime.app.data.StaffMember
import com.ninonime.app.data.ThemeSong

/** Tab halaman Info. [data] = bagian yang diambil dari AniList saat tabnya dibuka. */
enum class InfoTab(val label: String, val data: DetailTab? = null) {
    EPISODE("Episode"), CAST("Karakter & Staff", DetailTab.CAST), SONGS("Soundtrack", DetailTab.OST), SEASON("Season", DetailTab.SEASON), GALLERY("Galeri", DetailTab.COVER), COMMENTS("Komentar");

    companion object {
        /** Drama bukan dari AniList; film Drama tidak punya daftar episode. */
        fun of(cat: ContentCategory, single: Boolean): List<InfoTab> = entries.filter { t ->
            when (t) { EPISODE -> !single; COMMENTS -> true; else -> cat == ContentCategory.ANIME || cat == ContentCategory.DONGHUA }
        }
    }
}

/** Satu bagian yang menyusul: sedang dimuat, gagal ([error]), atau isinya. */
data class Piece<T>(val state: Load = Load.IDLE, val items: List<T> = emptyList(), val error: String = "")

data class MangaView(val rel: MangaRel, val label: String, val note: String?, val busy: Boolean)

/** Semua yang datang dari AniList, siap digambar. */
data class DetailMore(
    val about: AnimeAbout? = null, val chars: Piece<CastCharacter> = Piece(), val staff: List<StaffMember> = emptyList(),
    val songs: Piece<ThemeSong> = Piece(), val relations: Piece<RelatedAnime> = Piece(), val covers: Piece<CoverImage> = Piece(), val manga: MangaView? = null, val opening: Int = 0,
) {
    companion object {
        fun of(x: DetailExtras, m: MangaNext, opening: Int) = DetailMore(
            x.about, Piece(x.castState, x.chars, x.castErr), x.staff, Piece(x.themesState, x.themes, x.themesErr), Piece(x.relState, x.relations, x.relErr), Piece(x.picsState, x.pics, x.picsErr),
            m.rel?.let { MangaView(it, m.label, m.note, m.busy) }, opening,
        )
    }
}

/** Yang bisa dilakukan dari halaman Info. */
class DetailActions(
    val play: (Int) -> Unit = {}, val retry: () -> Unit = {}, val related: (RelatedAnime) -> Unit = {}, val manga: () -> Unit = {},
    val need: (InfoTab) -> Unit = {}, val reload: (InfoTab) -> Unit = {},
)
