package com.ninonime.app.ui.common

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.R
import com.ninonime.app.data.GenreArt
import com.ninonime.app.ui.theme.Nn

/** Gambar ikon sebuah genre. Ditulis satu per satu supaya tidak terbuang saat aplikasi dikecilkan. */
@DrawableRes
private fun genreIcon(name: String): Int = when (GenreArt.icon(name)) {
    "action" -> R.drawable.ic_genre_action; "adventure" -> R.drawable.ic_genre_adventure; "animation" -> R.drawable.ic_genre_animation
    "biography" -> R.drawable.ic_genre_biography; "comedy" -> R.drawable.ic_genre_comedy; "crime" -> R.drawable.ic_genre_crime
    "documentary" -> R.drawable.ic_genre_documentary; "drama" -> R.drawable.ic_genre_drama; "family" -> R.drawable.ic_genre_family
    "fantasy" -> R.drawable.ic_genre_fantasy; "game" -> R.drawable.ic_genre_game; "historical" -> R.drawable.ic_genre_historical
    "horror" -> R.drawable.ic_genre_horror; "isekai" -> R.drawable.ic_genre_isekai; "kids" -> R.drawable.ic_genre_kids
    "legal" -> R.drawable.ic_genre_legal; "magic" -> R.drawable.ic_genre_magic; "martial" -> R.drawable.ic_genre_martial
    "mecha" -> R.drawable.ic_genre_mecha; "medical" -> R.drawable.ic_genre_medical; "murim" -> R.drawable.ic_genre_murim
    "music" -> R.drawable.ic_genre_music; "mystery" -> R.drawable.ic_genre_mystery; "news" -> R.drawable.ic_genre_news
    "psychological" -> R.drawable.ic_genre_psychological; "reality" -> R.drawable.ic_genre_reality; "reincarnation" -> R.drawable.ic_genre_reincarnation
    "romance" -> R.drawable.ic_genre_romance; "school" -> R.drawable.ic_genre_school; "scifi" -> R.drawable.ic_genre_scifi
    "show" -> R.drawable.ic_genre_show; "slice" -> R.drawable.ic_genre_slice; "soap" -> R.drawable.ic_genre_soap
    "sports" -> R.drawable.ic_genre_sports; "supernatural" -> R.drawable.ic_genre_supernatural; "talk" -> R.drawable.ic_genre_talk
    "thriller" -> R.drawable.ic_genre_thriller; "tv" -> R.drawable.ic_genre_tv; "war" -> R.drawable.ic_genre_war
    "western" -> R.drawable.ic_genre_western
    else -> R.drawable.ic_genre_other
}

/** Chip "Genre Pilihan" Ninokuu dan Drama & Film; ukuran dan warnanya sama dengan Genre Pilihan di Beranda NinoNime. */
@Composable
internal fun GenreChip(name: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.clip(shape).background(Brush.linearGradient(listOf(Nn.S2, Nn.S1))).border(1.dp, Nn.Line, shape).clickable(onClick = onClick)
            .padding(start = 12.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Icon(painterResource(genreIcon(name)), null, tint = Nn.RedT, modifier = Modifier.size(17.dp))
        Text(name, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Nn.Tx, maxLines = 1, softWrap = false)
    }
}
