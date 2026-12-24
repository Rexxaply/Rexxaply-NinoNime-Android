package com.ninonime.desktop.ui.account

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.CosmeticBundle
import com.ninonime.app.data.CosmeticItem
import com.ninonime.app.data.Cosmetics
import com.ninonime.app.data.Level
import com.ninonime.app.data.Wallet
import com.ninonime.desktop.account.Looks
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.theme.clear
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.common.GhostButton
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press

private val RARITY = mapOf("common" to ("Biasa" to Color(0xFFA3ACBD)), "rare" to ("Langka" to Color(0xFF5AA9FF)), "epic" to ("Epik" to Color(0xFFB07CFF)), "legendary" to ("Legendaris" to Color(0xFFF2B33D)), "special" to ("Spesial" to Color(0xFFFF6B8A)))
internal fun rarity(id: String) = RARITY[id] ?: RARITY.getValue("common")

/** Kotak pilihan: gambarnya bergerak hanya saat disorot atau dipilih, supaya halamannya ringan. */
@Composable
private fun Cell(name: String, note: String, noteColor: Color, picked: Boolean, ratio: Float, mark: String? = null, onClick: () -> Unit, art: @Composable BoxScope.(Boolean) -> Unit) {
    val src = remember { MutableInteractionSource() }
    val over = src.hovered()
    val shape = RoundedCornerShape(18.dp)
    val edge by animateColorAsState(if (picked) Nn.Red else if (over) Nn.Mu.copy(alpha = .5f) else Nn.Mu.clear())
    Column(Modifier.fillMaxWidth().semantics { selected = picked }.press(src, shape, onClick = onClick).background(if (over) Nn.S2 else Nn.S1).border(2.dp, edge, shape).padding(10.dp), Arrangement.spacedBy(7.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(ratio).clip(RoundedCornerShape(12.dp)), Alignment.Center) {
            art(Looks.moving && (over || picked))
            if (mark != null) Text(mark, Modifier.align(Alignment.TopStart).background(if (mark == "Dipakai") Nn.Ok else Nn.Red, RoundedCornerShape(bottomEnd = 10.dp)).padding(horizontal = 9.dp, vertical = 3.dp), fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (mark == "Dipakai") Nn.Bg else Color.White)
        }
        Column(Modifier.padding(horizontal = 3.dp)) {
            Text(name, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(note, fontSize = 12.sp, color = noteColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private fun ratioOf(tab: LooksTab) = when (tab) { LooksTab.PLATE -> 448f / 84f; LooksTab.EFFECT -> 280f / 420f; else -> 1f }

@Composable
internal fun CosmeticCell(c: CosmeticItem, tab: LooksTab, fit: Fitting) {
    val picked = when (tab) { LooksTab.FRAME -> fit.deco; LooksTab.PLATE -> fit.plate; else -> fit.effect }?.id == c.id
    val mine = c.id in Looks.owned
    val worn = Looks.equipped.of(tab.type)?.id == c.id
    val price = Looks.price(c)
    val (label, color) = rarity(c.rarity)
    Cell(c.name, if (mine) "Milikmu" else if (price != null && c.obtain == "shop") "${number(price.toLong())} koin" else label, if (mine) Nn.Ok else color, picked, ratioOf(tab), if (worn) "Dipakai" else if (c.isNew) "Baru" else null, {
        when (tab) { LooksTab.FRAME -> fit.deco = c; LooksTab.PLATE -> fit.plate = c; else -> fit.effect = c }
    }) { move ->
        when (tab) {
            LooksTab.PLATE -> Plate(c, Modifier.fillMaxSize(), move)
            LooksTab.EFFECT -> Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF2B3558), Color(0xFF47335F))))) { Effect(c, Modifier.fillMaxSize(), move) }
            else -> Avatar(78f, move = move, deco = c)
        }
    }
}

@Composable
internal fun NoneCell(tab: LooksTab, fit: Fitting) {
    val none = when (tab) { LooksTab.FRAME -> fit.deco; LooksTab.PLATE -> fit.plate; else -> fit.effect } == null
    Cell(if (tab == LooksTab.FRAME) "Pakai yang klasik" else "Tanpa dekorasi", "Bawaan", Nn.Mu, none, ratioOf(tab), if (Looks.equipped.of(tab.type) == null) "Dipakai" else null, {
        when (tab) { LooksTab.FRAME -> fit.deco = null; LooksTab.PLATE -> fit.plate = null; else -> fit.effect = null }
    }) { move -> if (tab == LooksTab.FRAME) Avatar(78f, move = move, deco = null) else Ic("ban", size = 28.dp, tint = Nn.Mu) }
}

/** Bingkai rank yang sudah terbuka, lalu bingkai toko. */
internal fun LazyGridScope.classicCells(fit: Fitting) {
    val tier = tierNow()
    fun pick(id: String) { fit.classic = id; fit.deco = null }
    fun mark(id: String) = if (Wallet.frame == id && Looks.equipped.frame == null) "Dipakai" else null
    item("rank") { Cell("Ikuti rank", Level.ladder[tier].name, Level.ladder[tier].color, fit.deco == null && fit.classic == "rank", 1f, mark("rank"), { pick("rank") }) { Avatar(74f, move = it, deco = null, classic = "rank") } }
    items((tier downTo 0).toList(), { "rank:$it" }) { i ->
        val id = "rank:${i + 1}"
        Cell(Level.ladder[i].name, if (i == tier) "Rank kamu sekarang" else "Sudah terlewati", Nn.Mu, fit.deco == null && fit.classic == id, 1f, mark(id), { pick(id) }) { Avatar(74f, move = it, deco = null, classic = id) }
    }
    items(Wallet.shop, { it.id }) { f ->
        val mine = f.id in Wallet.owned
        Cell(f.name, if (mine) "Milikmu" else if (f.premium) "Khusus pendukung" else "${number((f.price ?: 0).toLong())} koin", if (mine) Nn.Ok else Nn.Gold, fit.deco == null && fit.classic == f.id, 1f, mark(f.id), { pick(f.id) }) { Avatar(74f, move = it, deco = null, classic = f.id) }
    }
}

@Composable
internal fun BundleCard(b: CosmeticBundle, onBuy: (Offer) -> Unit) {
    val price = Cosmetics.discounted(b.price, Looks.discount)
    val (label, color) = rarity(b.rarity)
    val mine = b.items.all { it.id in Looks.owned }
    Column(Modifier.fillMaxWidth().background(Nn.S1, RoundedCornerShape(20.dp)).padding(14.dp), Arrangement.spacedBy(12.dp)) {
        b.bannerUrl?.let { Cover(it, null, 400f, Modifier.fillMaxWidth().aspectRatio(16f / 7f).clip(RoundedCornerShape(14.dp))) }
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(label + if (b.isLimited) ", terbatas" else "", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = color)
            Text(b.name, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(b.items.joinToString(", ") { it.name }, fontSize = 13.sp, lineHeight = 19.sp, color = Nn.Mu, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (mine) GhostButton("Sudah kamu miliki", Modifier.fillMaxWidth(), icon = "check", enabled = false) {}
        else BuyButton(price, Looks.busy == b.id) { onBuy(Offer(b.name, price) { Looks.buy(b) }) }
    }
}
