package com.ninonime.desktop.ui.account

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.app.data.CosmeticItem
import com.ninonime.app.data.Cosmetics
import com.ninonime.app.data.Wallet
import com.ninonime.app.ui.common.NameDraft
import com.ninonime.app.ui.common.NameEditor
import com.ninonime.desktop.account.Looks
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Ask
import com.ninonime.desktop.ui.common.BackPill
import com.ninonime.desktop.ui.common.LinkText
import com.ninonime.desktop.ui.common.Notice
import com.ninonime.desktop.ui.common.Pill

internal enum class LooksTab(val label: String, val type: String) {
    FRAME("Avatar baru", Cosmetics.FRAME), CLASSIC("Avatar klasik", ""), NAME("Gaya nama", ""), PLATE("Nameplate", Cosmetics.NAMEPLATE), EFFECT("Efek profil", Cosmetics.EFFECT), BUNDLE("Bundle", "")
}

/** Yang sedang dicoba di pratinjau, sebelum dipakai atau dibeli. */
internal class Fitting {
    var deco by mutableStateOf<CosmeticItem?>(null); var classic by mutableStateOf("rank")
    var plate by mutableStateOf<CosmeticItem?>(null); var effect by mutableStateOf<CosmeticItem?>(null)
    val name = NameDraft()
    fun reset() { deco = Looks.equipped.frame; classic = Wallet.frame; plate = Looks.equipped.nameplate; effect = Looks.equipped.effect }
}

/** Dekorasi: pratinjau di satu sisi, pilihannya di sisi lain. Mencoba tidak langsung membeli. */
@Composable
internal fun LooksPage() {
    LaunchedEffect(Unit) { Looks.start(); if (Looks.catalog == null) Looks.loadShop() }
    var ask by remember { mutableStateOf<Offer?>(null) }
    Box(Modifier.fillMaxSize()) {
        LooksContent { ask = it }
        ask?.let { o -> Ask("Beli ${o.name}?", "${number(o.price.toLong())} koin dari ${number(Wallet.coins.toLong())} koinmu. Pembelian tidak bisa dibatalkan.", "Beli", { ask = null }) { ask = null; o.buy() } }
    }
}

/** Sesuatu yang akan dibeli dengan koin, setelah dikonfirmasi. */
internal class Offer(val name: String, val price: Int, val buy: () -> Unit)

@Composable
internal fun LooksContent(onBuy: (Offer) -> Unit) {
    val m = LocalMetrics.current
    var tab by rememberSaveable { mutableStateOf(LooksTab.FRAME) }
    val fit = remember { Fitting() }
    LaunchedEffect(Looks.equipped, Wallet.frame) { fit.reset() }
    val side = m.content >= 1000
    val grid = rememberLazyGridState()
    val head: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            BackPill()
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text("Dekorasi", fontSize = (m.h2 * 1.45f).coerceAtMost(46f).sp, fontWeight = FontWeight.Bold)
                Coins()
            }
        }
    }
    val tabs: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { LooksTab.entries.forEach { t -> Pill(t.label, tab == t, Nn.RedT) { tab = t; fit.reset() } } }
    }
    val cell = when (tab) { LooksTab.PLATE, LooksTab.BUNDLE -> 300.dp; LooksTab.EFFECT -> 150.dp; else -> 160.dp }
    Row(Modifier.fillMaxSize().padding(horizontal = m.pad.dp), Arrangement.spacedBy(m.pad.dp)) {
        if (side) Column(Modifier.width((m.content * .3f).coerceIn(330f, 460f).dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(top = 10.dp, bottom = 40.dp), Arrangement.spacedBy(18.dp)) { head(); Preview(tab, fit, onBuy) }
        Box(Modifier.weight(1f)) {
            LazyVerticalGrid(GridCells.Adaptive(cell), Modifier.fillMaxSize(), grid, PaddingValues(top = 10.dp, bottom = 40.dp, end = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                fun wide(key: String, body: @Composable () -> Unit) = item(key, { GridItemSpan(maxLineSpan) }) { body() }
                if (!side) { wide("kepala") { head() }; wide("coba") { Preview(tab, fit, onBuy) } }
                wide("tab") { tabs() }
                when {
                    tab == LooksTab.CLASSIC -> classicCells(fit)
                    tab == LooksTab.NAME -> wide("nama") { NameEditor(Account.displayName, fit.name, scroll = false, Modifier.widthIn(max = 760.dp)) }
                    Looks.catalog == null && Looks.failed -> wide("galat") { Notice("Toko belum bisa dimuat", "Cek internetmu, lalu coba lagi.", icon = "refresh", action = "Coba lagi") { Looks.loadShop() } }
                    Looks.catalog == null -> wide("tunggu") { Box(Modifier.fillMaxWidth().height(260.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp), Nn.Red, 3.dp) } }
                    tab == LooksTab.BUNDLE -> if (Looks.bundles.isEmpty()) wide("kosong") { Notice("Belum ada bundle", "Bundle baru muncul di sini saat dijual.", icon = "gift") } else items(Looks.bundles, { it.id }) { BundleCard(it, onBuy) }
                    else -> {
                        val worn = Looks.equipped.of(tab.type)
                        item("lepas") { NoneCell(tab, fit) }
                        items(Looks.catalog.orEmpty().filter { it.type == tab.type }.sortedByDescending { it.id == worn?.id || it.id in Looks.owned }, { it.id }) { CosmeticCell(it, tab, fit) }
                    }
                }
            }
            VerticalScrollbar(rememberScrollbarAdapter(grid), Modifier.align(Alignment.CenterEnd).fillMaxHeight())
        }
    }
}

/** Jumlah koin; bonus harian diambil dengan menekannya. */
@Composable
private fun Coins() = Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
    Text("${number(Wallet.coins.toLong())} koin", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Nn.Gold)
    if (Wallet.dailyReady) LinkText("Ambil bonus harian", icon = "gift", enabled = Looks.busy == null) { Looks.daily() }
}
