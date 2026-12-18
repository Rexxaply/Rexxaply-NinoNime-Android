package com.ninonime.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ninonime.app.data.Account
import com.ninonime.app.data.CosmeticBundle
import com.ninonime.app.data.CosmeticItem
import com.ninonime.app.data.Cosmetics
import com.ninonime.app.data.ShopNews
import com.ninonime.app.data.Supa
import com.ninonime.app.data.Wallet
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** Barang yang menunggu konfirmasi beli: satu bundle atau satu item. */
private sealed class Pending {
    abstract val name: String
    abstract val price: Int
    class OfBundle(val b: CosmeticBundle, override val price: Int, val ownedCount: Int) : Pending() { override val name get() = b.name }
    class OfItem(val item: CosmeticItem, override val price: Int) : Pending() { override val name get() = item.name }
}

private val TYPE_LABEL = mapOf(Cosmetics.FRAME to "Bingkai avatar", Cosmetics.NAMEPLATE to "Nameplate", Cosmetics.EFFECT to "Efek profil")
private val RARITY = mapOf(
    "common" to ("Biasa" to Color(0xFFA3ACBD)), "rare" to ("Langka" to Color(0xFF5AA9FF)), "epic" to ("Epik" to Color(0xFFB07CFF)),
    "legendary" to ("Legendaris" to Color(0xFFF2B33D)), "special" to ("Spesial" to Color(0xFFFF6B8A)),
)

/** Lebar konten mulai dianggap tablet. */
private val WIDE = 600.dp
private const val TAB_BUNDLE = "bundle"
private const val TAB_CLASSIC = "klasik"
private val TABS = listOf(TAB_BUNDLE to "Bundle", Cosmetics.FRAME to "Avatar", Cosmetics.NAMEPLATE to "Nameplate", Cosmetics.EFFECT to "Efek profil", TAB_CLASSIC to "Klasik")

/**
 * Store bertab: Bundle · Avatar · Nameplate · Efek profil · Klasik. Tab dengan barang baru yang belum dilihat berlabel NEW (lihat [com.ninonime.app.data.ShopNews]).
 * Tab item: pratinjau besar di atas (berganti saat kotak di grid diketuk) lalu grid. Pembelian lewat RPC purchase_bundle / purchase_cosmetic;
 * harga, diskon, saldo, dan kepemilikan diputuskan server, layar hanya menampilkan dan meminta konfirmasi. [classic] = isi tab Klasik (bingkai lama).
 */
@Composable
internal fun CosmeticStore(classic: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    var bundles by remember { mutableStateOf<List<CosmeticBundle>?>(null) }
    var items by remember { mutableStateOf<List<CosmeticItem>?>(null) }
    var owned by remember { mutableStateOf<Set<String>>(emptySet()) }
    var discount by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<Pending?>(null) }
    var tab by rememberSaveable { mutableStateOf(TAB_BUNDLE) }
    var seen by remember { mutableStateOf(ShopNews.seen()) }
    val picked = remember { mutableStateMapOf<String, String>() }      // tab -> id item yang sedang dipratinjau
    val isDev = Account.profile?.role == "developer"

    LaunchedEffect(reload) {
        failed = false
        if (Supa.session == null) { bundles = emptyList(); items = emptyList(); return@LaunchedEffect }
        try {
            coroutineScope {
                val b = async { Cosmetics.bundles() }
                val c = async { Cosmetics.catalog() }
                val o = async { runCatching { Cosmetics.ownedIds() }.getOrDefault(emptySet()) }
                val d = async { Cosmetics.shopDiscount() }
                bundles = b.await()
                items = c.await().filter { it.obtain == "shop" && it.price != null }
                owned = o.await(); discount = d.await()
            }
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            failed = true
            if (bundles == null) bundles = emptyList()
            if (items == null) items = emptyList()
        }
    }

    // id barang baru per tab (item bertanda baru dari admin, bundle 14 hari terakhir)
    val newIds: Map<String, List<String>> = remember(bundles, items) {
        val m = HashMap<String, List<String>>()
        m[TAB_BUNDLE] = bundles.orEmpty().filter { it.isNew }.map { it.id }
        for (t in listOf(Cosmetics.FRAME, Cosmetics.NAMEPLATE, Cosmetics.EFFECT)) m[t] = items.orEmpty().filter { it.type == t && it.isNew }.map { it.id }
        m
    }
    // samakan penanda menu dengan isi Store yang benar-benar tampil (hanya setelah muat sukses)
    LaunchedEffect(newIds, failed) {
        if (!failed && bundles != null && items != null) ShopNews.sync(newIds.values.flatten().toSet())
    }
    // membuka tab = barang barunya sudah dilihat (label NEW di tab & menu Store hilang; tanda NEW di kartu/kotak tetap)
    LaunchedEffect(tab, newIds) {
        val ids = newIds[tab].orEmpty().filter { it !in seen }
        if (ids.isNotEmpty()) { ShopNews.markSeen(ids); seen = ShopNews.seen() }
    }

    fun buy(p: Pending) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                val r = when (p) { is Pending.OfBundle -> Cosmetics.buyBundle(p.b); is Pending.OfItem -> Cosmetics.buyItem(p.item) }
                r.coins?.let { Wallet.coins = it }
                owned = owned + when (p) { is Pending.OfBundle -> p.b.items.map { it.id }; is Pending.OfItem -> listOf(p.item.id) }
                NnToast.show(
                    if (p is Pending.OfBundle) "Bundle dibeli! ${r.added} item masuk ke koleksimu. Pasang lewat Edit Profil → Dekorasi."
                    else "Item dibeli! Pasang lewat Edit Profil → Dekorasi.",
                )
                runCatching { owned = Cosmetics.ownedIds() }
                runCatching { Wallet.refresh() }
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                NnToast.show(e.message ?: "Gagal membeli. Coba lagi.")
                runCatching { Wallet.refresh() }
            } finally { busy = false }
        }
    }

    // ---------- tab ----------
    val chips = TABS.map { (k, label) -> k to (if (newIds[k].orEmpty().any { it !in seen }) "$label · NEW" else label) }
    Box(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 10.dp).horizontalScroll(rememberScrollState())) {
        MorphChips(chips, tab, plain = false, idleFg = Nn.Soft, border = Color.Transparent, padH = 14.dp, padV = 9.dp, gap = 6.dp, fontSize = 13.sp) { tab = it }
    }
    val order = TABS.map { it.first }
    AnimatedContent(
        targetState = tab,
        transitionSpec = {
            val dir = if (order.indexOf(targetState) >= order.indexOf(initialState)) 1 else -1
            (fadeIn(tween(220, 60)) + slideInHorizontally(tween(260)) { it / 6 * dir }) togetherWith
                (fadeOut(tween(140)) + slideOutHorizontally(tween(200)) { -it / 6 * dir }) using SizeTransform(clip = false)
        },
        label = "storeTab",
    ) { t ->
        Column(Modifier.fillMaxWidth()) {
            when (t) {
                TAB_CLASSIC -> classic()
                TAB_BUNDLE -> {
                    val bl = bundles
                    when {
                        bl == null -> LoadingRow()
                        bl.isEmpty() && failed -> RetryRow { reload++ }
                        bl.isEmpty() -> Empty("Belum ada bundle yang dijual.")
                        // tablet (lebar ≥ 600dp): 2 kolom kartu supaya tidak melar
                        else -> BoxWithConstraints(Modifier.fillMaxWidth()) {
                            val cols = if (maxWidth >= WIDE) 2 else 1
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                for (row in bl.chunked(cols)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    for (b in row) {
                                        val price = Cosmetics.discounted(b.price, discount)
                                        val ownedCount = if (isDev) b.items.size else b.items.count { it.id in owned }
                                        Box(Modifier.weight(1f)) { BundleCard(b, price, discount, ownedCount, busy) { pending = Pending.OfBundle(b, price, ownedCount) } }
                                    }
                                    repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }
                    }
                }
                else -> {
                    val il = items?.filter { it.type == t }
                    when {
                        il == null -> LoadingRow()
                        il.isEmpty() && failed -> RetryRow { reload++ }
                        il.isEmpty() -> Empty("Belum ada ${TYPE_LABEL[t]?.lowercase() ?: "item"} yang dijual.")
                        else -> {
                            val sel = il.firstOrNull { it.id == picked[t] } ?: il.first()
                            val price = Cosmetics.discounted(sel.price ?: 0, discount)
                            val onBuy = { pending = Pending.OfItem(sel, price) }
                            // tablet: pratinjau di kiri, grid di kanan; HP: pratinjau di atas grid
                            BoxWithConstraints(Modifier.fillMaxWidth()) {
                                if (maxWidth >= WIDE) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
                                    Box(Modifier.weight(.42f)) { ItemSpotlight(sel, price, discount, isDev || sel.id in owned, busy, onBuy) }
                                    Box(Modifier.weight(.58f)) { ItemGrid(il, sel.id, owned, isDev, top = 0.dp) { picked[t] = it.id } }
                                } else Column(Modifier.fillMaxWidth()) {
                                    ItemSpotlight(sel, price, discount, isDev || sel.id in owned, busy, onBuy)
                                    ItemGrid(il, sel.id, owned, isDev) { picked[t] = it.id }
                                }
                            }
                        }
                    }
                }
            }
            if (t != TAB_CLASSIC) Text("Item yang sudah dibeli dipasang lewat Edit Profil → Dekorasi.", color = Nn.Mu, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 4.dp))
        }
    }

    // ---------- konfirmasi ----------
    pending?.let { p ->
        val after = Wallet.coins - p.price
        AlertDialog(
            onDismissRequest = { pending = null },
            containerColor = Nn.S1, titleContentColor = Nn.Tx, textContentColor = Nn.Soft,
            title = { Text("Beli ${p.name}?", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Harga ${p.price} koin. Koinmu sekarang ${Wallet.coins}, sisa ${after.coerceAtLeast(0)} setelah membeli.")
                    if (p is Pending.OfBundle && p.ownedCount > 0)
                        Text("${p.ownedCount} dari ${p.b.items.size} item sudah kamu punya. Harga bundle tetap sama; item yang sudah dimiliki tidak dobel.", color = Nn.Gold, fontSize = 13.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = { pending = null; buy(p) }, enabled = !busy && after >= 0) { Text("Beli", color = if (after >= 0) Nn.Gold else Nn.Mu, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("Batal", color = Nn.Mu) } },
        )
    }
}

@Composable
private fun Empty(text: String) {
    Text(text, color = Nn.Mu, fontSize = 13.sp, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Nn.S1).padding(16.dp))
}

@Composable
private fun NewTag(modifier: Modifier = Modifier) {
    Text("NEW", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = .5.sp,
        modifier = modifier.clip(RoundedCornerShape(6.dp)).background(Nn.Red).padding(horizontal = 5.dp, vertical = 1.dp))
}

/** Pratinjau besar item terpilih + nama, jenis, kelangkaan, harga, tombol beli. */
@Composable
private fun ItemSpotlight(item: CosmeticItem, price: Int, discount: Int, owned: Boolean, busy: Boolean, onBuy: () -> Unit) {
    val rarity = RARITY[item.rarity] ?: RARITY.getValue("common")
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Nn.S1).padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ItemPreview(item, Modifier.fillMaxWidth().height(if (item.type == Cosmetics.EFFECT) 220.dp else 150.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(item.name, color = Nn.Tx, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (item.isNew) NewTag()
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(TYPE_LABEL[item.type] ?: item.type, color = Nn.Mu, fontSize = 12.sp)
                    Text("·", color = Nn.Mu, fontSize = 12.sp)
                    Text(rarity.first, color = rarity.second, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                if (!owned) PriceText(if (discount > 0) item.price else null, price)
            }
            BuyButton(owned, busy, price, onBuy)
        }
    }
}

/** Grid kotak item. Jumlah kolom ikut lebar layar (kotak ±100dp; nameplate ±180dp), jadi di tablet tidak melar. Ketuk = pratinjau. */
@Composable
private fun ItemGrid(list: List<CosmeticItem>, selected: String, owned: Set<String>, isDev: Boolean, top: Dp = 12.dp, onPick: (CosmeticItem) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth().padding(top = top)) {
    val plate = list.firstOrNull()?.type == Cosmetics.NAMEPLATE
    val cols = ((maxWidth + 10.dp) / ((if (plate) 180.dp else 100.dp) + 10.dp)).toInt().coerceIn(if (plate) 2 else 3, if (plate) 4 else 7)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (row in list.chunked(cols)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (ci in row) {
                    val sel = ci.id == selected
                    val mine = isDev || ci.id in owned
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(
                            Modifier.fillMaxWidth().aspectRatio(if (plate) 2.6f else 1f).clip(RoundedCornerShape(14.dp)).background(Nn.S1)
                                .border(if (sel) 2.dp else 1.dp, if (sel) Nn.Gold else Nn.Line, RoundedCornerShape(14.dp)).clickable { onPick(ci) },
                        ) {
                            AsyncImage(ci.staticUrl, ci.name, Modifier.fillMaxSize().padding(6.dp), contentScale = ContentScale.Fit)
                            if (ci.isNew) NewTag(Modifier.align(Alignment.TopStart).padding(5.dp))
                            Box(Modifier.align(Alignment.TopEnd).padding(5.dp).size(20.dp).clip(CircleShape).background(if (mine) Nn.Ok else Color(0xCC0B1018)), contentAlignment = Alignment.Center) {
                                Icon(NnIcons.get(if (mine) "check" else "lock", 2f), if (mine) "Dimiliki" else "Belum dimiliki", tint = if (mine) Color(0xFF0B1018) else Color.White, modifier = Modifier.size(12.dp))
                            }
                        }
                        Text(ci.name, color = if (sel) Nn.Tx else Nn.Mu, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                repeat(cols - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun LoadingRow() {
    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
        Text("Memuat…", color = Nn.Mu, fontSize = 13.sp)
    }
}

@Composable
private fun RetryRow(onRetry: () -> Unit) {
    Text(
        "Gagal memuat. Ketuk untuk coba lagi.", color = Nn.Gold, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Nn.S1).clickable(onClick = onRetry).padding(14.dp),
    )
}

@Composable
private fun Chip(text: String, color: Color) {
    Text(text, color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(color.copy(alpha = .14f)).padding(horizontal = 8.dp, vertical = 3.dp))
}

/** Harga: harga coret (normal) bila lebih mahal dari harga akhir, lalu harga akhir berwarna emas. */
@Composable
private fun PriceText(normal: Int?, final: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (normal != null && normal > final) Text("$normal", color = Nn.Mu, fontSize = 12.5.sp, textDecoration = TextDecoration.LineThrough)
        Text(if (final == 0) "Gratis" else "$final koin", color = Nn.Gold, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
    }
}

/** Pratinjau animasi satu item, memakai komponen yang sama dengan profil supaya yang terlihat di toko = yang terlihat setelah dipasang. */
@Composable
private fun ItemPreview(item: CosmeticItem, modifier: Modifier = Modifier) {
    val p = Account.profile
    Box(modifier.clip(RoundedCornerShape(14.dp)).background(Nn.S2), contentAlignment = Alignment.Center) {
        when (item.type) {
            Cosmetics.FRAME -> CosmeticAvatar(p?.name ?: Account.displayName, p?.avatar.orEmpty(), Wallet.frame, p?.exp ?: 0, p?.role.orEmpty(), item, 96.dp)
            Cosmetics.NAMEPLATE -> NameplateBg(item, Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 12.dp).clip(RoundedCornerShape(12.dp)))
            else -> Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF3B4A7A), Color(0xFF6B4A8F))))) { EffectLayer(item, Modifier.fillMaxSize()) }
        }
    }
}

@Composable
private fun BundleCard(b: CosmeticBundle, price: Int, discount: Int, ownedCount: Int, busy: Boolean, onBuy: () -> Unit) {
    var shown by remember(b.id) { mutableStateOf(b.items.first()) }
    val allOwned = ownedCount >= b.items.size
    val normal = listOfNotNull(b.originalPrice, if (discount > 0) b.price else null).maxOrNull()
    val rarity = RARITY[b.rarity] ?: RARITY.getValue("epic")
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Nn.S1).border(1.dp, rarity.second.copy(alpha = .35f), RoundedCornerShape(20.dp)),
    ) {
        b.bannerUrl?.let { AsyncImage(it, null, Modifier.fillMaxWidth().aspectRatio(16f / 7f), contentScale = ContentScale.Crop) }
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (b.isNew) NewTag()
                    Chip(rarity.first, rarity.second)
                    if (b.isLimited) Chip("Terbatas", Nn.Red)
                    b.until?.let { Chip("Sampai " + java.text.SimpleDateFormat("d MMM", java.util.Locale.forLanguageTag("id-ID")).format(java.util.Date(it)), Nn.Soft) }
                }
                Text(b.name, color = Nn.Tx, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (b.description.isNotBlank()) Text(b.description, color = Nn.Mu, fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            // pratinjau animasi item yang dipilih; ketuk kotak di bawah untuk berganti
            ItemPreview(shown, Modifier.fillMaxWidth().height(if (shown.type == Cosmetics.EFFECT) 200.dp else 140.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                b.items.forEach { ci ->
                    val sel = ci.id == shown.id
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(
                            Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(12.dp)).background(Nn.S2)
                                .border(if (sel) 2.dp else 1.dp, if (sel) Nn.Gold else Nn.Line, RoundedCornerShape(12.dp)).clickable { shown = ci },
                            contentAlignment = Alignment.Center,
                        ) {
                            AsyncImage(ci.staticUrl, ci.name, Modifier.fillMaxSize().padding(6.dp), contentScale = ContentScale.Fit)
                        }
                        Text(TYPE_LABEL[ci.type] ?: ci.type, color = if (sel) Nn.Tx else Nn.Mu, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                // sisa kolom kosong supaya kotak tidak melebar ketika isi bundle sedikit
                repeat((3 - b.items.size).coerceAtLeast(0)) { Box(Modifier.weight(1f)) }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("${b.items.size} item", color = Nn.Mu, fontSize = 12.sp)
                    PriceText(normal, price)
                }
                BuyButton(allOwned, busy, price, onBuy)
            }
            if (ownedCount in 1 until b.items.size) Text("$ownedCount dari ${b.items.size} item sudah kamu punya.", color = Nn.Mu, fontSize = 12.sp)
        }
    }
}

@Composable
private fun BuyButton(owned: Boolean, busy: Boolean, price: Int, onBuy: () -> Unit) {
    when {
        owned -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(NnIcons.get("check", 2f), null, tint = Nn.Ok, modifier = Modifier.size(15.dp))
            Text("Dimiliki", color = Nn.Ok, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
        }
        busy -> CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
        else -> {
            val enough = Wallet.coins >= price
            Text(
                if (enough) "Beli" else "Koin kurang", color = if (enough) Color(0xFF0B1018) else Nn.Mu, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(CircleShape).background(if (enough) Nn.Gold else Nn.S2).clickable(enabled = enough, onClick = onBuy).padding(horizontal = 16.dp, vertical = 9.dp),
            )
        }
    }
}
