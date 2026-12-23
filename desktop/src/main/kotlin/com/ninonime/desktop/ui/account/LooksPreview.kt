package com.ninonime.desktop.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.app.data.Cosmetics
import com.ninonime.app.data.Exp
import com.ninonime.app.data.Level
import com.ninonime.app.data.Wallet
import com.ninonime.desktop.account.Looks
import com.ninonime.desktop.account.Profiles
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.GhostButton
import com.ninonime.desktop.ui.common.MainButton
import com.ninonime.desktop.ui.profile.ProfileBanner

/** Kartu profil dengan dekorasi yang sedang dicoba, dan satu tombol: pakai, beli, atau lepas. */
@Composable
internal fun Preview(tab: LooksTab, fit: Fitting, onBuy: (Offer) -> Unit) {
    val p = Account.profile
    val lv = Level.of(p?.exp ?: 0, p?.role.orEmpty())
    val shape = RoundedCornerShape(26.dp)
    BoxWithConstraints { Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // efek yang sedang dicoba tampil utuh, jadi kartunya tinggi dan tombolnya pindah ke atas supaya tetap terlihat
        val tall = tab == LooksTab.EFFECT && fit.effect != null && this@BoxWithConstraints.maxWidth <= 480.dp
        if (tall) Action(tab, fit, onBuy)
        Box(Modifier.fillMaxWidth().heightIn(min = if (tall) this@BoxWithConstraints.maxWidth * EFFECT_TALL else 0.dp).clip(shape).background(Nn.S1)) {
            Column {
                ProfileBanner(Profiles.me, Modifier.fillMaxWidth().height(110.dp))
                Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 18.dp), Arrangement.spacedBy(8.dp)) {
                    Avatar(96f, Modifier.lifted(70f), deco = fit.deco, classic = fit.classic)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(Account.displayName, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        RankLabel(lv, 46f)
                        Box(Modifier.fillMaxWidth().height(74.dp).clip(RoundedCornerShape(18.dp)).background(Nn.S2)) {
                            fit.plate?.let { Plate(it, Modifier.matchParentSize()) }
                            Row(Modifier.fillMaxSize().padding(horizontal = 18.dp), Arrangement.spacedBy(26.dp), Alignment.CenterVertically) { Stat("${lv.lv}", "Level"); Stat(number(p?.exp ?: 0), "EXP"); Stat("${Exp.daily?.streak ?: 0}", "Streak") }
                        }
                    }
                }
            }
            fit.effect?.let { Effect(it, Modifier.matchParentSize()) }
        }
        if (tab != LooksTab.BUNDLE && !tall) Action(tab, fit, onBuy)
    } }
}

/** Naik menimpa latar di atasnya, dan yang di bawahnya ikut naik. */
private fun Modifier.lifted(up: Float) = layout { x, c -> val y = up.dp.roundToPx(); val p = x.measure(c); layout(p.width, p.height - y) { p.place(0, -y) } }

@Composable
private fun Stat(value: String, label: String) = Column { Text(value, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1); Text(label, fontSize = 12.sp, color = Nn.Soft) }

@Composable
private fun Action(tab: LooksTab, fit: Fitting, onBuy: (Offer) -> Unit) {
    val busy = Looks.busy != null
    val wide = Modifier.fillMaxWidth()
    if (tab == LooksTab.CLASSIC) {
        val id = fit.classic; val shop = Wallet.shop.firstOrNull { it.id == id }
        val note = when { Looks.equipped.frame != null && id == Wallet.frame -> "Avatar baru sedang dipakai, jadi bingkai klasik tertutup."; shop?.premium == true && id !in Wallet.owned -> "Khusus pendukung Trakteer."; else -> null }
        val price = shop?.price
        when {
            shop != null && id !in Wallet.owned && shop.premium -> GhostButton("Khusus pendukung", wide, icon = "lock", enabled = false) {}
            shop != null && id !in Wallet.owned && price != null -> BuyButton(price, busy) { onBuy(Offer(shop.name, price) { Looks.buyClassic(id) }) }
            id == Wallet.frame && Looks.equipped.frame != null -> MainButton("Lepas avatar baru", wide, busy = busy) { Looks.wear(Cosmetics.FRAME, null) }
            id == Wallet.frame -> GhostButton("Sedang dipakai", wide, icon = "check", enabled = false) {}
            else -> MainButton("Pakai", wide, busy = busy) { Looks.wearClassic(id) }
        }
        if (note != null) Text(note, fontSize = 13.sp, color = Nn.Mu)
        return
    }
    val item = when (tab) { LooksTab.FRAME -> fit.deco; LooksTab.PLATE -> fit.plate; else -> fit.effect }
    val worn = Looks.equipped.of(tab.type)
    val price = item?.let(Looks::price)
    when {
        item?.id == worn?.id -> if (worn == null) GhostButton("Pilih untuk mencoba", wide, enabled = false) {} else GhostButton("Lepas ${worn.name}", wide, icon = "x", enabled = !busy) { Looks.wear(tab.type, null) }
        item == null -> MainButton("Lepas", wide, busy = busy) { Looks.wear(tab.type, null) }
        item.id in Looks.owned -> MainButton("Pakai", wide, busy = busy) { Looks.wear(tab.type, item) }
        price != null && item.obtain == "shop" -> BuyButton(price, busy) { onBuy(Offer(item.name, price) { Looks.buy(item) }) }
        else -> GhostButton("Tidak dijual", wide, icon = "lock", enabled = false) {}
    }
}

@Composable
internal fun BuyButton(price: Int, busy: Boolean, onClick: () -> Unit) {
    val enough = Wallet.coins >= price
    MainButton(if (enough) "Beli, ${number(price.toLong())} koin" else "Kurang ${number((price - Wallet.coins).toLong())} koin", Modifier.fillMaxWidth(), busy = busy, enabled = enough, onClick = onClick)
}
