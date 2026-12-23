package com.ninonime.desktop.ui.talk

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Photo
import com.ninonime.desktop.images.ImageStore
import com.ninonime.desktop.social.Talk
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.IconBtn
import com.ninonime.desktop.ui.common.press
import com.ninonime.desktop.ui.common.rememberImage

/** Foto di pesan atau komentar. Tempatnya disiapkan dari ukuran aslinya, jadi daftarnya tidak melompat saat gambarnya datang. Klik = lihat utuh. */
@Composable
internal fun PhotoArt(p: Photo, max: Dp, modifier: Modifier = Modifier) {
    val img by rememberImage(p.url, max.value); val gone = rememberGone(p.url)
    Box(modifier.widthIn(max = minOf(max, 360.dp * p.ratio)).fillMaxWidth().aspectRatio(p.ratio).press(remember { MutableInteractionSource() }, RoundedCornerShape(14.dp), !gone) { Talk.photo = p.url }.background(Nn.S2), Alignment.Center) {
        val b = img
        if (b != null) Image(b, "Foto", Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.Medium)
        else if (gone) Text("Foto tidak tersedia", fontSize = 12.5.sp, color = Nn.Mu)
    }
}

/** true bila gambarnya tidak bisa diambil (sudah dihapus atau tidak ada internet). */
@Composable
internal fun rememberGone(url: String): Boolean {
    var gone by remember(url) { mutableStateOf(false) }
    LaunchedEffect(url) { gone = ImageStore.fetch.bytes(url) == null }
    return gone
}

/** Foto yang dilihat utuh; menutupi tempat yang memanggilnya. Klik di mana saja atau Esc menutupnya. */
@Composable
internal fun BoxScope.PhotoHost() {
    val url = Talk.photo; val last = remember { arrayOf("") }; if (url != null) last[0] = url
    AnimatedVisibility(url != null, Modifier.matchParentSize(), enter = fadeIn(), exit = fadeOut()) {
        val img by rememberImage(last[0], 1600f)
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .88f)).pointerInput(Unit) { detectTapGestures { Talk.photo = null } }.padding(24.dp), Alignment.Center) {
            img?.let { Image(it, "Foto", Modifier.fillMaxSize(), contentScale = ContentScale.Fit, filterQuality = FilterQuality.High) } ?: Text("Memuat foto…", fontSize = 14.5.sp, color = Color.White)
            IconBtn("x", "Tutup foto", Modifier.align(Alignment.TopEnd).padding(top = 28.dp).background(Color(0x99000000), CircleShape), Color.White) { Talk.photo = null }
        }
    }
}
