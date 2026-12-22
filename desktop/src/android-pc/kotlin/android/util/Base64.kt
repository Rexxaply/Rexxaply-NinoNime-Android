package android.util

import java.util.Base64 as J

object Base64 {
    const val DEFAULT = 0
    const val NO_PADDING = 1
    const val NO_WRAP = 2
    const val URL_SAFE = 8

    /** Seperti Android: menerima baris baru dan padding yang tidak lengkap. */
    fun decode(s: String, flags: Int): ByteArray {
        val t = s.filterNot { it.isWhitespace() }.trimEnd('=').let { if (flags and URL_SAFE != 0) it else it.replace('-', '+').replace('_', '/') }
        return (if (flags and URL_SAFE != 0) J.getUrlDecoder() else J.getDecoder()).decode(t)
    }
    fun decode(b: ByteArray, flags: Int): ByteArray = decode(String(b, Charsets.US_ASCII), flags)

    fun encodeToString(b: ByteArray, flags: Int): String {
        val e = if (flags and URL_SAFE != 0) J.getUrlEncoder() else J.getEncoder()
        val s = (if (flags and NO_PADDING != 0) e.withoutPadding() else e).encodeToString(b)
        return if (flags and NO_WRAP != 0) s else s.chunked(76).joinToString("") { it + "\n" }
    }
}
