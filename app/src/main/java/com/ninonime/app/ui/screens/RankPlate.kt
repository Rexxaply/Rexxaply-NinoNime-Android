package com.ninonime.app.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.Level

/**
 * Label nama rank: selalu bingkai rank v3 berornamen ([RankFrame]) sesuai rank pemiliknya. Tidak ada lagi tema label pilihan/toko:
 * [tier] hanya dipakai bila nama [rank] tidak dikenal. [height] = tinggi seluruh bingkai (badan dalamnya ±45%), [animate] menyalakan efek (ikut saklar efek),
 * [label] = teks utama (kosong = nama rank), [sub] = teks kedua yang lebih redup (mis. "Lv. 70").
 */
@Composable
internal fun RankPlate(rank: String, tier: Int, modifier: Modifier = Modifier, animate: Boolean = false, label: String? = null, sub: String? = null, height: Dp = 40.dp, emblem: Boolean = true) {
    val own = remember(rank) { Level.ladder.indexOfFirst { it.name.equals(rank, ignoreCase = true) } }
    val ti = (if (own >= 0) own else tier).coerceIn(0, RankTier.ALL.size - 1)
    val fx = LocalFxOn.current.value
    RankFrame(ti, label ?: rank, modifier, height, animate = animate && fx, sub = sub, emblem = emblem)
}
