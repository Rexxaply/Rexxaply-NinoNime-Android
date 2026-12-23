package com.ninonime.app.data

import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.os.Build
import coil.ImageLoader
import coil.decode.DecodeResult
import coil.decode.Decoder
import coil.fetch.SourceResult
import coil.request.Options
import java.nio.ByteBuffer

/**
 * Pemecah kode Coil untuk WebP animasi (stiker bergerak), memakai ImageDecoder bawaan Android 9+ (tanpa pustaka tambahan).
 * Gambar diam tidak disentuh: pabrik ini mengembalikan null sehingga pemecah kode bawaan Coil yang bekerja.
 */
internal class AnimWebpDecoder(private val result: SourceResult) : Decoder {
    override suspend fun decode(): DecodeResult {
        val bytes = result.source.source().readByteArray()
        val d = ImageDecoder.decodeDrawable(ImageDecoder.createSource(ByteBuffer.wrap(bytes)))
        if (d is AnimatedImageDrawable) { d.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE; d.start() }
        return DecodeResult(d, false)
    }

    class Factory : Decoder.Factory {
        override fun create(result: SourceResult, options: Options, imageLoader: ImageLoader): Decoder? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
            val head = runCatching {
                val p = result.source.source().peek()
                if (!p.request(30)) return null
                p.readByteArray(30)
            }.getOrNull() ?: return null
            return if (isAnimatedWebp(head)) AnimWebpDecoder(result) else null
        }
    }
}
