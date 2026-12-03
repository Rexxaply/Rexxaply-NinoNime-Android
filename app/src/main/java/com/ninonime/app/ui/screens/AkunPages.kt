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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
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
import com.ninonime.app.ui.common.CoverImage
import com.ninonime.app.ui.common.NnButton
import com.ninonime.app.ui.common.NnField
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.launch

/** Halaman turunan dari Akun (seperti #/p/<nama> di versi web): level, akun, ganti password, tentang, privasi, ketentuan. null = daftar Akun. */
internal object AkunStore { var page by mutableStateOf<String?>(null) }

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
        Spacer(Modifier.height(130.dp))
    }
}

@Composable
internal fun AkunPage(name: String, onKeypass: () -> Unit = {}) {
    val back = { AkunStore.page = if (name == "pass") "akun" else null }
    when (name) {
        "level" -> PageFrame("Level & Rank", back) { LevelPage() }
        "akun" -> PageFrame("Akun", back) { AkunInfoPage(onKeypass) }
        "pass" -> PageFrame("Ganti password", back) { PassPage(onDone = back) }
        "frame" -> PageFrame("Bingkai avatar", { AkunStore.page = "akun" }) { FramePage() }
        "store" -> PageFrame("Store", { AkunStore.page = "akun" }) { StorePage() }
        "style" -> PageFrame("Tampilan chat", { AkunStore.page = "akun" }) { StylePage() }
        "about" -> PageFrame("Tentang aplikasi", back) { AboutPage() }
        "privacy" -> PageFrame("Kebijakan privasi", back) { DocPage(PRIVACY_INTRO, PRIVACY) }
        "terms" -> PageFrame("Ketentuan pengguna", back) { DocPage(TERMS_INTRO, TERMS) }
        else -> AkunStore.page = null
    }
}

// ---------------------------------------------------------------------------------------------------
// Bagian bersama
// ---------------------------------------------------------------------------------------------------

/** Foto profil Ninokuu (atau inisial) dalam lingkaran berbingkai warna rank, dengan angka level di pojok. */
@Composable
internal fun LevelAvatar(p: Profile?, color: Color, lv: Int, size: Dp, fallback: String) {
    val tier = Frames.tierOf(lv); val fr = com.ninonime.app.data.Wallet.frame
    // lencana level digambar di luar bingkai (setelah bingkai) supaya angkanya tidak tertutup api/sayap bingkai
    Box(Modifier.padding(frameMargin(fr, tier, size)).size(size + 6.dp)) {
        Box(Modifier.fillMaxSize().frameRing(fr, color, tier)) {
            Box(
                Modifier.size(size).align(Alignment.Center).clip(CircleShape).background(Nn.S2),
                contentAlignment = Alignment.Center,
            ) {
                val ini = (p?.name?.takeIf { it.isNotBlank() } ?: fallback).take(1).uppercase().ifEmpty { "?" }
                Text(ini, color = Nn.Gold, fontSize = (size.value * .4f).sp, fontWeight = FontWeight.ExtraBold)
                p?.avatar?.let { com.ninonime.app.ui.common.AvatarImage(it, Modifier.fillMaxSize()) }
            }
        }
        Text(
            "$lv", fontSize = (size.value * .2f).coerceAtLeast(10f).sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0B1018),
            modifier = Modifier.align(Alignment.BottomEnd).offset(x = 2.dp, y = 2.dp).clip(CircleShape).background(color).border(1.5.dp, Nn.S1, CircleShape).padding(horizontal = 6.dp, vertical = 1.dp),
        )
    }
}

@Composable
internal fun RankPill(rank: String, color: Color, modifier: Modifier = Modifier) =
    RankPlate(rank, com.ninonime.app.data.Style.labelOr(com.ninonime.app.data.Level.ladder.indexOfFirst { it.name == rank }.coerceAtLeast(0)), modifier)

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
// Level & Rank: Ringkasan + Tangga rank
// ---------------------------------------------------------------------------------------------------
@Composable
private fun LevelPage() {
    LaunchedEffect(Unit) { runCatching { Account.refreshProfile() } }
    var tab by remember { mutableStateOf(0) }
    val p = Account.profile
    val role = p?.role.orEmpty()
    val lv = Level.of(p?.exp ?: 0, role)
    val prog = Level.progress(p?.exp ?: 0, role)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(16.dp)).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        listOf("Ringkasan", "Tangga rank").forEachIndexed { i, label ->
            val on = tab == i
            Text(
                label, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (on) Color.White else Nn.Mu, textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) Nn.Red else Color.Transparent).clickable { tab = i }.padding(vertical = 9.dp),
            )
        }
    }
    Spacer(Modifier.height(14.dp))
    if (tab == 0) {
        Card {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                LevelAvatar(p, lv.color, lv.lv, 76.dp, Account.displayName)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    RankPill(lv.rank, lv.color)
                    Text("%,d EXP".format(java.util.Locale("id", "ID"), p?.exp ?: 0), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                    Text(
                        when {
                            prog == null && role == "developer" -> "Developer · Lv 99"
                            prog == null -> "Level maksimal tercapai"
                            else -> "%,d EXP lagi ke level ${lv.lv + 1}".format(java.util.Locale("id", "ID"), prog.second - prog.first)
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Nn.S2)) {
                Box(Modifier.fillMaxWidth(if (prog == null) 1f else (prog.first.toFloat() / prog.second).coerceIn(.02f, 1f)).height(6.dp).clip(CircleShape).background(lv.color))
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                Stat("Lv ${lv.lv}", "Level"); Stat(lv.rank, "Rank"); Stat(if (prog == null) "—" else "Lv ${minOf(99, lv.lv + 1)}", "Berikutnya")
            }
        }
        Spacer(Modifier.height(12.dp))
        Card {
            Text(
                "Level & Rank memakai akun yang sama dengan Ninokuu Manga. EXP bertambah dari aktivitas membaca dan login harian di Ninokuu." +
                    if (p == null) " Profil Ninokuu belum ditemukan untuk akun ini." else "",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    } else {
        Group {
            Level.ladder.forEachIndexed { i, st ->
                val cur = lv.lv in st.from..st.to
                if (i > 0) Divider()
                Row(
                    Modifier.fillMaxWidth().background(if (cur) st.color.copy(alpha = .12f) else Color.Transparent).padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val fid = "rank:${i + 1}"
                    Box(Modifier.padding(frameMargin(fid, i, 44.dp)).size(52.dp).frameRing(fid, st.color, i).padding(4.dp), contentAlignment = Alignment.Center) {
                        Box(Modifier.fillMaxWidth().height(44.dp).clip(CircleShape).background(Nn.S2), contentAlignment = Alignment.Center) {
                            Text((p?.name?.takeIf { it.isNotBlank() } ?: com.ninonime.app.data.Account.displayName).take(1).uppercase().ifEmpty { "?" }, color = Nn.Gold, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                            p?.avatar?.let { com.ninonime.app.ui.common.AvatarImage(it, Modifier.fillMaxWidth().height(44.dp)) }
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        RankPlate(st.name, i, Modifier.height(30.dp))
                        Text("Level ${st.from}–${st.to}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (cur) Text("Kamu", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = st.color)
                }
            }
        }
    }
}

@Composable
private fun Stat(big: String, small: String) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Text(big, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
    Text(small, style = MaterialTheme.typography.bodySmall)
}

// ---------------------------------------------------------------------------------------------------
// Akun: username, email, ganti password
// ---------------------------------------------------------------------------------------------------
@Composable
private fun AkunInfoPage(onKeypass: () -> Unit) {
    ProfilSection()
    Text("MASUK & KEAMANAN", style = MaterialTheme.typography.labelSmall, color = Nn.Mu, letterSpacing = 1.2.sp, modifier = Modifier.padding(start = 4.dp, top = 22.dp, bottom = 8.dp))
    Group {
        InfoRow("mail", "Email", Supa.session?.email.orEmpty())
        Divider()
        InfoRow("lock", "Ganti password", "") { AkunStore.page = "pass" }
    }
    KeypassSection(onKeypass)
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
                    try { Supa.updatePassword(a); Toast.makeText(ctx, "Password baru disimpan", Toast.LENGTH_SHORT).show(); onDone() }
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
private fun AboutPage() {
    Card(Modifier.padding(top = 4.dp)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            androidx.compose.foundation.Image(painterResource(R.drawable.logo), "NinoNime", Modifier.height(48.dp))
            Text("Jadwal tayang dan info anime, satu akun dengan Ninokuu Manga.", style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (t in listOf("Versi ${BuildConfig.VERSION_NAME}", "Android")) Text(
                    t, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Nn.Soft,
                    modifier = Modifier.clip(CircleShape).background(Nn.S2).padding(horizontal = 12.dp, vertical = 5.dp),
                )
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    Group {
        InfoRow("tv", "Data anime", "MyAnimeList lewat Jikan · jam tayang dalam WIB")
        Divider()
        InfoRow("cloud", "Akun", "Supabase · satu akun dengan Ninokuu")
    }
    Spacer(Modifier.height(12.dp))
    Card {
        Text("Penting diketahui", style = MaterialTheme.typography.titleSmall)
        Text("NinoNime tidak menyimpan atau mengunggah video. Tombol tonton hanya membuka layanan resmi. Hak cipta tiap karya milik pemiliknya.", style = MaterialTheme.typography.bodySmall)
    }
    Text("Dibuat dengan ♥ oleh Rexxaply\n© 2026 NinoNime", style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 18.dp))
}

private const val DOC_UPDATED = "26 November 2026"
private const val PRIVACY_INTRO = "Halaman ini menjelaskan data apa yang dipakai NinoNime dan untuk apa."
private val PRIVACY = listOf(
    "Data akun" to "Email, username, dan password dipakai untuk masuk. Password disimpan terenkripsi oleh Supabase, bukan teks asli. Akunnya satu dengan Ninokuu Manga.",
    "Keypass" to "Keypass terikat ke akunmu. Saat meminta keypass lewat bot WhatsApp, nomor WhatsApp pengirim dicatat untuk membatasi permintaan (maks. 3 per 24 jam).",
    "Favorit dan riwayat" to "Daftar anime yang kamu simpan tersimpan di akunmu (server), sedangkan riwayat tontonan hanya disimpan di HP ini. Riwayat bisa dicadangkan lewat Akun → Cadangkan data.",
    "Level & Rank" to "Level dan rank dibaca dari profil Ninokuu Manga (nama, EXP, foto profil). NinoNime tidak mengubah data tersebut.",
    "Pihak ketiga" to "Info anime diambil dari MyAnimeList lewat Jikan. Tombol tonton membuka layanan resmi; aturan privasi layanan itu berlaku di sana.",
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
