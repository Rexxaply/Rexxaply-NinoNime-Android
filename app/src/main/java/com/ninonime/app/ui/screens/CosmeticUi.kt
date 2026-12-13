package com.ninonime.app.ui.screens

import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Animatable2
import android.graphics.drawable.Drawable
import android.os.Build
import android.widget.ImageView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.ninonime.app.data.CosmeticItem
import com.ninonime.app.data.Cosmetics
import com.ninonime.app.data.Level
import com.ninonime.app.ui.common.AvatarImage
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.delay

/**
 * WebP animasi dari URL (R2) di dalam Compose. [once] = putar satu kali lalu panggil [onEnd] (dipakai intro profile_effect);
 * selain itu berulang. Hanya dipakai di area pratinjau/profil; thumbnail grid memakai static_url lewat AsyncImage.
 * Cache memori sengaja dimatikan supaya drawable animasi tidak dibagi antar tampilan (disk cache Coil tetap, jadi tidak mengunduh ulang).
 */
@Composable
internal fun AnimWebp(url: String, modifier: Modifier = Modifier, once: Boolean = false, crop: Boolean = false, endCrop: Boolean = false, topCrop: Boolean = false, onEnd: (() -> Unit)? = null) {
    val ctx = LocalContext.current
    val d by produceState<Drawable?>(null, url) {
        value = runCatching {
            val r = ctx.imageLoader.execute(ImageRequest.Builder(ctx).data(url).allowHardware(false).memoryCachePolicy(CachePolicy.DISABLED).build())
            (r as? SuccessResult)?.drawable
        }.getOrNull()
    }
    val end by rememberUpdatedState(onEnd)
    AndroidView(
        factory = { c ->
            ImageView(c).apply {
                scaleType = if (endCrop || topCrop) ImageView.ScaleType.MATRIX else if (crop) ImageView.ScaleType.CENTER_CROP else ImageView.ScaleType.FIT_CENTER
                // endCrop: isi penuh (tanpa celah) lalu potong sisi KIRI saja, sisi kanan (tempat ilustrasi nameplate) tetap utuh
                // topCrop: isi penuh selebar tampilan, menempel di atas; yang terpotong hanya sisi bawah (efek profil Discord)
                if (topCrop) addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                    val iv = v as ImageView; val dr = iv.drawable
                    if (dr != null && dr.intrinsicWidth > 0 && dr.intrinsicHeight > 0 && iv.width > 0 && iv.height > 0) {
                        val sc = maxOf(iv.width.toFloat() / dr.intrinsicWidth, iv.height.toFloat() / dr.intrinsicHeight)
                        iv.imageMatrix = android.graphics.Matrix().apply { setScale(sc, sc); postTranslate((iv.width - dr.intrinsicWidth * sc) / 2f, 0f) }
                    }
                }
                if (endCrop) addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                    val iv = v as ImageView; val dr = iv.drawable
                    if (dr != null && dr.intrinsicWidth > 0 && dr.intrinsicHeight > 0 && iv.width > 0 && iv.height > 0) {
                        val sc = maxOf(iv.width.toFloat() / dr.intrinsicWidth, iv.height.toFloat() / dr.intrinsicHeight)
                        iv.imageMatrix = android.graphics.Matrix().apply { setScale(sc, sc); postTranslate(iv.width - dr.intrinsicWidth * sc, (iv.height - dr.intrinsicHeight * sc) / 2f) }
                    }
                }
            }
        },
        modifier = modifier,
        update = { v ->
            val dr = d
            if (v.drawable !== dr) {
                v.setImageDrawable(dr)
                if (endCrop || topCrop) v.requestLayout()
                if (dr != null && Build.VERSION.SDK_INT >= 28 && dr is AnimatedImageDrawable) {
                    dr.stop()
                    if (once) {
                        dr.repeatCount = 0
                        dr.registerAnimationCallback(object : Animatable2.AnimationCallback() { override fun onAnimationEnd(drawable: Drawable?) { end?.invoke() } })
                    } else dr.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                    dr.start()
                } else if (dr != null && once) end?.invoke()      // gambar diam / Android < 9: tidak ada intro, langsung lanjut
            }
        },
    )
    // x ditangkap saat efek dibuat: kalau dibaca di onDispose, yang terhenti justru drawable baru (bukan yang lama) dan animasi mati
    DisposableEffect(d) { val x = d; onDispose { if (Build.VERSION.SDK_INT >= 28 && x is AnimatedImageDrawable) x.stop() } }
}

/** Foto bulat tanpa bingkai (ruang sama dengan avatar berbingkai v2) — penahan sementara selama kosmetik dimuat. */
@Composable
private fun PlainAvatar(name: String, url: String, size: Dp) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Box(Modifier.requiredSize(size).clip(CircleShape).background(Nn.S2), contentAlignment = Alignment.Center) {
            Text(name.take(1).uppercase().ifEmpty { "?" }, color = Nn.Gold, fontSize = (size.value * .4f).sp, fontWeight = FontWeight.ExtraBold)
            if (url.isNotEmpty()) AvatarImage(url, Modifier.fillMaxSize())
        }
    }
}

/** Avatar bundar + bingkai kosmetik v2 (skala dari katalog: ukuran bingkai = ukuran avatar × scale). Tanpa bingkai v2 → bingkai lama ([fallbackFrame]). */
@Composable
internal fun CosmeticAvatar(name: String, url: String, fallbackFrame: String, exp: Long, role: String, frame: CosmeticItem?, size: Dp, animated: Boolean = true, photoScale: Float = 1f, hold: Boolean = false) {
    // hold: kosmetik belum selesai dimuat → foto polos dulu, jangan tampilkan bingkai lama yang nanti berganti (kedip)
    if (frame == null && hold) { PlainAvatar(name, url, size); return }
    if (frame == null) { FrameAvatar(name, url, fallbackFrame, exp, role, size); return }
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        // [photoScale] > 1: foto diperbesar sampai menyentuh lubang bingkai (bagian tepinya tertutup bingkai di atasnya)
        Box(Modifier.requiredSize(size * photoScale).clip(CircleShape).background(Nn.S2), contentAlignment = Alignment.Center) {
            Text(name.take(1).uppercase().ifEmpty { "?" }, color = Nn.Gold, fontSize = (size.value * .4f).sp, fontWeight = FontWeight.ExtraBold)
            if (url.isNotEmpty()) AvatarImage(url, Modifier.fillMaxSize())
        }
        val fs = size * frame.scale
        if (animated) AnimWebp(frame.animatedUrl, Modifier.requiredSize(fs))
        else AsyncImage(frame.staticUrl, null, Modifier.requiredSize(fs), contentScale = ContentScale.Fit)
    }
}

private val tintCache = java.util.concurrent.ConcurrentHashMap<String, Int>()
private val reserveCache = java.util.concurrent.ConcurrentHashMap<String, Float>()

/** Hasil analisis gambar nameplate: warna dominan (null = terlalu sedikit gambar) dan porsi lebar kanan yang ditempati ilustrasi (0–.5). */
internal class NpInfo(val tint: Color?, val reserve: Float)

/** Warna dominan + lebar area ilustrasi nameplate (piksel berbobot alpha dari static_url kecil), di-cache per URL. */
@Composable
internal fun rememberNameplateInfo(url: String): NpInfo {
    val ctx = LocalContext.current
    val info by produceState(NpInfo(tintCache[url]?.let { Color(it) }, reserveCache[url] ?: 0f), url) {
        if (!tintCache.containsKey(url) && !reserveCache.containsKey(url)) runCatching {
            val r = ctx.imageLoader.execute(ImageRequest.Builder(ctx).data(url).size(96, 18).allowHardware(false).build())
            val bmp = ((r as? SuccessResult)?.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap ?: return@runCatching
            val w = bmp.width; val h = bmp.height
            val px = IntArray(w * h).also { bmp.getPixels(it, 0, w, 0, 0, w, h) }
            var sr = 0.0; var sg = 0.0; var sb = 0.0; var sw = 0.0
            var artStart = w
            for (y in 0 until h) for (x in 0 until w) {
                val p = px[y * w + x]
                val a = (p ushr 24) / 255.0
                if (a < .15) continue
                sr += ((p shr 16) and 255) * a; sg += ((p shr 8) and 255) * a; sb += (p and 255) * a; sw += a
                if (a > .6 && x < artStart) artStart = x
            }
            // ilustrasi mulai di artStart/w; sisakan itu di kanan (maks 50% lebar) + sedikit jarak
            val reserve = if (artStart >= w) 0f else ((1f - artStart.toFloat() / w) * 1.15f + .03f).coerceIn(0f, .5f)
            reserveCache[url] = reserve
            if (sw >= 4) {
                val col = android.graphics.Color.rgb((sr / sw).toInt(), (sg / sw).toInt(), (sb / sw).toInt())
                tintCache[url] = col
                value = NpInfo(Color(col), reserve)
            } else value = NpInfo(null, reserve)
            Unit
        }
    }
    return info
}

/**
 * Latar kartu stat dari nameplate (rasio ±4,8:1). Seperti Discord: warna latar otomatis mengikuti nameplate (dominan warna gambarnya,
 * hampir hitam di kiri tempat teks, plum/warna gelap makin pekat ke kanan tempat ilustrasi), lalu gambar transparan ditumpuk di atasnya + scrim tipis.
 */
@Composable
internal fun NameplateBg(item: CosmeticItem, modifier: Modifier = Modifier, animated: Boolean = true, cover: Boolean = false) {
    val auto = rememberNameplateInfo(item.staticUrl).tint
    // warna dari admin (bila ada) menimpa warna otomatis dari gambar
    val manual by produceState<Color?>(null, item.id) {
        value = runCatching { Cosmetics.nameplateColors()[item.id]?.let { Color(android.graphics.Color.parseColor(it)) } }.getOrNull()
    }
    val tint = manual ?: auto
    val bg = remember(tint) {
        tint?.let {
            val hsv = FloatArray(3); android.graphics.Color.colorToHSV(it.toArgb(), hsv)
            val s = (hsv[1] * 1.1f).coerceAtMost(1f)
            Brush.horizontalGradient(listOf(Color.hsv(hsv[0], s * .25f, .08f), Color.hsv(hsv[0], s * .75f, .17f), Color.hsv(hsv[0], s * .85f, .30f)))
        }
    }
    Box((if (bg != null) modifier.background(bg) else modifier).clipToBounds()) {
        // isi penuh sampai ujung (tidak ada celah/sudut kotak), yang terpotong hanya sisi kiri; ilustrasi di kanan tetap utuh
        // biasa: gambar berproporsi asli (lebar penuh, rasio 448:84) dan rata kanan, jadi kartu setinggi apa pun ilustrasi tidak membesar atau terpotong
        // cover: gambar setinggi kartu (rasio asli), rata kanan; sisi kirinya terpotong (dipakai kartu stat yang kirinya berisi teks)
        Box(if (cover) Modifier.endCoverHeight(448f / 84f) else Modifier.align(Alignment.CenterEnd).fillMaxWidth().aspectRatio(448f / 84f)) {
            if (animated) AnimWebp(item.animatedUrl, Modifier.fillMaxSize(), endCrop = true)
            else AsyncImage(item.staticUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.CenterEnd)
        }
        Box(Modifier.fillMaxSize().background(Color(0x1F000000)))
    }
}

/** Isi setinggi induk dengan rasio [aspect], rata kanan; kelebihan lebar terpotong di sisi kiri (induk perlu clipToBounds). */
internal fun Modifier.endCoverHeight(aspect: Float): Modifier = this.layout { m, c ->
    val h = c.maxHeight; val w = (h * aspect).toInt()
    val p = m.measure(androidx.compose.ui.unit.Constraints.fixed(w, h))
    layout(c.maxWidth, h) { p.place(c.maxWidth - w, 0) }
}

/** Rasio lebar:tinggi aset efek profil (280×548). */
internal const val EFFECT_ASPECT = 280f / 548f

/** Overlay selebar induk dan setinggi lebar/[aspect], menempel di atas induk dan melaporkan tinggi 0 supaya tidak memperpanjang halaman yang bisa digulir. */
internal fun Modifier.topOverlay(aspect: Float): Modifier = this.layout { m, c ->
    val w = c.maxWidth
    val p = m.measure(androidx.compose.ui.unit.Constraints.fixed(w, (w / aspect).toInt()))
    layout(w, 0) { p.place(0, 0) }
}

/** Efek profil di atas kartu: intro diputar 1× (bila ada) lalu animasi utama berulang. Pengaman: intro yang tak kunjung selesai dilewati setelah 12 detik. */
@Composable
internal fun EffectLayer(item: CosmeticItem, modifier: Modifier = Modifier) {
    var loop by remember(item.id) { mutableStateOf(item.introUrl == null) }
    LaunchedEffect(item.id) { if (!loop) { delay(12_000); loop = true } }
    Box(modifier) {
        // aset efek berbentuk potret (±280x548): diisi penuh selebar kartu (crop) seperti efek profil Discord, bukan diperkecil muat di tengah
        if (loop) AnimWebp(item.animatedUrl, Modifier.fillMaxSize(), topCrop = true)
        else AnimWebp(item.introUrl!!, Modifier.fillMaxSize(), once = true, topCrop = true, onEnd = { loop = true })
    }
}

/** Data pratinjau kartu profil (dari form Edit Profil yang sedang dibuka). */
internal class PreviewData(val name: String, val avatar: String, val banner: String, val exp: Long, val role: String, val theme: ProfileTheme?, val oldFrame: String, val streak: Int? = null, val bannerVideo: String = "")

/** Live Preview kartu profil: banner, avatar + bingkai, nama, label rank, tema warna, kartu stat (nameplate) dan efek profil. */
@Composable
internal fun ProfilePreviewCard(d: PreviewData, eq: com.ninonime.app.data.Equipped, modifier: Modifier = Modifier, bannerHint: String? = null, onBanner: (() -> Unit)? = null) {
    val lvi = Level.of(d.exp, d.role)
    val shape = RoundedCornerShape(22.dp)
    Box(modifier.fillMaxWidth().clip(shape).background(Nn.S1).border(if (d.theme != null) 1.5.dp else 1.dp, d.theme?.accent ?: Nn.Line, shape)) {
        Column {
            Box(Modifier.fillMaxWidth().height(110.dp).background(d.theme?.brush ?: Brush.linearGradient(listOf(Color(0xFF3A1217), Color(0xFF141B27))))) {
                if (d.banner.isNotBlank()) AsyncImage(d.banner, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                if (d.bannerVideo.isNotBlank()) com.ninonime.app.ui.screens.BannerVideoGate(d.bannerVideo, Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to Nn.S1)))
                // area banner bisa diketuk untuk mengganti (di Edit Profil); petunjuknya di atas-tengah supaya tidak tertutup avatar
                if (onBanner != null) Box(Modifier.matchParentSize().clickable(onClick = onBanner))
                if (bannerHint != null) Text(bannerHint, color = Color.White, fontSize = 12.sp,
                    modifier = Modifier.align(Alignment.TopCenter).padding(8.dp).clip(CircleShape).background(Color(0x99000000)).padding(horizontal = 10.dp, vertical = 4.dp))
            }
            Column(Modifier.padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.offset(y = (-26).dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CosmeticAvatar(d.name, d.avatar, d.oldFrame, d.exp, d.role, eq.frame, 64.dp)
                }
                Column(Modifier.offset(y = (-26).dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(d.name.ifBlank { "Nama tampilan" }, color = Nn.Tx, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        RankEmblem(Frames.tierOf(lvi.lv), lvi.rank, size = 24.dp, animate = true)
                        RankPill(lvi.rank, lvi.color, own = true, animate = true, height = 34.dp, emblem = false)
                    }
                    StatBar(lvi.lv, d.exp, d.theme, eq.nameplate, d.streak, role = d.role)
                }
            }
        }
        eq.effect?.let { EffectLayer(it, Modifier.matchParentSize()) }
    }
}

/** Baris statistik dengan latar tema atau nameplate; dipakai di pratinjau kartu dan sheet Dekorasi. */
@Composable
internal fun StatBar(lv: Int, exp: Long, theme: ProfileTheme?, nameplate: CosmeticItem?, streak: Int? = null, animated: Boolean = true, modifier: Modifier = Modifier, role: String = "user") {
    val shape = RoundedCornerShape(18.dp)
    Box(modifier.fillMaxWidth().clip(shape).background(Nn.S1).border(1.dp, theme?.accent ?: Nn.Line, shape)) {
        // warna tema jadi dasar; isi kartu ada di StatCardBody
        if (theme != null) Box(Modifier.matchParentSize().background(theme.brush))
        StatCardBody(lv, exp, theme?.accent ?: Nn.Gold, streak, nameplate, role, animated)
    }
}

/**
 * Isi kartu statistik (profil, pratinjau Edit Profil, sheet Dekorasi).
 * Tanpa nameplate: 3 kolom (Level, EXP, Streak) memenuhi lebar. Dengan nameplate: seluruh kartu berlatar nameplate (setinggi kartu, rata kanan),
 * teks Level/rank dan EXP/Streak rapat di kiri (±66%) dengan gradasi gelap, sisi kanan dikosongkan supaya ilustrasi/animasinya terlihat.
 */
@Composable
internal fun StatCardBody(lv: Int, exp: Long, accent: Color, streak: Int?, nameplate: CosmeticItem?, role: String, animated: Boolean = true) {
    if (nameplate == null) { StatGrid(lv, exp, accent, streak, true, Modifier.fillMaxWidth()); return }
    val info = remember(exp, role) { Level.of(exp, role) }
    Box(Modifier.fillMaxWidth().height(76.dp).clipToBounds()) {
        NameplateBg(nameplate, Modifier.matchParentSize(), animated, cover = true)
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(0f to Color(0xEB080C14), .72f to Color.Transparent, 1f to Color.Transparent)))
        // tiga statistik sejajar (Level · EXP · Streak) di area gelap kiri: ikon di atas, angka, lalu label; pemisah tipis di antaranya.
        // Nama rank tidak diulang di sini karena sudah ada di bingkai rank di atas kartu.
        Row(Modifier.fillMaxWidth(.72f).fillMaxHeight().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            NameplateStat("level", "$lv", "LEVEL", Modifier.weight(1f))
            NpDivider()
            NameplateStat("exp", fmtExp(exp), "EXP", Modifier.weight(1.25f))
            NpDivider()
            NameplateStat("streak", if (streak != null) "$streak" else "—", "STREAK", Modifier.weight(1f))
        }
    }
}

@Composable
private fun NpDivider() {
    Box(Modifier.width(1.dp).height(34.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color.White.copy(alpha = .22f), Color.Transparent))))
}

/** Satu statistik kartu bernameplate: ikon, angka tebal, label kecil; semuanya rata tengah di kolomnya. */
@Composable
private fun NameplateStat(icon: String, value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(1.dp)) {
        StatIcon(icon, 18.dp)
        Text(value, color = Nn.Tx, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
        Text(label, color = Color.White.copy(alpha = .62f), fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp, lineHeight = 11.sp, maxLines = 1, softWrap = false)
    }
}

/** "12 Sep 2026" dari jumlah hari sejak bergabung. */
internal fun joinDateText(days: Long): String {
    val d = java.time.LocalDate.now().minusDays(days)
    val mon = listOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")[d.monthValue - 1]
    return "${d.dayOfMonth} $mon ${d.year}"
}

/** Isi kartu statistik, dipakai profil, pratinjau Edit Profil, dan sheet Dekorasi: 3 kolom sejajar (Level, EXP, Streak) dengan ikon berwarna; dengan nameplate level pindah ke pita sehingga tinggal EXP dan Streak. */
@Composable
internal fun StatGrid(lv: Int, exp: Long, accent: Color, streak: Int?, showLevel: Boolean, modifier: Modifier = Modifier) {
    Row(modifier.padding(vertical = 14.dp), verticalAlignment = Alignment.Top) {
        if (showLevel) {
            StatCell("stat:level", accent, "$lv", "LEVEL", Modifier.weight(1f))
            Box(Modifier.width(1.dp).height(40.dp).background(Nn.Line))
        }
        StatCell("stat:exp", Color(0xFFA78BFA), fmtExp(exp), "EXP", Modifier.weight(1f))
        Box(Modifier.width(1.dp).height(40.dp).background(Nn.Line))
        StatCell("stat:streak", Color(0xFFFF8A3D), if (streak != null) "$streak" else "—", "STREAK", Modifier.weight(1f))
    }
}

private val TYPE_TITLE = mapOf(Cosmetics.FRAME to "Avatar Frame", Cosmetics.EFFECT to "Profile Effect", Cosmetics.NAMEPLATE to "Nameplate")

/**
 * Bottom sheet seragam untuk tiga kosmetik: pratinjau langsung di atas, grid 3 kolom (None · Toko · item), CTA lengket di bawah.
 * Item terkunci tetap bisa dicoba (try-on) di pratinjau; CTA berubah jadi "Buka Toko". Thumbnail memakai static_url (ringan).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun CosmeticSheet(
    type: String, catalog: List<CosmeticItem>?, owned: Set<String>, equipped: com.ninonime.app.data.Equipped, preview: PreviewData,
    busy: Boolean, onEquip: (CosmeticItem?) -> Unit, onShop: () -> Unit, onDismiss: () -> Unit,
) {
    val items = remember(catalog, type) { catalog.orEmpty().filter { it.type == type } }
    var sel by remember(type) { mutableStateOf(equipped.of(type)) }       // null = None
    val cur = equipped.of(type)
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // pratinjau = kondisi terpasang + item yang sedang dicoba pada slot sheet ini
    val tryEq = equipped.with(type, sel)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = Nn.S1, contentColor = Nn.Tx) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Ganti ${TYPE_TITLE[type].orEmpty()}", color = Nn.Tx, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            // ---- area Live Preview per jenis ----
            when (type) {
                Cosmetics.FRAME -> Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Nn.S2).padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Box(Modifier.size(120.dp), contentAlignment = Alignment.Center) { CosmeticAvatar(preview.name, preview.avatar, preview.oldFrame, preview.exp, preview.role, tryEq.frame, 88.dp) }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Di chat & diskusi", color = Nn.Mu, fontSize = 11.sp)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { CosmeticAvatar(preview.name, preview.avatar, preview.oldFrame, preview.exp, preview.role, tryEq.frame, 36.dp) }
                            Column(Modifier.clip(RoundedCornerShape(12.dp)).background(Nn.S2).padding(horizontal = 10.dp, vertical = 6.dp)) {
                                Text(preview.name.ifBlank { "Kamu" }, color = Nn.Tx, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                Text("Halo semua!", color = Nn.Soft, fontSize = 12.sp)
                            }
                        }
                    }
                }
                Cosmetics.EFFECT -> ProfilePreviewCard(preview, tryEq)
                else -> Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Nn.S2)) {
                    // sama persis dengan baris di papan peringkat (MemberRow), diapit baris kerangka seperti daftar anggota
                    val lvi = Level.of(preview.exp, preview.role)
                    Box(Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) { SkelRow() }
                    MemberRow(null, preview.name.ifBlank { "Kamu" }, false, lvi, preview.exp, tryEq.nameplate) {
                        CosmeticAvatar(preview.name, preview.avatar, preview.oldFrame, preview.exp, preview.role, tryEq.frame, 38.dp, animated = false)
                    }
                    Box(Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) { SkelRow() }
                    // nameplate yang sama juga jadi latar kartu statistik di profil
                    Box(Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 12.dp)) {
                        StatBar(lvi.lv, preview.exp, preview.theme, tryEq.nameplate, preview.streak, role = preview.role)
                    }
                }
            }
            // nama + status item yang sedang dicoba
            val s = sel
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(s?.name ?: "None", color = Nn.Tx, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    when {
                        s == null -> "Lepas dekorasi dari profilmu"
                        s.id == cur?.id -> "Sedang terpasang"
                        s.id in owned -> "Dimiliki · siap dipasang"
                        else -> "Buka Toko untuk membeli dan memiliki item ini" + (s.price?.let { " · $it koin" } ?: "")
                    }, color = Nn.Mu, fontSize = 12.sp, textAlign = TextAlign.Center,
                )
            }
            // ---- grid 3 kolom ----
            Column(Modifier.heightIn(max = 330.dp).verticalScroll(rememberScrollState())) {
                if (catalog == null) Text("Memuat katalog…", color = Nn.Mu, fontSize = 13.sp, modifier = Modifier.padding(vertical = 12.dp))
                // baris eksplisit (bukan FlowRow + weight): tinggi tiap kotak ikut lebar kolom, jadi baris tidak saling menimpa
                val cols = if (type == Cosmetics.NAMEPLATE) 2 else 3
                val ratio = if (type == Cosmetics.NAMEPLATE) 2.6f else 1f
                // efek profil hanya partikel tipis di atas transparan: beri latar bergradasi agar tidak tampak kosong/hitam
                val tileBg: androidx.compose.ui.graphics.Brush = if (type == Cosmetics.EFFECT) Brush.linearGradient(listOf(Color(0xFF3B4A7A), Color(0xFF6B4A8F))) else androidx.compose.ui.graphics.SolidColor(Nn.S2)
                val cells: List<CosmeticItem?> = listOf<CosmeticItem?>(null) + items
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (rowItems in cells.chunked(cols)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (ci in rowItems) {
                                if (ci == null) Tile(Modifier.weight(1f), selected = sel == null, onClick = { sel = null }, ratio = ratio, bg = tileBg) { Text("None", color = Nn.Mu, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                                else Tile(Modifier.weight(1f), selected = sel?.id == ci.id, onClick = { sel = ci }, label = ci.name, ratio = ratio, bg = tileBg) {
                                    AsyncImage(ci.staticUrl, null, Modifier.fillMaxSize().padding(6.dp), contentScale = ContentScale.Fit)
                                    if (ci.id !in owned) Box(Modifier.align(Alignment.TopEnd).padding(5.dp).size(22.dp).clip(CircleShape).background(Color(0xCC0B1018)), contentAlignment = Alignment.Center) {
                                        Icon(NnIcons.get("lock", 2f), "Terkunci", tint = Color.White, modifier = Modifier.size(13.dp))
                                    }
                                    if (ci.id == cur?.id) Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(10.dp).clip(CircleShape).background(Color(0xFF4ADE80)))
                                }
                            }
                            repeat(cols - rowItems.size) { Box(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            // ---- CTA lengket ----
            val locked = s != null && s.id !in owned
            val same = (s?.id) == cur?.id
            val label = when { locked -> "Buka Toko"; s == null -> if (cur == null) "Tidak ada yang dilepas" else "Lepas"; same -> "Terpasang"; else -> "Pasang" }
            val enabled = !busy && (locked || !same)
            Text(
                if (busy) "Menyimpan…" else label, color = if (enabled) Color(0xFF0B1018) else Nn.Mu, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (enabled) Nn.Gold else Nn.S2)
                    .clickable(enabled = enabled) { if (locked) onShop() else onEquip(s) }.padding(vertical = 14.dp),
            )
            Box(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun Tile(modifier: Modifier, selected: Boolean, onClick: () -> Unit, label: String? = null, ratio: Float = 1f, bg: androidx.compose.ui.graphics.Brush = androidx.compose.ui.graphics.SolidColor(Nn.S2), content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(ratio).clip(RoundedCornerShape(14.dp)).background(bg)
                .border(if (selected) 2.dp else 1.dp, if (selected) Nn.Gold else Nn.Line, RoundedCornerShape(14.dp)).clickable(onClick = onClick),
            contentAlignment = Alignment.Center, content = content,
        )
        if (label != null) Text(label, color = Nn.Mu, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Baris kerangka ala daftar anggota (avatar bulat + garis) di sekitar pratinjau nameplate. */
@Composable
private fun SkelRow() {
    Row(Modifier.fillMaxWidth().height(34.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(26.dp).clip(CircleShape).background(Nn.S1.copy(alpha = .7f)))
        Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(Nn.S1.copy(alpha = .7f)))
        Box(Modifier.weight(.35f))
    }
}

/** Jumlah hari sejak akun dibuat (null bila tanggal tidak valid). */
internal fun daysSince(joined: String?): Long? =
    runCatching { java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.parse(joined.orEmpty().take(10)), java.time.LocalDate.now()) }.getOrNull()
