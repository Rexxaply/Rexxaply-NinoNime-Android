package com.ninonime.app.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.MangaNext
import com.ninonime.app.data.SavedState
import com.ninonime.app.data.Social
import com.ninonime.app.data.TitleLink
import com.ninonime.app.data.TitleRef
import com.ninonime.app.data.TitleShare
import com.ninonime.app.ui.common.Glyph
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.common.ReactIcon
import com.ninonime.app.ui.common.ReactKind
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Satu tombol kecil di baris aksi halaman Info HP: ikon di atas tulisannya, tanpa bingkai. [icon] diabaikan bila [draw] diisi. */
internal class InfoAction(
    val label: String, val icon: String = "", val on: Boolean = false, val enabled: Boolean = true, val busy: Boolean = false, val fx: ReactKind? = null,
    val draw: (@Composable () -> Unit)? = null, val onClick: () -> Unit,
)

/** Semua aksi selain tombol utama, dalam satu baris (HP). */
@Composable
internal fun InfoActionRow(actions: List<InfoAction>, modifier: Modifier = Modifier) = Row(modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
    actions.forEach { x ->
        Column(
            Modifier.weight(1f).heightIn(min = 54.dp).clip(RoundedCornerShape(12.dp)).alpha(if (x.enabled) 1f else .4f).clickable(enabled = x.enabled && !x.busy, onClick = x.onClick).padding(vertical = 7.dp),
            Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(22.dp), Alignment.Center) {
                when {
                    x.busy -> CircularProgressIndicator(Modifier.size(18.dp), color = Nn.Gold, strokeWidth = 2.dp)
                    x.draw != null -> x.draw.invoke()
                    x.fx != null -> ReactIcon(x.fx, x.on, NnIcons.get(x.icon, 2f), null, Nn.RedT, Nn.Tx, 22.dp)
                    else -> Icon(NnIcons.get(x.icon, 2f), null, Modifier.size(22.dp), if (x.on) Nn.RedT else Nn.Tx)
                }
            }
            Text(x.label, fontSize = 10.5.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold, color = if (x.on) Nn.RedT else Nn.Soft, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
    }
}

/** Sinopsis tanpa kotak: tiga baris, lalu "Selengkapnya" hanya bila teksnya memang lebih panjang. */
@Composable
internal fun PlainSynopsis(text: String, open: Boolean, modifier: Modifier = Modifier, onToggle: () -> Unit) {
    // disimpan selama halamannya terbuka: bila dihitung ulang tiap kali digulir kembali, baris "Selengkapnya" menyusul sesaat sesudahnya,
    // tingginya berubah, dan seluruh daftar di bawahnya meloncat ±23dp
    var long by androidx.compose.runtime.saveable.rememberSaveable(text) { mutableStateOf(false) }
    Column(modifier.fillMaxWidth().animateContentSize().then(if (long) Modifier.clickable(onClick = onToggle) else Modifier), Arrangement.spacedBy(4.dp)) {
        Text(
            text.ifBlank { "Belum ada sinopsis." }, fontSize = 13.sp, lineHeight = 20.sp, color = Nn.Soft, maxLines = if (open) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!open && it.hasVisualOverflow) long = true },
        )
        if (long) Text(if (open) "Sembunyikan" else "Selengkapnya", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Nn.RedT)
    }
}

/** Keadaan Simpan dan lonceng satu judul, dipakai [SaveBar] dan baris aksi HP. */
@Stable
internal class SaveState(private val scope: CoroutineScope) {
    var st by mutableStateOf(SavedState())
    private var busy = false

    private fun act(block: suspend () -> SavedState, done: (SavedState) -> String) {
        if (busy) return
        busy = true
        scope.launch {
            try { val s = block(); st = s; NnToast.show(done(s)) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { NnToast.show(e.message ?: "Gagal menyimpan. Coba lagi.") }
            finally { busy = false }
        }
    }
    fun toggleSave(a: Anime) = act({ if (st.saved) Social.unsave(a.id) else Social.save(a) }) { if (it.saved) "Disimpan di Favorit" else "Dihapus dari Favorit" }
    fun toggleBell(a: Anime) = act({ Social.save(a, notify = !st.notify) }) { if (it.notify) "Kamu dikabari saat episode baru tayang" else "Notifikasi dimatikan" }
}

@Composable
internal fun rememberSaveState(id: Int): SaveState {
    val scope = rememberCoroutineScope()
    val s = remember(id) { SaveState(scope) }
    // simpanan Segera Tayang yang baru dipindahkan ke judul ini ikut terbaca
    LaunchedEffect(s, com.ninonime.app.data.SoonStore.moved) { runCatching { s.st = Social.savedState(id) } }
    return s
}

internal fun saveAction(s: SaveState, a: Anime) = InfoAction(if (s.st.saved) "Tersimpan" else "Simpan", if (s.st.saved) "heartF" else "heart", s.st.saved, fx = ReactKind.HEART) { s.toggleSave(a) }

/** "Lanjut ke Manga" sebagai tombol kecil; tulisannya memuat chapter lanjutannya bila sudah diketahui. */
@Composable
internal fun mangaAction(m: MangaNext): InfoAction {
    val go = LocalOpenManga.current; val below = LocalMangaBelow.current; val scope = rememberCoroutineScope()
    val ch = m.read?.chapter?.takeIf { c -> c.any { it.isDigit() } } ?: m.from?.ch
    return InfoAction(if (ch != null) "Ch. $ch" else "Manga", busy = m.busy, draw = { Glyph("manga", Nn.Gold, size = 23.dp) }) {
        below?.invoke() ?: scope.launch { val t = m.open(); go(t, m.ask()) }
    }
}

/** Tombol Bagikan halaman Info. [ref] null = judulnya belum lengkap dimuat atau tidak boleh dibagikan. */
@Composable
internal fun rememberShare(ref: TitleRef?, title: String, cover: String): Pair<Boolean, () -> Unit> {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    return busy to {
        if (ref == null) NnToast.show("Halaman ini belum bisa dibagikan. Tunggu sampai infonya termuat.")
        else if (!busy) {
            busy = true
            scope.launch {
                try { shareTitle(ctx, TitleLink.text(title, ref.kind, TitleShare.url(ref, title, cover))) }
                catch (e: CancellationException) { throw e }
                catch (e: Exception) { NnToast.show(e.message ?: "Tautan belum bisa dibuat. Coba lagi.") }
                finally { busy = false }
            }
        }
    }
}

private fun shareTitle(ctx: android.content.Context, text: String) {
    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(android.content.Intent.EXTRA_TEXT, text) }
    runCatching { ctx.startActivity(android.content.Intent.createChooser(send, "Bagikan").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { NnToast.show("Tidak bisa membagikan.") }
}
