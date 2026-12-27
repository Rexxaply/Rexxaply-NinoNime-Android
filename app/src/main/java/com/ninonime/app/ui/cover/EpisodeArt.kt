package com.ninonime.app.ui.cover

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Size
import coil.transform.Transformation
import com.ninonime.app.BuildConfig
import com.ninonime.app.data.Anime
import com.ninonime.app.data.EpisodeImages
import com.ninonime.app.data.PixelBlur
import com.ninonime.app.data.source.drama.DramaCovers
import com.ninonime.app.ui.common.CoverImage
import com.ninonime.app.ui.theme.Nn

/**
 * Gambar satu episode di pemutar, memenuhi [modifier] (16:9). Urutannya: cuplikan episodenya ([thumb]), gambar mendatar judulnya, lalu sampul
 * judulnya. Yang gagal dimuat atau terlalu kecil untuk tempatnya dilewati, jadi kartunya tidak pernah menampilkan gambar yang dibesarkan paksa.
 * [mark] = nomor episode, ditulis di pojok bila gambarnya bukan cuplikan episode itu sendiri. [dim] = gambarnya digelapkan tipis supaya ikon di
 * atasnya jelas; nomornya digambar sesudah itu, jadi tidak ikut redup.
 */
@Composable
internal fun EpisodeArt(a: Anime, thumb: String, mark: String, dim: Boolean, modifier: Modifier) {
    if (BuildConfig.DEMO_DATA) { CoverImage(thumb.ifEmpty { a.cover }, a.title, modifier); return }
    val wide = remember(thumb, a.backdrop) { EpisodeImages.wide(thumb, a.backdrop) }
    var at by remember(wide) { mutableIntStateOf(0) }
    var width by remember { mutableIntStateOf(0) }      // lebar tempatnya, piksel
    Box(modifier.onSizeChanged { width = it.width }, Alignment.Center) {
        val now = wide.getOrNull(at)
        if (now != null) HdLayer(now, Modifier.fillMaxSize(), ContentScale.Crop, onFail = { at++ }, onReady = { w -> if (!EpisodeImages.sharp(w, width)) at++ })
        else CoverStage(uprightCover(a))
        if (dim) Box(Modifier.fillMaxSize().background(Nn.Bg.copy(alpha = .32f)))
        if (mark.isNotEmpty() && EpisodeImages.numbered(now, thumb)) Text(
            mark, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1,
            modifier = Modifier.align(Alignment.BottomStart).padding(6.dp).clip(RoundedCornerShape(6.dp)).background(Nn.Bg.copy(alpha = .78f)).padding(horizontal = 7.dp, vertical = 2.dp),
        )
    }
}

/** Sampul tegak di tempat mendatar: sampulnya utuh dan tajam di tengah, sisinya diisi gambar yang sama yang diburamkan sungguhan. */
@Composable
private fun CoverStage(cover: String) {
    if (cover.isBlank()) return
    val radius = 14.dp
    val native = Build.VERSION.SDK_INT >= 31      // di bawahnya Modifier.blur tidak berpengaruh, jadi bitmapnya sendiri yang diburamkan
    val soft = if (native) null else { val px = with(LocalDensity.current) { radius.toPx() }; remember(px) { SoftBlur(px * .58f) } }
    HdLayer(cover, Modifier.fillMaxSize().then(if (native) Modifier.blur(radius, BlurredEdgeTreatment.Rectangle) else Modifier), ContentScale.Crop, soft)
    Box(Modifier.fillMaxSize().background(Nn.Bg.copy(alpha = .38f)))
    HdLayer(cover, Modifier.padding(vertical = 6.dp).fillMaxHeight().aspectRatio(COVER_RATIO).clip(RoundedCornerShape(6.dp)), ContentScale.Crop, onFail = { DramaCovers.failed(cover) })
}

/**
 * Versi besar gambar dicoba dulu, lalu alamat aslinya. Ukurannya sengaja tidak ditentukan: Coil mengurai gambarnya sebesar tempatnya dalam
 * piksel layar, tidak lebih kecil. [onReady] menerima lebar gambar yang didapat.
 */
@Composable
private fun HdLayer(url: String, modifier: Modifier, scale: ContentScale, blur: Transformation? = null, onFail: () -> Unit = {}, onReady: (Int) -> Unit = {}) {
    val ctx = LocalContext.current
    val tries = remember(url) { EpisodeImages.tries(url) }
    var at by remember(url) { mutableIntStateOf(0) }
    val from = tries[at]
    val request = remember(from, blur) { ImageRequest.Builder(ctx).data(from).apply { if (blur != null) transformations(blur) }.crossfade(true).build() }
    AsyncImage(
        request, null, modifier, contentScale = scale, filterQuality = FilterQuality.High,
        onSuccess = { onReady(widthOf(it.result.drawable)) }, onError = { if (at < tries.lastIndex) at++ else onFail() },
    )
}

private fun widthOf(d: Drawable) = (d as? BitmapDrawable)?.bitmap?.width ?: d.intrinsicWidth

/** Blur asli pada gambar beresolusi tempatnya. Hasilnya disimpan Coil di memori per gambar, jadi menggulir tidak menghitung ulang. */
private class SoftBlur(private val sigma: Float) : Transformation {
    override val cacheKey = "blur-$sigma"
    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val w = input.width; val h = input.height; val px = IntArray(w * h)
        input.getPixels(px, 0, w, 0, 0, w, h)
        PixelBlur.blur(px, w, h, sigma)
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }
}
