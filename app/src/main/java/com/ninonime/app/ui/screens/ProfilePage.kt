package com.ninonime.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.app.data.ApiError
import com.ninonime.app.data.Exp
import com.ninonime.app.data.NameLooks
import com.ninonime.app.data.ProfilEdit
import com.ninonime.app.data.PublicProfile
import com.ninonime.app.data.PublicProfiles
import com.ninonime.app.data.Wallet
import com.ninonime.app.ui.common.NnField
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.screens.profile.PreviewData
import com.ninonime.app.ui.screens.profile.ProfilePreviewCard
import com.ninonime.app.ui.screens.profile.rememberProfileSkin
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
    val k = com.ninonime.app.ui.screens.profile.LocalProfileSkin.current
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            if (icon.startsWith("stat:")) StatIcon(icon.removePrefix("stat:"), 18.dp) else Icon(NnIcons.get(icon, 2f), null, tint = tint, modifier = Modifier.size(16.dp))
            Text(value, color = k.text, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        }
        Text(label, color = k.mute, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = if (sub != null) .6.sp else 1.4.sp, lineHeight = 12.sp, maxLines = 1, softWrap = false)
        if (sub != null) Text(sub, color = k.soft, fontSize = 10.sp, lineHeight = 12.sp, maxLines = 1, softWrap = false)
    }
}

/** Saklar dengan animasi pegas: bulatan meluncur, warna lintasan memudar, bulatan sedikit melebar saat ditekan. */
@Composable
internal fun NnToggle(checked: Boolean, onChange: (Boolean) -> Unit) {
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
    var styling by remember { mutableStateOf(false) }
    val openTab = com.ninonime.app.ui.common.LocalOpenTab.current
    LaunchedEffect(Unit) { eq = com.ninonime.app.data.Cosmetics.equippedOf(com.ninonime.app.data.Supa.session?.userId.orEmpty()) }
    LaunchedEffect(sheet) {
        if (sheet != null) {
            // kepemilikan dimuat ulang tiap sheet dibuka (item yang baru dibeli di Store langsung bisa dipasang); katalog cukup sekali
            runCatching { owned = com.ninonime.app.data.Cosmetics.ownedIds() }
            if (catalog == null) catalog = runCatching { com.ninonime.app.data.Cosmetics.catalog() }.getOrDefault(emptyList())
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
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { "Gagal memeriksa. Cek internetmu, lalu coba lagi." }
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
    val skin = rememberProfileSkin(primary.ifEmpty { null }, accent.ifEmpty { null }, me?.banner.orEmpty(), me?.bannerVideo.orEmpty(), me?.avatar.orEmpty())
    fun previewOf(m: PublicProfile?) = PreviewData(
        name.ifBlank { m?.name.orEmpty() }, uname.removePrefix("@"), m?.avatar.orEmpty(), m?.banner.orEmpty(), m?.exp ?: 0L, m?.role ?: "user", skin, Wallet.frame,
        m?.streak ?: if (m?.mine == true) Exp.daily?.streak else null, m?.bannerVideo.orEmpty(), m?.verified == true, bio,
    )
    warn?.let { msg ->
        com.ninonime.app.ui.common.NnAlert(
            onDismissRequest = { warn = null }, title = { Text("Video terlalu besar") }, text = { Text(msg) },
            confirmButton = { com.ninonime.app.ui.common.NnTextButton({ warn = null }) { Text("Mengerti") } }, danger = true,
        )
    }
    PageFrameFixed("Edit Profil", onBack) {
        if (me == null) { Text("Memuat…", color = Nn.Mu, fontSize = 13.sp); return@PageFrameFixed }
        val pd = previewOf(me)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // berubah langsung saat nama, bio, warna, dan dekorasi diubah
            ProfilePreviewCard(
                pd, eq, busy = when (busy) { "banner", "bvideo" -> "Mengunggah banner…"; "avatar" -> "Mengunggah foto…"; else -> null },
                onBanner = { if (busy == null) bannerPick.launch("image/*") }, onFace = { if (busy == null) avatarPick.launch("image/*") },
            )
            EditBlock("Tampilan") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallBtn(if (me.bannerVideo.isBlank()) "Banner video" else "Ganti video", busy == null) { videoPick.launch("video/mp4") }
                    if (me.banner.isNotBlank() || me.bannerVideo.isNotBlank()) SmallBtn("Hapus banner", busy == null, danger = true) {
                        act("banner", "Banner dihapus") { if (me.bannerVideo.isNotBlank()) PublicProfiles.removeBannerVideo(); if (me.banner.isNotBlank()) PublicProfiles.removeBanner(me.banner) }
                    }
                }
                Text("Pilih video MP4 maksimal 30 MB, lalu potong maks 8 detik. Hasilnya tanpa suara dan diputar berulang.", color = Nn.Mu, fontSize = 11.sp)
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
                        unameState == "ok" -> "Username ini bisa dipakai. Tekan Simpan."
                        unameState == null -> "Tekan Cek untuk melihat apakah username ini masih kosong."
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
                        Text(if (hist) "Orang lain bisa melihat riwayat dan Terakhir Ditonton." else "Hanya kamu yang bisa melihat riwayatmu.", color = Nn.Mu, fontSize = 11.sp)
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
                ThemePicker(primary, accent, skin, me.bannerVideo, me.banner.ifBlank { me.avatar }) { a, b -> primary = a; accent = b }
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
                DecoRow("Gaya nama", NameLooks.mine?.let { "${it.font.title} · ${it.fx.title}" } ?: "Huruf, warna, dan efek", "text") { styling = true }
                if (eq.nameplate != null) Text("Nameplate jadi latar kartu statistikmu dan barismu di Peringkat.", color = Nn.Mu, fontSize = 11.sp)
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
    if (styling) NameStyleSheet { styling = false }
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
            previewOf(me),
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
