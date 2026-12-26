package com.ninonime.app.ui.komik

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.Coil
import coil.annotation.ExperimentalCoilApi
import coil.memory.MemoryCache
import coil.request.SuccessResult
import com.ninonime.app.data.komik.KomikApi
import com.ninonime.app.data.komik.KomikImg
import com.ninonime.app.data.komik.KomikLibrary
import com.ninonime.app.data.komik.KomikPoster
import com.ninonime.app.data.source.SearchFilter
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.cover.ComicImage
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Sampul di Favorit komik: memenuhi tempatnya (dipotong, tanpa latar buram). Bila gambarnya kosong atau gagal dimuat, di tengahnya ada tombol
 * untuk mengambil sampul terbaru dari sumbernya. [enabled] = false selama mode pilih, supaya ketukan tetap memilih komiknya.
 */
@Composable
internal fun LibCover(src: String, id: String, cover: String, title: String, modifier: Modifier = Modifier, button: Dp = 44.dp, enabled: Boolean = true) {
    val k = KomikLibrary.key(src, id)
    val round = CoverFix.rounds[k] ?: 0
    val busy = CoverFix.busy[k] == true
    val ctx = LocalContext.current
    var broken by remember(cover, round) { mutableStateOf(false) }
    Box(modifier.background(Nn.S2), Alignment.Center) {
        key(round) { ComicImage(src, id, cover, title, Modifier.fillMaxSize(), crop = true) { ok -> broken = !ok } }
        if (broken || busy) Box(Modifier.fillMaxSize().background(Nn.S2), Alignment.Center) {
            if (busy) CircularProgressIndicator(Modifier.size(button * .55f), Nn.Gold, 2.2.dp)
            else Box(
                Modifier.size(button).clip(CircleShape).background(Color(0xCC0B1018)).clickable(enabled, role = Role.Button) { CoverFix.run(ctx, src, id, title, cover) }, Alignment.Center,
            ) { Icon(NnIcons.get("refresh", 2.1f), "Ambil ulang sampul $title", tint = Nn.Gold, modifier = Modifier.size(button * .46f)) }
        }
    }
}

/** Mengambil ulang sampul satu komik dari sumbernya, menyimpannya ke Koleksi dan Riwayat, lalu menampilkannya. */
private object CoverFix {
    val busy = mutableStateMapOf<String, Boolean>()
    /** Naik tiap selesai, supaya gambarnya dimuat lagi walau alamatnya sama. */
    val rounds = mutableStateMapOf<String, Int>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    fun run(context: Context, src: String, id: String, title: String, old: String) {
        val k = KomikLibrary.key(src, id); val ctx = context.applicationContext
        if (busy[k] == true) return
        busy[k] = true
        scope.launch {
            try {
                forget(ctx, old)
                val found = listOf(suspend { KomikApi.detail(src, id, fresh = true).cover }, suspend { listed(src, id, title) }, suspend { old })
                    .firstNotNullOfOrNull { from -> quiet { from() }?.let(KomikImg::direct)?.takeIf { it.startsWith("http") && loads(ctx, src, it) } }
                if (found == null) NnToast.show("Sampulnya belum bisa diambil dari ${srcName(src)}. Coba lagi nanti.")
                else if (found != old) KomikLibrary.setCover(src, id, found)
            } finally { busy.remove(k); rounds[k] = (rounds[k] ?: 0) + 1 }
        }
    }

    /** Sampul dari daftar pencarian sumbernya, bila halaman infonya tidak memberi gambar yang bisa dimuat. */
    private suspend fun listed(src: String, id: String, title: String): String? {
        val want = SearchFilter.normalize(title)
        val l = KomikApi.browse(src, title).items
        return (l.firstOrNull { it.id == id } ?: l.firstOrNull { SearchFilter.normalize(it.title) == want })?.cover
    }

    /** Dimuat dengan permintaan yang sama seperti kartunya, jadi begitu berhasil gambarnya sudah ada di cache. */
    private suspend fun loads(ctx: Context, src: String, url: String) = Coil.imageLoader(ctx).execute(coverRequest(ctx, url, src, 300)) is SuccessResult

    @OptIn(ExperimentalCoilApi::class)
    private fun forget(ctx: Context, url: String) {
        val real = KomikPoster.sharp(KomikImg.direct(url), 300)
        if (!real.startsWith("http")) return
        val l = Coil.imageLoader(ctx)
        runCatching { l.memoryCache?.let { m -> m.keys.filter { it.key == real }.forEach { m.remove(it) }; m.remove(MemoryCache.Key(real)) } }
        runCatching { l.diskCache?.remove(real) }
    }

    private suspend fun <T> quiet(block: suspend () -> T?): T? = try { block() } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
}
