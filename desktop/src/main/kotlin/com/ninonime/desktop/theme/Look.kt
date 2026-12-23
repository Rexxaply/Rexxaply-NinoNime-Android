package com.ninonime.desktop.theme

import androidx.compose.ui.graphics.Color
import com.ninonime.app.data.source.drama.DramaCountries
import com.ninonime.app.data.source.drama.DramaShelf

/** Wajah tiap jenis daftar: nama, keterangan, ikon, dan warnanya. Dipakai menu pintasan, judul seksi, dan halaman "Lihat semua". */
class Look(val title: String, val text: String, val icon: String, val accent: Color) {
    companion object {
        private val purple = Color(0xFFA78BFA)
        private fun icon(s: DramaShelf) = if (s.moviesOnly) "movie" else if (s == DramaShelf.LATEST_SERIES) "series" else "hot"
        fun of(kind: String, q: String = ""): Look = when (kind) {
            "season" -> Look("Update Terbaru", "Episode yang baru keluar, paling baru di atas.", "update", Color(0xFFFF8A4C))
            "hot" -> Look("Anime Terpopuler", "Yang paling banyak ditonton sekarang.", "hot", Nn.Gold)
            "anime" -> Look("Anime", "Semua seri anime, dari yang sedang tayang sampai yang klasik.", "anime", Nn.RedT)
            "donghua" -> Look("Donghua", "Animasi Tiongkok: kultivasi, petualangan, dan dunia para dewa.", "donghua", Color(0xFF4FD1C5))
            "drama" -> Look("Drama & Film", "Drama Korea, Jepang, Barat, dan film layar lebar.", "drama", purple)
            "end" -> Look("Baru Tamat", "Episodenya sudah lengkap, tinggal maraton.", "end", Nn.Ok)
            "movie" -> Look("Movie", "Film anime dan donghua untuk sekali duduk.", "movie", Color(0xFF60A5FA))
            "genre" -> Look(q, "Anime bergenre $q.", "genre", Nn.RedT)
            DramaShelf.GENRE -> Look(q, "Drama dan film bergenre $q.", "genre", purple)
            DramaShelf.COUNTRY -> Look(DramaCountries.byCode(q)?.name ?: q, "Drama dan film dari negara ini.", "country", purple)
            else -> DramaShelf.fromKind(kind)?.let { Look(it.title, it.sub + ".", icon(it), purple) } ?: Look("Semua", "", "series", Nn.RedT)
        }
    }
}
