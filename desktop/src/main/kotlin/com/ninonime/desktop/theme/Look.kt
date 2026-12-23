package com.ninonime.desktop.theme

import androidx.compose.ui.graphics.Color
import com.ninonime.app.data.source.drama.DramaCountries
import com.ninonime.app.data.source.drama.DramaShelf

/** Wajah tiap jenis daftar: nama, keterangan, ikon, dan warnanya. Dipakai menu pintasan, judul seksi, dan halaman "Lihat semua". */
class Look(val title: String, val text: String, val icon: String, val accent: Color) {
    companion object {
        private val purple = Color(0xFFA78BFA)
        fun of(kind: String, q: String = ""): Look = when (kind) {
            "season" -> Look("Update Terbaru", "Episode yang baru keluar, paling baru di atas.", "flame", Color(0xFFFF8A4C))
            "hot" -> Look("Anime Terpopuler", "Yang paling banyak ditonton sekarang.", "star", Nn.Gold)
            "anime" -> Look("Anime", "Semua seri anime, dari yang sedang tayang sampai yang klasik.", "play", Nn.RedT)
            "donghua" -> Look("Donghua", "Animasi Tiongkok: kultivasi, petualangan, dan dunia para dewa.", "sparkle", Color(0xFF4FD1C5))
            "drama" -> Look("Drama & Film", "Drama Korea, Jepang, Barat, dan film layar lebar.", "film", purple)
            "end" -> Look("Baru Tamat", "Episodenya sudah lengkap, tinggal maraton.", "done", Nn.Ok)
            "movie" -> Look("Movie", "Film anime dan donghua untuk sekali duduk.", "layers", Color(0xFF60A5FA))
            "genre" -> Look(q, "Anime bergenre $q.", "tag", Nn.RedT)
            DramaShelf.GENRE -> Look(q, "Drama dan film bergenre $q.", "tag", purple)
            DramaShelf.COUNTRY -> Look(DramaCountries.byCode(q)?.name ?: q, "Drama dan film dari negara ini.", "film", purple)
            else -> DramaShelf.fromKind(kind)?.let { Look(it.title, it.sub + ".", "film", purple) } ?: Look("Semua", "", "grid", Nn.RedT)
        }
    }
}
