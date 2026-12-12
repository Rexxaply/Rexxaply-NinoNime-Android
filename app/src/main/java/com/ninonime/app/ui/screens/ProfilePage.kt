package com.ninonime.app.ui.screens

import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.clipToBounds
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ninonime.app.data.Account
import com.ninonime.app.data.ApiError
import com.ninonime.app.data.Exp
import com.ninonime.app.data.Level
import com.ninonime.app.data.LikedAnime
import com.ninonime.app.data.ProfilEdit
import com.ninonime.app.data.PublicProfile
import com.ninonime.app.data.PublicProfiles
import com.ninonime.app.data.UserComment
import com.ninonime.app.data.WatchItem
import com.ninonime.app.data.Wallet
import com.ninonime.app.ui.common.NnField
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.launch

/** Lencana verifikasi ala Meta: segel biru bergerigi (bintang bulat 8 lekuk) dengan centang putih. */
@Composable
internal fun VerifiedBadge(size: androidx.compose.ui.unit.Dp = 16.dp) {
    androidx.compose.foundation.Canvas(Modifier.size(size)) {
        val w = this.size.minDimension; val c = w / 2f
        val lobes = 8; val rOut = c * 0.99f; val rIn = c * 0.84f
        val path = androidx.compose.ui.graphics.Path()
        val steps = 160
        for (i in 0..steps) {
            val t = i.toFloat() / steps * (2 * Math.PI).toFloat()
            // jari-jari bergelombang halus antara rIn dan rOut
            val r = rIn + (rOut - rIn) * (0.5f + 0.5f * Math.cos(lobes * t.toDouble()).toFloat())
            val x = c + r * Math.cos(t.toDouble()).toFloat(); val y = c + r * Math.sin(t.toDouble()).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        drawPath(path, Color(0xFF0A84FF))
        val ck = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * 0.29f, w * 0.52f); lineTo(w * 0.44f, w * 0.66f); lineTo(w * 0.72f, w * 0.36f)
        }
        drawPath(ck, Color.White, style = androidx.compose.ui.graphics.drawscope.Stroke(width = w * 0.115f, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
    }
}

/** Ketuk untuk membuka profil pemilik pesan chat ("chat") atau komentar ("comment"). */
@Composable
internal fun Modifier.openAuthor(kind: String, id: Long): Modifier {
    val open = com.ninonime.app.ui.common.LocalOpenTab.current
    val scope = rememberCoroutineScope()
    return clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) {
        scope.launch {
            val uid = runCatching { PublicProfiles.authorUid(kind, id) }.getOrNull()
            if (uid != null) open("profile/$uid") else NnToast.show("Profil tidak ditemukan.")
        }
    }
}

private fun dmy(iso: String): String = iso.split("-").takeIf { it.size == 3 }?.let { "${it[2]}/${it[1]}/${it[0]}" } ?: "—"

@Composable
private fun Stat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(Nn.S1).padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, color = Nn.Mu, fontSize = 11.sp)
        Text(value, color = Nn.Tx, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Baris aktivitas: ikon kotak merah redup (tema NinoNime), label, angka, dan panah bila bisa dibuka. */
@Composable
private fun ActRow(icon: String, label: String, count: Int, chevron: Boolean = false, open: Boolean = false, onClick: (() -> Unit)? = null) {
    val rot by androidx.compose.animation.core.animateFloatAsState(if (open) 90f else 0f, androidx.compose.animation.core.tween(200), label = "rot")
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S2.copy(alpha = .55f))
            .then(if (onClick != null && chevron) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(Brush.linearGradient(listOf(Color(0xFFB02A30), Color(0xFF7E1D22)))),
            contentAlignment = Alignment.Center,
        ) { Icon(NnIcons.get(icon, 2f), null, tint = Color.White, modifier = Modifier.size(20.dp)) }
        Text(label, color = Nn.Tx, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(fmtExp(count.toLong()), color = Nn.Tx, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
        if (chevron) Icon(NnIcons.get("chev", 2.2f), null, tint = Nn.Mu, modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = rot })
    }
}

@Composable
internal fun StatTile(icon: String, tint: Color, value: String, label: String, modifier: Modifier = Modifier, labelColor: Color = Nn.Soft) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(NnIcons.get(icon, 2f), null, tint = tint, modifier = Modifier.size(17.dp))
            Text(value, color = Nn.Tx, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(label, color = labelColor, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun StatCell(icon: String, tint: Color, value: String, label: String, modifier: Modifier = Modifier, sub: String? = null) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            if (icon.startsWith("stat:")) StatIcon(icon.removePrefix("stat:"), 18.dp) else Icon(NnIcons.get(icon, 2f), null, tint = tint, modifier = Modifier.size(16.dp))
            Text(value, color = Nn.Tx, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        }
        Text(label, color = Nn.Mu, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = if (sub != null) .6.sp else 1.4.sp, lineHeight = 12.sp, maxLines = 1, softWrap = false)
        if (sub != null) Text(sub, color = Nn.Soft, fontSize = 10.sp, lineHeight = 12.sp, maxLines = 1, softWrap = false)
    }
}

/** Satu anime yang disukai: sampul (dari server, atau diambil sendiri bila kosong), judul, jumlah episode disukai. */
@Composable
private fun LikedRow(x: LikedAnime) {
    var cover by remember(x.animeId) { mutableStateOf(x.cover) }
    LaunchedEffect(x.animeId) {
        if (cover.isBlank() && x.animeId in 1..Int.MAX_VALUE) cover = runCatching { com.ninonime.app.data.AnimeApi.detail(x.animeId.toInt()).cover }.getOrDefault("")
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Nn.S1).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.width(56.dp).height(78.dp).clip(RoundedCornerShape(10.dp)).background(Brush.linearGradient(listOf(Nn.Gold, Color(0xFFE08A1E)))), contentAlignment = Alignment.Center) {
            Icon(NnIcons.get("heart", 2f), null, tint = Color(0xFF1A1200), modifier = Modifier.size(20.dp))
            if (cover.isNotBlank()) AsyncImage(cover, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(x.title.ifBlank { "Anime #${x.animeId}" }, color = Nn.Tx, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(if (x.eps > 1) "${x.eps} episode disukai" else "1 episode disukai", color = Nn.Mu, fontSize = 12.sp)
        }
    }
}

/**
 * Kartu "Terakhir Ditonton" bergaya liquid glass: latar = sampul anime yang diburamkan (dimuat 32 px lalu direntangkan, buram di semua versi Android),
 * ditutup lapisan kaca (kilau diagonal, bias cahaya di tepi atas, garis tepi gradasi terang) sehingga warna sampul menembus lembut di belakang isi kartu.
 */
@Composable
internal fun WatchRow(w: WatchItem) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val shape = RoundedCornerShape(18.dp)
    Box(Modifier.fillMaxWidth().clip(shape).background(Nn.S1).border(1.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = .38f), Color.White.copy(alpha = .06f), Color.White.copy(alpha = .20f))), shape)) {
        if (w.cover.isNotBlank()) {
            AsyncImage(coil.request.ImageRequest.Builder(ctx).data(w.cover).size(32, 48).build(), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        }
        // kaca: peredam gelap lembut + kilau diagonal + bias cahaya tipis di atas
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color(0x660A0E16), Color(0x990A0E16)))))
        Box(Modifier.matchParentSize().background(Brush.linearGradient(listOf(Color.White.copy(alpha = .20f), Color.White.copy(alpha = .03f), Color.Transparent, Color.White.copy(alpha = .06f)))))
        Box(Modifier.fillMaxWidth().height(1.dp).padding(horizontal = 18.dp).background(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = .55f), Color.Transparent))))
        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.width(56.dp).height(78.dp).clip(RoundedCornerShape(12.dp)).background(Nn.S2).border(1.dp, Color.White.copy(alpha = .25f), RoundedCornerShape(12.dp))) {
                if (w.cover.isNotBlank()) AsyncImage(w.cover, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(w.title.ifBlank { "Tanpa judul" }, color = Nn.Tx, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(if (w.episode > 0) "Episode ${w.episode}" else "Film", color = Color(0xFFD5DAE6), fontSize = 12.sp)
                if (w.durMs > 0) Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = .18f))) {
                    Box(Modifier.fillMaxWidth((w.posMs.toFloat() / w.durMs).coerceIn(.02f, 1f)).height(4.dp).clip(CircleShape).background(Nn.Gold))
                }
            }
        }
    }
}

/** Satu bacaan Ninokuu di tab Bacaan: sampul, judul, chapter + halaman terakhir, waktu baca. */
@Composable
private fun ReadRow(x: com.ninonime.app.data.ReadItem) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.width(56.dp).height(78.dp).clip(RoundedCornerShape(12.dp)).background(Nn.S2)) {
            if (x.cover.isNotBlank()) AsyncImage(x.cover, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(x.title.ifBlank { "Tanpa judul" }, color = Nn.Tx, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(buildString { if (x.chapter.isNotBlank()) append("Chapter ${x.chapter.removePrefix("Chapter ").removePrefix("chapter ")}"); if (x.page > 1) append(" · hal. ${x.page}") }.ifBlank { "Ninokuu" }, color = Nn.Soft, fontSize = 12.sp, maxLines = 1)
            if (x.atMs > 0) Text(dmy(java.time.Instant.ofEpochMilli(x.atMs).toString().take(10)), color = Nn.Mu, fontSize = 11.sp)
        }
    }
}

/**
 * Halaman profil: [uid] null = milik sendiri (ada tombol Edit Profil), selain itu profil publik read-only.
 * Tanpa tautan media sosial dan tanpa daftar teman.
 */
@Composable
fun ProfileScreen(uid: String?, onBack: () -> Unit, onEdit: () -> Unit) {
    val cfg = androidx.compose.ui.platform.LocalConfiguration.current
    // hanya tablet landscape; portrait (HP maupun tablet) tetap tampilan biasa
    if (cfg.screenWidthDp < 600 || cfg.orientation != android.content.res.Configuration.ORIENTATION_LANDSCAPE) { ProfileBody(uid, onBack, onEdit) {}; return }
    // Tablet landscape: profil tampil ringkas seperti di HP (kolom di tengah), sisi kiri-kanan berisi banner/foto yang diburamkan.
    var bg by remember(uid) { mutableStateOf<String?>(null) }
    val narrow = remember(cfg) { android.content.res.Configuration(cfg).apply { screenWidthDp = PHONE_W } }
    Box(Modifier.fillMaxSize().background(Nn.Bg)) {
        bg?.takeIf { it.isNotBlank() }?.let {
            AsyncImage(it, null, Modifier.fillMaxSize().blur(48.dp), contentScale = ContentScale.Crop)
        }
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0xB30B1018), Color(0x800B1018), Color(0xB30B1018)))))
        Box(
            Modifier.align(Alignment.Center).fillMaxHeight().width(PHONE_W.dp)
                .shadow(24.dp, RoundedCornerShape(0.dp), clip = false).background(Nn.Bg),
        ) {
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalConfiguration provides narrow) {
                ProfileBody(uid, onBack, onEdit) { bg = it }
            }
        }
    }
}

private const val PHONE_W = 430

@Composable
private fun ProfileBody(uid: String?, onBack: () -> Unit, onEdit: () -> Unit, onBg: (String) -> Unit) {
    BackHandler(onBack = onBack)
    var p by remember(uid) { mutableStateOf<PublicProfile?>(null) }
    var err by remember(uid) { mutableStateOf<String?>(null) }
    var tab by remember(uid) { mutableIntStateOf(0) }
    var comments by remember(uid) { mutableStateOf<List<UserComment>?>(null) }
    var recent by remember(uid) { mutableStateOf<List<WatchItem>?>(null) }
    var reads by remember(uid) { mutableStateOf<List<com.ninonime.app.data.ReadItem>?>(null) }
    var activity by remember(uid) { mutableStateOf<com.ninonime.app.data.Activity?>(null) }
    var actErr by remember(uid) { mutableStateOf(false) }
    // kembali dari Edit Profil → data dimuat ulang (LaunchedEffect berjalan lagi saat layar dibuat ulang)
    LaunchedEffect(uid) {
        try { p = PublicProfiles.load(uid) } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { err = (e as? ApiError)?.message ?: "Profil tidak bisa dimuat." }
    }
    val me = p
    val peeked = remember(uid) { com.ninonime.app.data.Cosmetics.peek(uid ?: com.ninonime.app.data.Supa.session?.userId.orEmpty()) }
    var eqp by remember(uid) { mutableStateOf(peeked ?: com.ninonime.app.data.Equipped()) }
    var eqpReady by remember(uid) { mutableStateOf(peeked != null) }
    LaunchedEffect(me?.uid) { me?.uid?.let { eqp = com.ninonime.app.data.Cosmetics.equippedOf(it); eqpReady = true } }
    LaunchedEffect(me?.uid, tab) {
        val id = me?.uid ?: return@LaunchedEffect
        if ((tab == 0 || tab == 2) && activity == null) runCatching { PublicProfiles.activity(id) }.onSuccess { activity = it; actErr = false }.onFailure { actErr = true }
        if (tab == 1 && comments == null) comments = runCatching { PublicProfiles.comments(id) }.getOrDefault(emptyList())
        if (tab == 3 && recent == null) recent = runCatching { PublicProfiles.recent(id) }.getOrDefault(emptyList())
        if (tab == 4 && reads == null) reads = runCatching { PublicProfiles.recentRead(id, me?.mine == true) }.getOrDefault(emptyList())
    }
    Column(Modifier.fillMaxSize().background(Nn.Bg)) {
        if (me == null) {
            Box(Modifier.fillMaxSize().statusBarsPadding(), contentAlignment = Alignment.Center) {
                if (err == null) CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.5.dp, modifier = Modifier.size(30.dp))
                else Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(err.orEmpty(), color = Nn.Mu, fontSize = 13.sp, textAlign = TextAlign.Center)
                    Text("Kembali", color = Nn.Gold, fontWeight = FontWeight.Bold, modifier = Modifier.clickable(onClick = onBack).padding(10.dp))
                }
            }
            return@Column
        }
        LaunchedEffect(me.banner, me.avatar) { onBg(me.banner.ifBlank { me.avatar }) }
        val frame = if (me.mine) Wallet.frame else me.frame
        val lvi = Level.of(me.exp, me.role)
        val prog = Level.progress(me.exp, me.role)
        val th = remember(me.primaryColor, me.accentColor) { ProfileTheme.of(me.primaryColor, me.accentColor) }   // tema kustom pemilik profil (null = bawaan)
        val accent = th?.accent ?: Nn.Gold
        val onAccent = th?.onAccent ?: Color(0xFF0B1018)
        // blok nama/bio/statistik naik menimpa dasar banner (tablet 100dp, HP 72dp sampai baris username) (lebih sedikit area hitam, banner lebih banyak terlihat)
        val wide = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 600
        val pull = if (wide) 100.dp else 72.dp
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth()) {
            // banner + tombol
            Box(Modifier.fillMaxWidth().height(if (wide) 480.dp else 340.dp).zIndex(1f).background(if (th != null) th.brush else Brush.linearGradient(listOf(Color(0xFF3A1217), Color(0xFF141B27))))) {
                if (me.banner.isNotBlank()) AsyncImage(me.banner, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                if (me.bannerVideo.isNotBlank()) BannerVideoGate(me.bannerVideo, Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(if (wide) Brush.verticalGradient(0f to Color(0x66000000), 0.3f to Color.Transparent, 0.62f to Nn.Bg.copy(alpha = .05f), 0.78f to Nn.Bg.copy(alpha = .40f), 0.92f to Nn.Bg.copy(alpha = .78f), 1f to Nn.Bg)
                    else Brush.verticalGradient(0f to Color(0x66000000), 0.3f to Color.Transparent, 0.5f to Nn.Bg.copy(alpha = .05f), 0.68f to Nn.Bg.copy(alpha = .30f), 0.84f to Nn.Bg.copy(alpha = .66f), 0.95f to Nn.Bg.copy(alpha = .90f), 1f to Nn.Bg)))
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(Color(0x99000000)).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                        Icon(NnIcons.get("back", 2.2f), "Kembali", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.weight(1f))
                    if (me.mine) Text(
                        "Edit Profil", color = onAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(CircleShape).background(accent).clickable(onClick = onEdit).padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
                // avatar di dasar banner (sampai garis bawah banner)
                Box(Modifier.align(Alignment.BottomStart).padding(start = 20.dp).offset(y = 12.dp - pull)) {
                    CosmeticAvatar(me.name, me.avatar, frame, me.exp, me.role, eqp.frame, 88.dp, hold = !eqpReady)
                }
            }
            Column(Modifier.zIndex(2f).layout { m, c ->
                val pl = m.measure(c); val up = pull.roundToPx()
                layout(pl.width, (pl.height - up).coerceAtLeast(0)) { pl.placeRelative(0, -up) }
            }.padding(horizontal = 20.dp).padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(me.name, color = Nn.Tx, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (me.verified) VerifiedBadge(20.dp)
                        if (me.role == "developer") Text("DEV", color = Nn.Gold, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Nn.Gold.copy(alpha = .16f)).padding(horizontal = 6.dp, vertical = 2.dp))
                        else if (me.role == "moderator") Text("MOD", color = Color(0xFF6FC3F2), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0xFF6FC3F2).copy(alpha = .16f)).padding(horizontal = 6.dp, vertical = 2.dp))
                        // emblem rank berdiri sendiri di samping nama, lalu bingkai rank v3 (nama rank + level) sejajar di baris yang sama
                        RankEmblem(Frames.tierOf(lvi.lv), lvi.rank, size = 26.dp, animate = true)
                        RankPill(lvi.rank, lvi.color, own = me.mine, animate = true, lv = lvi.lv, height = 36.dp, emblem = false)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (me.username.isNotBlank()) Text("@${me.username}", color = Nn.Mu, fontSize = 13.sp)
                        if (me.mine) {
                            val clip = androidx.compose.ui.platform.LocalClipboardManager.current
                            var uid by remember { mutableStateOf<String?>(null) }
                            LaunchedEffect(Unit) { runCatching { Wallet.topupCode() }.onSuccess { uid = it } }
                            uid?.let { code ->
                                Text("UID $code", color = Nn.Mu, fontSize = 12.sp, maxLines = 1,
                                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Nn.S1)
                                        .clickable { clip.setText(androidx.compose.ui.text.AnnotatedString(code)); NnToast.show("UID disalin") }
                                        .padding(horizontal = 8.dp, vertical = 3.dp))
                            }
                        }
                        var showShare by remember(me.uid) { mutableStateOf(false) }
                        ShareChip { showShare = true }
                        if (showShare) {
                            val dayCount = runCatching { java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.parse(me.joined.take(10)), java.time.LocalDate.now()) }.getOrNull()
                            ProfileShareDialog(me, frame, lvi, me.streak ?: if (me.mine) Exp.daily?.streak else null, dayCount, eqp) { showShare = false }
                        }
                    }
                    if (me.bio.isNotBlank()) Text(me.bio, color = Nn.Soft, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
                }
                // kartu statistik
                val streak = me.streak ?: if (me.mine) Exp.daily?.streak else null
                // hari bergabung tampil di kartu Musik Profil (atau kartu sendiri bila belum ada lagu)
                val days = remember(me.joined) { daysSince(me.joined) }
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).then(if (th != null) Modifier.background(th.brush) else Modifier.background(Nn.S1))
                        .border(if (th != null) 1.5.dp else 1.dp, th?.accent ?: Nn.Line, RoundedCornerShape(24.dp)),
                ) {
                    StatCardBody(lvi.lv, me.exp, Nn.Gold, streak, eqp.nameplate, me.role)
                }
                val lagu = me.song
                if (lagu != null) ProfileMusicCard(lagu, days = days) else if (days != null) JoinCard(days)
                me.last?.let {
                    Text("Terakhir Ditonton", color = Nn.Tx, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                    WatchRow(it)
                }
                // tab aktivitas
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((i, t) in listOf("Overview", "Komentar", "Disukai", "Riwayat", "Bacaan").withIndex()) {
                        Text(
                            t, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (tab == i) onAccent else Nn.Soft, textAlign = TextAlign.Center, maxLines = 1,
                            modifier = Modifier.weight(1f).clip(CircleShape).background(if (tab == i) accent else Nn.S1).clickable { tab = i }.padding(vertical = 9.dp),
                        )
                    }
                }
                when (tab) {
                    0 -> Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Nn.S1).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Overview Aktivitas", color = Nn.Tx, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                        Text(if (prog != null) "${prog.second - prog.first} EXP lagi ke level ${lvi.lv + 1}" else "Level maksimum", color = Nn.Soft, fontSize = 12.sp)
                        Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Nn.S2)) {
                            Box(Modifier.fillMaxWidth(if (prog == null) 1f else (prog.first.toFloat() / prog.second).coerceIn(.02f, 1f)).height(6.dp).clip(CircleShape).background(lvi.color))
                        }
                        val a = activity
                        if (a == null) Text(if (actErr) "Aktivitas belum bisa dimuat." else "Memuat…", color = Nn.Mu, fontSize = 13.sp)
                        else {
                            ActRow("heart", "Anime Disukai", a.liked, chevron = a.liked > 0) { tab = 2 }
                            ActRow("msg", "Komentar", a.comments, chevron = a.comments > 0) { tab = 1 }
                            ActRow("reply", "Balasan chat (30 hari)", a.replies)
                            ActRow("smile", "Obrolan Publik (30 hari)", a.chats)
                        }
                    }
                    1 -> {
                        val c = comments
                        if (c == null) Text("Memuat…", color = Nn.Mu, fontSize = 13.sp)
                        else if (c.isEmpty()) Text("Belum ada komentar.", color = Nn.Mu, fontSize = 13.sp)
                        else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (x in c) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Nn.S1).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(x.body, color = Nn.Tx, fontSize = 14.sp, maxLines = 6, overflow = TextOverflow.Ellipsis)
                                Text(dmy(x.createdAt) + if (x.episode > 0) " · Episode ${x.episode}" else "", color = Nn.Mu, fontSize = 11.sp)
                            }
                        }
                    }
                    2 -> {
                        val a = activity
                        if (a == null) Text(if (actErr) "Aktivitas belum bisa dimuat." else "Memuat…", color = Nn.Mu, fontSize = 13.sp)
                        else if (a.likedList.isEmpty()) Text("Belum ada anime yang disukai.", color = Nn.Mu, fontSize = 13.sp)
                        else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            // 5 terbaru
                            for (x in a.likedList.take(5)) LikedRow(x)
                            if (a.liked > 5) Text("Menampilkan 5 terbaru dari ${a.liked} anime.", color = Nn.Mu, fontSize = 11.sp)
                        }
                    }
                    4 -> {
                        val r = reads
                        if (!me.mine && !me.historyPublic) Text("Pemilik profil menyembunyikan riwayat bacaannya.", color = Nn.Mu, fontSize = 13.sp)
                        else if (r == null) Text("Memuat…", color = Nn.Mu, fontSize = 13.sp)
                        else if (r.isEmpty()) Text("Belum ada riwayat bacaan.", color = Nn.Mu, fontSize = 13.sp)
                        else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { for (x in r) ReadRow(x) }
                    }
                    else -> {
                        val r = recent
                        if (!me.mine && !me.historyPublic) Text("Pemilik profil menyembunyikan riwayat tontonannya.", color = Nn.Mu, fontSize = 13.sp)
                        else if (r == null) Text("Memuat…", color = Nn.Mu, fontSize = 13.sp)
                        else if (r.isEmpty()) Text("Belum ada riwayat tontonan.", color = Nn.Mu, fontSize = 13.sp)
                        else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { for (w in r) WatchRow(w) }
                    }
                }
                Spacer(Modifier.height(90.dp)); Spacer(Modifier.navigationBarsPadding())
            }
        }
        // efek profil menutupi kartu profil dari atas selebar layar dan ikut bergulir bersama kontennya (bukan tertempel di layar), seperti di Discord
        eqp.effect?.let { EffectLayer(it, Modifier.topOverlay(EFFECT_ASPECT)) }
        }
        }
    }
}

/** Saklar dengan animasi pegas: bulatan meluncur, warna lintasan memudar, bulatan sedikit melebar saat ditekan. */
@Composable
private fun NnToggle(checked: Boolean, onChange: (Boolean) -> Unit) {
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val x by androidx.compose.animation.core.animateDpAsState(
        if (checked) 22.dp else 0.dp,
        androidx.compose.animation.core.spring(dampingRatio = 0.62f, stiffness = 520f), label = "tx",
    )
    val track by androidx.compose.animation.animateColorAsState(if (checked) Nn.Gold else Nn.S2, androidx.compose.animation.core.tween(220), label = "tc")
    val thumb by androidx.compose.animation.animateColorAsState(if (checked) Color(0xFF0B1018) else Nn.Mu, androidx.compose.animation.core.tween(220), label = "th")
    val w by androidx.compose.animation.core.animateDpAsState(if (pressed) 26.dp else 20.dp, androidx.compose.animation.core.spring(stiffness = 700f), label = "tw")
    Box(
        Modifier.width(52.dp).height(30.dp).clip(CircleShape).background(track)
            .clickable(interactionSource = src, indication = null) { onChange(!checked) }.padding(5.dp),
    ) {
        Box(Modifier.offset(x = x - (if (checked) (w - 20.dp) else 0.dp)).width(w).height(20.dp).clip(CircleShape).background(thumb))
    }
}

@Composable
internal fun EditBlock(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, color = Nn.Tx, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        content()
    }
}

@Composable
internal fun SmallBtn(text: String, enabled: Boolean = true, danger: Boolean = false, filled: Boolean = false, onClick: () -> Unit) {
    val c = if (danger) Color(0xFFFF6B70) else Nn.Gold
    Text(
        text, color = if (filled) Color(0xFF0B1018) else c, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1,
        modifier = Modifier.clip(CircleShape).then(if (filled) Modifier.background(c) else Modifier.border(1.dp, c, CircleShape))
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

/** Edit Profil: foto/banner/lagu langsung berlaku saat dipilih; nama, username, bio dan privasi riwayat disimpan sekaligus dengan satu tombol. */
@Composable
fun EditProfileScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var sub by remember { mutableStateOf<String?>(null) }
    var p by remember { mutableStateOf<PublicProfile?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var name by remember { mutableStateOf("") }
    var uname by remember { mutableStateOf("@") }       // selalu diawali "@"
    var bio by remember { mutableStateOf("") }
    var hist by remember { mutableStateOf(true) }
    var warn by remember { mutableStateOf<String?>(null) }     // peringatan video terlalu besar / panjang
    var trimUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var unameState by remember { mutableStateOf<String?>(null) }   // null = belum dicek/tidak berubah, "ok", atau pesan galat
    var histBusy by remember { mutableStateOf(false) }
    // nilai awal (untuk tahu bagian mana yang berubah)
    var name0 by remember { mutableStateOf("") }
    var uname0 by remember { mutableStateOf("@") }
    var bio0 by remember { mutableStateOf("") }
    var hist0 by remember { mutableStateOf(true) }
    // tema profil (kosong = bawaan); *0 = nilai tersimpan
    var primary by remember { mutableStateOf("") }
    var accent by remember { mutableStateOf("") }
    var primary0 by remember { mutableStateOf("") }
    var accent0 by remember { mutableStateOf("") }
    // kosmetik v2: terpasang, katalog (dimuat saat sheet pertama dibuka), kepemilikan, sheet yang terbuka
    var eq by remember { mutableStateOf(com.ninonime.app.data.Equipped()) }
    var catalog by remember { mutableStateOf<List<com.ninonime.app.data.CosmeticItem>?>(null) }
    var owned by remember { mutableStateOf<Set<String>>(emptySet()) }
    var sheet by remember { mutableStateOf<String?>(null) }
    var legacy by remember { mutableStateOf<String?>(null) }
    val openTab = com.ninonime.app.ui.common.LocalOpenTab.current
    LaunchedEffect(Unit) { eq = com.ninonime.app.data.Cosmetics.equippedOf(com.ninonime.app.data.Supa.session?.userId.orEmpty()) }
    LaunchedEffect(sheet) {
        if (sheet != null && catalog == null) {
            runCatching { owned = com.ninonime.app.data.Cosmetics.ownedIds() }
            catalog = runCatching { com.ninonime.app.data.Cosmetics.catalog() }.getOrDefault(emptyList())
        }
    }
    LaunchedEffect(reload) {
        val x = runCatching { PublicProfiles.load(null) }.getOrNull() ?: return@LaunchedEffect
        if (p == null) {
            name = Account.nnName.orEmpty(); uname = "@" + Account.username.orEmpty(); bio = x.bio; hist = x.historyPublic
            name0 = name; uname0 = uname; bio0 = bio; hist0 = hist
            primary = x.primaryColor.orEmpty(); accent = x.accentColor.orEmpty(); primary0 = primary; accent0 = accent
        }
        p = x
    }
    fun act(id: String, ok: String, f: suspend () -> Unit) {
        if (busy != null) return
        busy = id
        scope.launch {
            try { f(); if (ok.isNotEmpty()) NnToast.show(ok); reload++ }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { NnToast.show((e as? ApiError)?.message ?: e.message ?: "Gagal.") }
            busy = null
        }
    }
    // username: format diperiksa langsung, ketersediaan diperiksa lewat tombol "Cek" (hasil ok = langsung boleh Simpan)
    LaunchedEffect(uname) {
        val u = uname.removePrefix("@")
        unameState = when {
            uname == uname0 -> null
            !Account.USER_RE.matches(u) -> "Username 3–20 karakter: huruf kecil, angka, titik atau garis bawah, diawali huruf."
            else -> null
        }
    }
    fun checkUsername() {
        val u = uname.removePrefix("@")
        if (uname == uname0 || !Account.USER_RE.matches(u) || unameState == "cek") return
        unameState = "cek"
        val asked = uname
        scope.launch {
            val r = try {
                val (free, msg) = Account.usernameFree(u)
                if (free) "ok" else (msg ?: "Username sudah dipakai orang lain.")
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { "Gagal memeriksa. Cek koneksi lalu coba lagi." }
            if (uname == asked) unameState = r
        }
    }
    val unameBlocked = uname != uname0 && unameState != "ok"
    val themeValid = (primary.isEmpty() || com.ninonime.app.data.ProfileThemeMath.isHex(primary)) && (accent.isEmpty() || com.ninonime.app.data.ProfileThemeMath.isHex(accent))
    val dirty = name != name0 || uname != uname0 || bio != bio0 || primary != primary0 || accent != accent0
    /** Simpan semua perubahan teks berurutan; berhenti di galat pertama (yang sudah tersimpan tetap tersimpan). */
    fun saveAll() {
        if (busy != null || !dirty || unameBlocked || !themeValid) return
        busy = "save"
        scope.launch {
            try {
                if (name != name0) { ProfilEdit.changeDisplayName(name); name0 = name }
                if (uname != uname0) { ProfilEdit.changeUsername(uname.removePrefix("@")); uname0 = uname }
                if (bio != bio0) { PublicProfiles.setBio(bio); bio0 = bio }
                if (primary != primary0 || accent != accent0) { PublicProfiles.setTheme(primary.ifEmpty { null }, accent.ifEmpty { null }); primary0 = primary; accent0 = accent }
                NnToast.show("Profil disimpan"); reload++
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { NnToast.show((e as? ApiError)?.message ?: e.message ?: "Gagal menyimpan."); reload++ }
            busy = null
        }
    }
    val bannerPick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) act("banner", "Banner diperbarui") {
            PublicProfiles.setBanner(ctx, uri, p?.banner.orEmpty())
            // video banner menimpa gambar/GIF di profil, jadi dilepas supaya gambar yang baru benar-benar tampil
            if (p?.bannerVideo.orEmpty().isNotBlank()) PublicProfiles.removeBannerVideo()
        }
    }
    val videoPick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            // sumber boleh sampai 30 MB; hasilnya dipangkas ≤ 8 detik dan dikompres ≤ 15 MB di layar pangkas
            val size = com.ninonime.app.data.Media.sizeOf(ctx, uri)
            if (size > com.ninonime.app.data.ProfileMusic.BANNER_SOURCE_MAX) warn = "Ukuran videomu ${"%.1f".format(size / 1_000_000f)} MB. Video yang bisa dipilih untuk diedit maksimal 30 MB. Hasil akhirnya otomatis dikompres jadi di bawah 15 MB."
            else { trimUri = uri; sub = "trim" }
        }
    }
    val avatarPick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) act("avatar", "Foto profil diperbarui") { ProfilEdit.setAvatar(ctx, uri) }
    }
    when (sub) {
        "trim" -> {
            val tu = trimUri
            if (tu == null) sub = null
            else {
                BannerTrimScreen(tu, onBack = { sub = null; trimUri = null }, onDone = { f ->
                    sub = null; trimUri = null
                    act("bvideo", "Banner video diperbarui") { try { PublicProfiles.setBannerVideoFile(f, p?.bannerVideo) } finally { f.delete() } }
                })
                return
            }
        }
        "music" -> { MusicPickerScreen(p?.song, onBack = { sub = null; reload++ }, onChanged = { reload++ }); return }
    }
    val me = p
    warn?.let { msg ->
        com.ninonime.app.ui.common.NnAlert(
            onDismissRequest = { warn = null }, title = { Text("Video terlalu besar") }, text = { Text(msg) },
            confirmButton = { com.ninonime.app.ui.common.NnTextButton({ warn = null }) { Text("Mengerti") } }, danger = true,
        )
    }
    PageFrameFixed("Edit Profil", onBack) {
        if (me == null) { Text("Memuat…", color = Nn.Mu, fontSize = 13.sp); return@PageFrameFixed }
        val pd = PreviewData(name.ifBlank { me.name }, me.avatar, me.banner, me.exp, me.role,
            if (themeValid) ProfileTheme.of(primary.ifEmpty { null }, accent.ifEmpty { null }) else ProfileTheme.of(primary0.ifEmpty { null }, accent0.ifEmpty { null }), Wallet.frame,
            me.streak ?: if (me.mine) Exp.daily?.streak else null)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Live Preview: berubah langsung saat nama, tema, dan kosmetik diubah
            Text("Pratinjau kartu profil", color = Nn.Mu, fontSize = 12.sp)
            ProfilePreviewCard(pd, eq)
            EditBlock("Tampilan") {
                Box(
                    Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(12.dp)).background(Brush.linearGradient(listOf(Color(0xFF3A1217), Color(0xFF141B27))))
                        .clickable(enabled = busy == null) { bannerPick.launch("image/*") },
                ) {
                    if (me.banner.isNotBlank()) AsyncImage(me.banner, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    if (me.bannerVideo.isNotBlank()) BannerVideoGate(me.bannerVideo, Modifier.fillMaxSize())
                    Text(if (busy == "banner" || busy == "bvideo") "Mengunggah…" else "Ketuk untuk ganti banner", color = Color.White, fontSize = 12.sp,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp).clip(CircleShape).background(Color(0x99000000)).padding(horizontal = 10.dp, vertical = 4.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallBtn(if (me.bannerVideo.isBlank()) "Banner video" else "Ganti video", busy == null) { videoPick.launch("video/mp4") }
                    if (me.banner.isNotBlank() || me.bannerVideo.isNotBlank()) SmallBtn("Hapus banner", busy == null, danger = true) {
                        act("banner", "Banner dihapus") { if (me.bannerVideo.isNotBlank()) PublicProfiles.removeBannerVideo(); if (me.banner.isNotBlank()) PublicProfiles.removeBanner(me.banner) }
                    }
                }
                Text("Pilih video MP4 maksimal 30 MB, lalu pangkas (maks 8 detik). Hasilnya otomatis dikompres di bawah 15 MB tanpa suara, diputar berulang.", color = Nn.Mu, fontSize = 11.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                    SmallBtn(if (busy == "avatar") "Mengunggah…" else "Ganti foto", busy == null) { avatarPick.launch("image/*") }
                }
            }
            EditBlock("Info") {
                NnField("Nama tampilan", name, { name = it.take(30) }, hint = "Kosongkan untuk memakai nama akun.")
                NnField(
                    "Username", uname, { v -> uname = "@" + Account.cleanUsername(v.removePrefix("@")) },
                    hint = when {
                        uname == uname0 -> null
                        unameState == "cek" -> "Memeriksa ketersediaan…"
                        unameState == "ok" -> "Username tersedia, bisa dipakai. Tekan Simpan."
                        unameState == null -> "Tekan Cek untuk memastikan username belum dipakai."
                        else -> unameState
                    },
                    hintColor = when { unameState == "ok" -> Color(0xFF4ADE80); unameState == null || unameState == "cek" -> Nn.Mu; else -> Color(0xFFFF6B70) },
                )
                if (uname != uname0) {
                    val canCheck = unameState != "cek" && unameState != "ok" && Account.USER_RE.matches(uname.removePrefix("@"))
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) { Text(
                        if (unameState == "cek") "Memeriksa…" else if (unameState == "ok") "Tersedia" else "Cek username", color = if (canCheck) Color(0xFF0B1018) else Nn.Mu,
                        fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(CircleShape).background(if (canCheck) Nn.Gold else Nn.S2).clickable(enabled = canCheck) { checkUsername() }.padding(horizontal = 18.dp, vertical = 8.dp),
                    ) }
                }
                NnField("Bio singkat", bio, { bio = it.take(160) }, hint = "${bio.length}/160")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Tampilkan riwayat tontonan", color = Nn.Tx, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(if (hist) "Publik: orang lain bisa melihat riwayat dan Terakhir Ditonton." else "Disembunyikan: hanya kamu yang melihat riwayatmu.", color = Nn.Mu, fontSize = 11.sp)
                    }
                    // langsung tersimpan saat digeser; dikembalikan bila gagal
                    NnToggle(hist) { v ->
                        if (histBusy) return@NnToggle
                        val before = hist
                        hist = v; histBusy = true
                        scope.launch {
                            try { PublicProfiles.setHistoryPublic(v); hist0 = v; NnToast.show(if (v) "Riwayat ditampilkan" else "Riwayat disembunyikan") }
                            catch (e: kotlinx.coroutines.CancellationException) { throw e }
                            catch (e: Exception) { hist = before; NnToast.show((e as? ApiError)?.message ?: "Gagal menyimpan pengaturan.") }
                            histBusy = false
                        }
                    }
                }
            }
            EditBlock("Tema profil") {
                ThemePicker(primary, accent) { a, b -> primary = a; accent = b }
                Text("Kontras teks dan label rank dijaga otomatis meski warnamu terang. Tersimpan bersama tombol Simpan.", color = Nn.Mu, fontSize = 11.sp)
            }
            EditBlock("Dekorasi") {
                @Composable fun DecoRow(label: String, value: String, icon: String, onClick: () -> Unit) {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Nn.Bg).clickable(enabled = busy == null, onClick = onClick).padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(NnIcons.get(icon, 2f), null, tint = Nn.Gold, modifier = Modifier.size(20.dp))
                        Column(Modifier.weight(1f)) {
                            Text(label, color = Nn.Mu, fontSize = 11.sp)
                            Text(value, color = Nn.Tx, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Icon(NnIcons.get("chev", 2f), null, tint = Nn.Mu, modifier = Modifier.size(18.dp))
                    }
                }
                for ((type, label, icon) in listOf(Triple(com.ninonime.app.data.Cosmetics.FRAME, "Avatar Frame", "user"), Triple(com.ninonime.app.data.Cosmetics.EFFECT, "Profile Effect", "sparkle"), Triple(com.ninonime.app.data.Cosmetics.NAMEPLATE, "Nameplate", "star"))) {
                    DecoRow(label, eq.of(type)?.name ?: "Tidak ada", icon) { sheet = type }
                }
                DecoRow("Bingkai lama", "Bingkai rank & bingkai toko lama", "shield") { legacy = "frame" }
                DecoRow("Tampilan chat", "Bubble & label rank", "msg") { legacy = "style" }
                if (eq.nameplate != null) Text("Nameplate dipakai sebagai latar kartu statistik profilmu dan baris barismu di Peringkat.", color = Nn.Mu, fontSize = 11.sp)
            }
            EditBlock("Musik Profil") {
                val s = me.song
                Text(if (s != null) "${s.title.ifBlank { "Lagu tanpa judul" }}${if (s.artist.isNotBlank()) " · ${s.artist}" else ""}" else "Belum ada lagu.", color = Nn.Soft, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                SmallBtn(if (s != null) "Ganti atau hapus lagu" else "Pilih lagu", busy == null) {
                    if (Account.username.isNullOrBlank()) NnToast.show("Buat username dulu di bagian Info, lalu simpan. Setelah itu lagu bisa dipilih.") else sub = "music"
                }
            }
            Text(
                if (busy == "save") "Menyimpan…" else "Simpan", color = if (dirty && !unameBlocked && themeValid) Color(0xFF0B1018) else Nn.Mu, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (dirty && !unameBlocked && themeValid) Nn.Gold else Nn.S1)
                    .clickable(enabled = dirty && !unameBlocked && themeValid && busy == null) { saveAll() }.padding(vertical = 14.dp),
            )
        }
    }
    legacy?.let { k ->
        @OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
        androidx.compose.material3.ModalBottomSheet(
            onDismissRequest = { legacy = null; reload++ },
            sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Nn.S1, contentColor = Nn.Tx,
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(if (k == "frame") "Bingkai lama" else "Tampilan chat", color = Nn.Tx, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    if (k == "frame") FramePage() else StylePage()
                    Spacer(Modifier.height(24.dp)); Spacer(Modifier.navigationBarsPadding())
                }
            }
        }
    }
    sheet?.let { t ->
        CosmeticSheet(
            t, catalog, if (me?.role == "developer") catalog.orEmpty().map { it.id }.toSet() else owned, eq,
            PreviewData(name.ifBlank { me?.name.orEmpty() }, me?.avatar.orEmpty(), me?.banner.orEmpty(), me?.exp ?: 0L, me?.role ?: "user",
                if (themeValid) ProfileTheme.of(primary.ifEmpty { null }, accent.ifEmpty { null }) else ProfileTheme.of(primary0.ifEmpty { null }, accent0.ifEmpty { null }), Wallet.frame,
                me?.let { m -> m.streak ?: if (m.mine) Exp.daily?.streak else null }),
            busy == "equip",
            onEquip = { item ->
                if (busy == null) {
                    busy = "equip"
                    scope.launch {
                        try { com.ninonime.app.data.Cosmetics.equip(t, item); eq = eq.with(t, item); NnToast.show(if (item == null) "Dekorasi dilepas" else "${item.name} dipasang"); sheet = null }
                        catch (e: kotlinx.coroutines.CancellationException) { throw e }
                        catch (e: Exception) { NnToast.show((e as? ApiError)?.message ?: "Gagal memasang item.") }
                        busy = null
                    }
                }
            },
            onShop = { sheet = null; AkunStore.page = "store"; openTab("akun") },
            onDismiss = { sheet = null },
        )
    }
}

/** Tombol "Bagikan" kecil gaya Ninokuu: pil dengan garis tepi tipis, ikon berbagi (3 titik tersambung) + teks. */
@Composable
private fun ShareChip(onClick: () -> Unit) {
    val line = Nn.Soft
    Row(
        Modifier.clip(RoundedCornerShape(50)).border(1.dp, Nn.Soft.copy(alpha = .45f), RoundedCornerShape(50)).clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        androidx.compose.foundation.Canvas(Modifier.size(12.dp)) {
            val w = size.width; val r = w * .15f; val sw = w * .09f
            val a = Offset(w * .78f, w * .20f); val b = Offset(w * .22f, w * .50f); val c = Offset(w * .78f, w * .80f)
            drawLine(line, b, a, sw); drawLine(line, b, c, sw)
            for (p in listOf(a, b, c)) drawCircle(line, r, p)
        }
        Text("Bagikan", color = Nn.Soft, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}
