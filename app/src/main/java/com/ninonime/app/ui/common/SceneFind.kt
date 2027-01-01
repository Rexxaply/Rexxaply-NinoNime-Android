package com.ninonime.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ApiError
import com.ninonime.app.data.Scene
import com.ninonime.app.data.SceneLogic
import com.ninonime.app.data.SceneSearch
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/* Mencari anime dari gambar. Dipakai juga oleh PC (bersama.txt), jadi tidak boleh memakai apa pun yang hanya ada di Android. */

private val Raised = Color(0xFF232A3B)
private val Bright = Color(0xFFF2F4F8)
private val Faint = Color(0xFFA3ACBD)
private val Gold = Color(0xFFF2B33D)
private val Red = Color(0xFFE0242B)
private val Green = Color(0xFF4CC38A)

/** Gambar yang dicari: [view] untuk ditampilkan, [jpeg] yang dikirim. */
internal class ScenePhoto(val view: ImageBitmap, val jpeg: ByteArray)

/**
 * [photo] null = belum memilih gambar. [onOpen] = judulnya ada di aplikasi; [onType] = tidak ada, namanya dicari lewat kolom pencarian biasa.
 * [onPaste] = memakai gambar yang sedang disalin (PC).
 */
@Composable
internal fun SceneFind(photo: ScenePhoto?, art: CoverArt, modifier: Modifier = Modifier, onPaste: (() -> Unit)? = null, onChoose: () -> Unit, onOpen: (Anime) -> Unit, onType: (String) -> Unit, find: suspend (ByteArray) -> List<Scene> = { SceneSearch.find(it) }) {
    if (photo == null) { Invite(modifier, onPaste, onChoose); return }
    var found by remember(photo) { mutableStateOf<List<Scene>?>(null) }; var error by remember(photo) { mutableStateOf<String?>(null) }; var kick by remember { mutableIntStateOf(0) }; var opening by remember { mutableIntStateOf(0) }; val scope = rememberCoroutineScope()
    LaunchedEffect(photo, kick) { found = null; error = null; try { found = find(photo.jpeg) } catch (e: CancellationException) { throw e } catch (e: Exception) { error = (e as? ApiError)?.message ?: "Gambarnya belum bisa dicari. Coba lagi." } }
    fun open(s: Scene) { if (opening == 0) { opening = s.id; scope.launch { try { SceneSearch.locate(s)?.let(onOpen) ?: run { NnToast.show("Judul yang persis sama belum ada. Ini hasil terdekat."); onType(s.title) } } finally { opening = 0 } } } }
    LazyColumn(modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item("gambar") {
            Box(Modifier.fillMaxWidth()) {
                androidx.compose.foundation.Image(photo.view, "Gambar yang dicari", Modifier.fillMaxWidth().aspectRatio((photo.view.width.toFloat() / photo.view.height).coerceIn(1.3f, 2.2f)).clip(RoundedCornerShape(18.dp)).background(Raised), contentScale = ContentScale.Crop)
                SmallPill("Ganti gambar", Color(0xD9121622), Modifier.align(Alignment.BottomEnd).padding(10.dp), onChoose)
            }
        }
        val l = found
        when {
            error != null -> item("galat") { ListNote(error.orEmpty(), "Coba lagi") { kick++ } }
            l == null -> item("tunggu") { Column(Modifier.fillMaxWidth().padding(vertical = 26.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) { CircularProgressIndicator(Modifier.size(26.dp), color = Gold, strokeWidth = 2.5.dp); Text("Mencocokkan gambar…", color = Faint, fontSize = 13.5.sp) } }
            l.isEmpty() -> item("kosong") { ListNote("Tidak ada adegan yang mirip. Pakai tangkapan layar langsung dari animenya, tanpa teks tambahan dan tidak terpotong.") }
            else -> {
                if (l.first().sure < SceneLogic.SURE) item("ragu") { Text("Tidak ada yang benar-benar cocok. Ini yang paling mendekati.", color = Faint, fontSize = 13.sp, lineHeight = 18.sp) }
                items(l, key = { it.id }) { s -> SceneRow(s, s === l.first() && s.sure >= SceneLogic.SURE, opening == s.id, art) { open(s) } }
            }
        }
    }
}

@Composable
private fun SceneRow(s: Scene, best: Boolean, busy: Boolean, art: CoverArt, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if (best) Raised else Raised.copy(alpha = .5f)).clickable(onClick = onClick).padding(10.dp), Arrangement.spacedBy(13.dp), Alignment.CenterVertically,
) {
    art(s.image, s.title, Modifier.size(112.dp, 63.dp).clip(RoundedCornerShape(11.dp)))
    Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
        Text(s.title, color = Bright, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(if (s.episode.isEmpty()) "Menit ${s.at}" else "Episode ${s.episode}, menit ${s.at}", color = Faint, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("${s.sure}% mirip", color = if (s.sure >= SceneLogic.SURE) Green else Gold, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold)
    }
    Box(Modifier.size(32.dp), Alignment.Center) { if (busy) CircularProgressIndicator(Modifier.size(18.dp), color = Gold, strokeWidth = 2.dp) else Icon(NnIcons.get("chev", 2.2f), null, tint = Faint, modifier = Modifier.size(16.dp)) }
}

@Composable
private fun Invite(modifier: Modifier, onPaste: (() -> Unit)?, onChoose: () -> Unit) = Column(modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp)) {
    Text("Punya potongan adegan tapi lupa judulnya? Pilih tangkapan layarnya, nanti dicarikan judul, episode, dan menitnya.", color = Bright, fontSize = 14.5.sp, lineHeight = 21.sp)
    Box(Modifier.fillMaxWidth().height(52.dp).clip(CircleShape).background(Red).clickable(onClick = onChoose), Alignment.Center) { Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) { Icon(NnIcons.get("image", 2f), null, tint = Color.White, modifier = Modifier.size(18.dp)); Text("Pilih gambar", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold) } }
    if (onPaste != null) Box(Modifier.fillMaxWidth().height(52.dp).clip(CircleShape).background(Raised).clickable(onClick = onPaste), Alignment.Center) { Text("Pakai gambar yang disalin", color = Bright, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
    Text("Gambarnya dikirim ke trace.moe untuk dicocokkan. Hanya untuk anime, dan tiap jaringan internet punya jatah 100 pencarian sebulan.", color = Faint, fontSize = 12.5.sp, lineHeight = 18.sp)
}
