package com.ninonime.app.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.BuildConfig
import com.ninonime.app.R
import com.ninonime.app.data.Account
import com.ninonime.app.data.Level
import com.ninonime.app.data.Profile
import com.ninonime.app.data.Supa
import com.ninonime.app.data.Updater
import com.ninonime.app.ui.common.CoverImage
import com.ninonime.app.ui.common.NnButton
import com.ninonime.app.ui.common.NnField
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.launch

/** Halaman turunan dari Akun (seperti #/p/<nama> di versi web): level, akun, ganti password, tentang, privasi, ketentuan. null = daftar Akun. */
internal object AkunStore {
    var page by mutableStateOf<String?>(null)
    /** Halaman tujuan saat Kembali dari Rekap: "level" bila dibuka dari Level & Rank, null (Akun) bila dari panel Tontonanmu. */
    var recapBack: String? = "level"
    /** Halaman tujuan saat Kembali dari Masuk di PC: "akun" bila dibuka dari halaman Akun (jalan masuknya di Mode Baca), null (daftar) bila dari baris di Mode Tonton. */
    var pcBack: String? = null
    fun openPc(from: String? = null) { pcBack = from; page = "pc" }
}

/** Kerangka halaman turunan: judul + tombol kembali; tombol kembali sistem juga menutupnya. */
@Composable
private fun PageFrame(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(42.dp).clip(CircleShape).background(Nn.S1).border(1.dp, Nn.Line, CircleShape).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                Icon(NnIcons.get("back", 2.2f), "Kembali", tint = Nn.Tx, modifier = Modifier.size(20.dp))
            }
            Text(title, style = MaterialTheme.typography.titleLarge)
        }
        content()
        Spacer(Modifier.height(32.dp))
        Spacer(Modifier.navigationBarsPadding())
    }
}

/** Halaman dalam dengan judul tetap di atas (isi menggulir di bawahnya); dipakai Level & Rank dan Rekap, bilah bawah disembunyikan. */
@Composable
internal fun PageFrameFixed(title: String, onBack: () -> Unit, trailing: (@Composable () -> Unit)? = null, scroll: Boolean = true, content: @Composable () -> Unit) {
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().background(Nn.Bg).statusBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 10.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).clip(CircleShape).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                Icon(NnIcons.get("back", 2.2f), "Kembali", tint = Nn.Tx, modifier = Modifier.size(22.dp))
            }
            Text(title, style = MaterialTheme.typography.titleLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.weight(1f))
            Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) { trailing?.invoke() }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Nn.Line))
        // [scroll] false: isinya mengatur gulirannya sendiri (mis. dua kolom di tablet)
        if (!scroll) Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp).padding(top = 14.dp)) { content() }
        else Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 14.dp)) {
            content()
            Spacer(Modifier.height(32.dp))
            Spacer(Modifier.navigationBarsPadding())
        }
    }
}

@Composable
internal fun AkunPage(name: String, onKeypass: () -> Unit = {}) {
    val back = { AkunStore.page = when (name) { "pass" -> "akun"; "pc" -> AkunStore.pcBack; else -> null } }
    when (name) {
        "level" -> PageFrameFixed("Level & Rank", back) { LevelPage() }
        "recap" -> RecapPage { AkunStore.page = AkunStore.recapBack }
        "backup" -> PageFrameFixed("Backup data offline", back) { BackupPage() }
        "restore" -> PageFrameFixed("Pulihkan data", back) { RestorePage() }
        "akun" -> PageFrame("Akun", back) { AkunInfoPage(onKeypass) }
        "pass" -> PageFrame("Ganti password", back) { PassPage(onDone = back) }
        "pc" -> PageFrame("Masuk di PC", back) { PcLoginPage(onDone = back) }
        "store" -> PageFrame("Store", back) { StorePage() }
        "about" -> PageFrame("Tentang aplikasi", back) { AboutPage() }
        "privacy" -> PageFrame("Kebijakan privasi", back) { DocPage(PRIVACY_INTRO, PRIVACY) }
        "terms" -> PageFrame("Ketentuan pengguna", back) { DocPage(TERMS_INTRO, TERMS) }
        else -> AkunStore.page = null
    }
}

// ---------------------------------------------------------------------------------------------------
// Bagian bersama
// ---------------------------------------------------------------------------------------------------

/** Foto profil sendiri, polos & minimalis: komponen avatar yang sama dengan profil/peringkat (bingkai kosmetik terpasang), tanpa lencana level. */
@Composable
internal fun LevelAvatar(p: Profile?, color: Color, lv: Int, size: Dp, fallback: String) {
    val uid = com.ninonime.app.data.Supa.session?.userId.orEmpty()
    val peeked = remember(uid) { if (uid.isEmpty()) null else com.ninonime.app.data.Cosmetics.peek(uid) }
    var eq by remember(uid) { mutableStateOf(peeked) }
    var ready by remember(uid) { mutableStateOf(uid.isEmpty() || peeked != null) }
    LaunchedEffect(uid) { if (uid.isNotEmpty()) { eq = com.ninonime.app.data.Cosmetics.equippedOf(uid); ready = true } }
    val name = p?.name?.takeIf { it.isNotBlank() } ?: fallback
    CosmeticAvatar(name, p?.avatar.orEmpty(), com.ninonime.app.data.Wallet.frame, p?.exp ?: 0L, p?.role.orEmpty(), eq?.frame, size, hold = !ready)
}

@Composable
internal fun RankPill(rank: String, color: Color, modifier: Modifier = Modifier, own: Boolean = true, animate: Boolean = false, lv: Int? = null, height: androidx.compose.ui.unit.Dp = 40.dp, emblem: Boolean = true) {
    val ti = com.ninonime.app.data.Level.ladder.indexOfFirst { it.name == rank }.coerceAtLeast(0)
    RankPlate(rank, if (own) com.ninonime.app.data.Style.labelOr(ti) else ti, modifier, animate, sub = lv?.let { "Lv. ${fmtExp(it.toLong())}" }, height = height, emblem = emblem)
}

@Composable
private fun Card(modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }

@Composable
private fun InfoRow(icon: String, title: String, sub: String, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().let { if (onClick != null) it.clickable(onClick = onClick) else it }.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(NnIcons.get(icon, 2f), null, tint = Nn.Gold, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall)
        }
        if (onClick != null) Icon(NnIcons.get("chev", 2f), null, tint = Nn.Mu, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun Group(content: @Composable () -> Unit) = Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1)) { content() }

@Composable
private fun Divider() = Box(Modifier.fillMaxWidth().height(1.dp).background(Nn.Line))

// ---------------------------------------------------------------------------------------------------
// Akun: username, email, ganti password
// ---------------------------------------------------------------------------------------------------
@Composable
private fun AkunInfoPage(onKeypass: () -> Unit) {
    Text("MASUK & KEAMANAN", style = MaterialTheme.typography.labelSmall, color = Nn.Mu, letterSpacing = 1.2.sp, modifier = Modifier.padding(start = 4.dp, top = 22.dp, bottom = 8.dp))
    Group {
        InfoRow("mail", "Email", Supa.session?.email.orEmpty().let { if (Account.onlyGoogle && it.isNotEmpty()) "$it (via Google)" else it })
        Divider()
        InfoRow("lock", "Ganti password", "") { AkunStore.page = "pass" }
    }
    Spacer(Modifier.height(14.dp))
    GoogleLinkCard()
    KeypassSection(onKeypass)
    Text("PERANGKAT", style = MaterialTheme.typography.labelSmall, color = Nn.Mu, letterSpacing = 1.2.sp, modifier = Modifier.padding(start = 4.dp, top = 22.dp, bottom = 8.dp))
    Group { InfoRow("tv", "Masuk di PC", "Pindai kode QR di NinoNime PC, tanpa password") { AkunStore.openPc(from = "akun") } }
    Text("KONTEN", style = MaterialTheme.typography.labelSmall, color = Nn.Mu, letterSpacing = 1.2.sp, modifier = Modifier.padding(start = 4.dp, top = 22.dp, bottom = 8.dp))
    MatureToggleRow()
}

@Composable
private fun PassPage(onDone: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var a by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        NnField("Password baru", a, { a = it }, placeholder = "Minimal 8 karakter", password = true)
        NnField("Ulangi password baru", b, { b = it }, password = true)
        if (err.isNotEmpty()) Text(err, color = Nn.RedT, fontSize = 13.sp)
        NnButton("Simpan password", {
            err = when {
                a.isEmpty() -> "Password baru tidak boleh kosong."
                a.length < 8 -> "Password minimal 8 karakter."
                a != b -> "Kedua password tidak sama."
                else -> ""
            }
            if (err.isEmpty()) {
                busy = true
                scope.launch {
                    try { Supa.updatePassword(a); com.ninonime.app.ui.common.NnToast.show("Password baru disimpan"); onDone() }
                    catch (e: kotlinx.coroutines.CancellationException) { throw e }
                    catch (e: Exception) { err = e.message ?: "Gagal menyimpan password." }
                    finally { busy = false }
                }
            }
        }, Modifier.fillMaxWidth(), busy = busy)
        Text("Password ini juga berlaku untuk Ninokuu Manga, karena akunnya satu.", style = MaterialTheme.typography.bodySmall)
    }
}

// ---------------------------------------------------------------------------------------------------
// Tentang, privasi, ketentuan
// ---------------------------------------------------------------------------------------------------
@Composable
internal fun AboutPage() {
    val komikSources = com.ninonime.app.data.komik.KOMIK_SOURCES.filter { it.ready }.joinToString(", ") { it.name }
    Card(Modifier.padding(top = 4.dp)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                androidx.compose.foundation.Image(painterResource(R.drawable.logo), "NinoNime", Modifier.height(38.dp))
                Box(Modifier.width(1.dp).height(26.dp).background(Nn.Line))
                androidx.compose.foundation.Image(painterResource(R.drawable.nk_wordmark), "Ninokuu", Modifier.height(30.dp))
            }
            Text("Nonton anime, donghua, drama, dan film, serta baca manga, manhwa, dan manhua dalam satu aplikasi.", style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (t in listOf("Versi ${BuildConfig.VERSION_NAME}", "Android")) Text(
                    t, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Nn.Soft,
                    modifier = Modifier.clip(CircleShape).background(Nn.S2).padding(horizontal = 12.dp, vertical = 5.dp),
                )
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    UpdateBlock()
    Spacer(Modifier.height(12.dp))
    Group {
        InfoRow("layers", "Sumber Ninokuu", komikSources)
        Divider()
        InfoRow("tv", "NinoNime", "Menonton anime, donghua, drama, dan film, lengkap dengan info & jadwal tayang dalam WIB")
        Divider()
        InfoRow("cloud", "Sinkronisasi", "Supabase · koleksi, riwayat, pengaturan, dan progres akun")
    }
    Spacer(Modifier.height(12.dp))
    Card {
        Text("Penting diketahui", style = MaterialTheme.typography.titleSmall)
        Text("NinoNime & Ninokuu tidak menyimpan atau mengunggah video maupun komik. Aplikasi hanya menampilkan informasi dan konten dari layanan pihak ketiga. Hak cipta tiap karya tetap milik kreator, penulis, studio, dan penerbit resminya. Dukung karya favoritmu lewat rilis resmi bila tersedia.", style = MaterialTheme.typography.bodySmall)
    }
    Text("Dibuat dengan ♡ oleh Rexxa\n© 2026 NinoNime & Ninokuu", style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 18.dp))
}

/** Periksa pembaruan + kartu "Pembaruan tersedia" (versi, catatan, tombol memasang). */
@Composable
private fun UpdateBlock() {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val u = Updater.latest
    if (u != null) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1).border(1.dp, Nn.Red.copy(alpha = .55f), RoundedCornerShape(18.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Pembaruan tersedia", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Text(u.kind, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Nn.RedT, modifier = Modifier.clip(CircleShape).background(Color(0x29E50914)).padding(horizontal = 10.dp, vertical = 3.dp))
            }
            Text("Versi ${u.version} · kamu memakai ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall)
            for (n in u.notes.take(5)) Text("•  $n", style = MaterialTheme.typography.bodySmall, color = Nn.Tx)
            NnButton("Perbarui sekarang", { com.ninonime.app.data.AppUpdate.start(u) }, Modifier.fillMaxWidth())
            Text("Dipasang langsung dari aplikasi. Login, favorit, dan riwayat tetap aman.", style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(12.dp))
    }
    Group {
        InfoRow("refresh", if (busy) "Memeriksa…" else "Cek pembaruan", "Kamu memakai ${BuildConfig.VERSION_NAME} · ketuk untuk memeriksa") {
            if (!busy) { busy = true; scope.launch { val m = Updater.check(manual = true); busy = false; if (m != null) com.ninonime.app.ui.common.NnToast.show(m) } }
        }
    }
}

private const val DOC_UPDATED = "26 November 2026"
private const val PRIVACY_INTRO = "Halaman ini menjelaskan data apa yang dipakai NinoNime dan untuk apa."
private val PRIVACY = listOf(
    "Data akun" to "Email, username, dan password dipakai untuk masuk. Password disimpan terenkripsi oleh Supabase, bukan teks asli. Akunnya satu dengan Ninokuu Manga.",
    "Keypass" to "Keypass terikat ke akunmu. Saat meminta keypass lewat bot WhatsApp, nomor WhatsApp pengirim dicatat untuk membatasi permintaan (maks. 3 per 24 jam).",
    "Favorit dan riwayat" to "Daftar anime yang kamu simpan tersimpan di akunmu (server), sedangkan riwayat tontonan hanya disimpan di HP ini. Riwayat bisa dicadangkan lewat Akun → Cadangkan data.",
    "Level & Rank" to "Level dan rank dibaca dari profil Ninokuu Manga (nama, EXP, foto profil). NinoNime tidak mengubah data tersebut.",
    "Pihak ketiga" to "Info anime diambil dari situs sumbernya, dan data tambahan seperti karakter, season, dan sampul dari AniList. Tombol tonton membuka layanan resmi; aturan privasi layanan itu berlaku di sana.",
)
private const val TERMS_INTRO = "Dengan memakai NinoNime, kamu setuju dengan ketentuan berikut."
private val TERMS = listOf(
    "Penggunaan" to "NinoNime hanya untuk pengguna yang diundang pemiliknya. Jangan memakai aplikasi untuk hal yang melanggar hukum.",
    "Konten" to "NinoNime tidak menyediakan atau menautkan sumber bajakan. Tombol tonton hanya mengarah ke layanan resmi. Hak cipta tiap karya milik pemiliknya.",
    "Keypass" to "Keypass bersifat pribadi: jangan dibagikan atau dijual. Pemilik dapat mencabut keypass bila ada penyalahgunaan.",
    "Perubahan" to "Fitur dan ketentuan bisa berubah sewaktu-waktu. Perubahan penting diumumkan di aplikasi.",
)

@Composable
private fun DocPage(intro: String, secs: List<Pair<String, String>>) {
    Text("Terakhir diperbarui $DOC_UPDATED", style = MaterialTheme.typography.bodySmall)
    Text(intro, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp, bottom = 14.dp))
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        secs.forEachIndexed { i, (h, b) ->
            Card {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("%02d".format(i + 1), color = Nn.Gold, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                    Text(h, style = MaterialTheme.typography.titleSmall)
                }
                Text(b, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
