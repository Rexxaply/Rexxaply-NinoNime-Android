package com.ninonime.desktop.ui.account

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.app.data.CosmeticItem
import com.ninonime.app.data.Level
import com.ninonime.app.data.LevelInfo
import com.ninonime.app.data.Supa
import com.ninonime.app.data.Wallet
import com.ninonime.app.ui.screens.LocalFxOn
import com.ninonime.app.ui.screens.RankPlate
import com.ninonime.desktop.account.Looks
import com.ninonime.desktop.images.rememberMotion
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Cover

/** Bingkai klasik: gambar WebP bergerak milik HP. "rank" mengikuti rank sekarang, "rank:N" rank tertentu, "sov_NN" dari toko. */
internal fun classicFile(frame: String, tier: Int): String {
    val n = if (frame.startsWith("rank:")) frame.drop(5).toIntOrNull() ?: (tier + 1) else tier + 1
    return if (frame.startsWith("sov_")) "bingkai/sov_av_s${frame.drop(4)}.webp" else "bingkai/sov_av_r${n.coerceIn(1, 8)}.webp"
}
internal fun tierNow(): Int { val p = Account.profile; val lv = Level.of(p?.exp ?: 0, p?.role.orEmpty()).lv; return Level.ladder.indexOfFirst { lv in it.from..it.to }.coerceAtLeast(0) }

/** Lubang foto di gambar bingkai klasik: 120 dari 256. */
private const val CLASSIC = 256f / 120f

/**
 * Foto profil dengan bingkainya. Dekorasi baru ([deco]) didahulukan, tanpa itu memakai bingkai klasik.
 * Tempatnya 1,5 kali [size] supaya sayap dan api bingkainya tidak menimpa tulisan di sebelahnya.
 */
@Composable
fun Avatar(size: Float, modifier: Modifier = Modifier, move: Boolean = Looks.moving, deco: CosmeticItem? = Looks.equipped.frame, classic: String = Wallet.frame) {
    Box(modifier.size((size * 1.5f).dp), Alignment.Center) {
        Photo(size)
        val art by rememberMotion(if (deco == null) classicFile(classic, tierNow()) else if (move) deco.animatedUrl else deco.staticUrl, move)
        art?.let { Image(it, null, Modifier.requiredSize((if (deco != null) size * deco.scale else (size - size * .06f) * CLASSIC).dp), filterQuality = FilterQuality.High) }
    }
}

@Composable
private fun Photo(size: Float) = Box(Modifier.size(size.dp).clip(CircleShape).background(Nn.S2), Alignment.Center) {
    val url = Account.profile?.avatar?.takeIf { it.isNotBlank() }?.let { Supa.publicUrl("avatars", it) }.orEmpty()
    if (url.isEmpty()) Text(Account.displayName.take(1).uppercase().ifEmpty { "?" }, fontSize = (size * .4f).sp, fontWeight = FontWeight.Bold, color = Nn.Gold) else Cover(url, null, size, Modifier.fillMaxSize())
}

/** Label rank bergambar yang sama dengan di HP. */
@Composable
fun RankLabel(info: LevelInfo, height: Float = 44f, modifier: Modifier = Modifier, withLevel: Boolean = true) = FxScope {
    RankPlate(info.rank, tierNow(), modifier, animate = true, sub = if (withLevel) "Lv. ${info.lv}" else null, height = height.dp)
}

/** Efek label mengikuti sakelar "Animasi dekorasi". */
@Composable
internal fun FxScope(content: @Composable () -> Unit) {
    val on = remember { derivedStateOf { Looks.moving } }
    CompositionLocalProvider(LocalFxOn provides on, content = content)
}
