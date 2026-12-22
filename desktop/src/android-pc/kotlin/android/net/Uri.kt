package android.net

import java.net.URI
import java.net.URLDecoder

/** Hanya yang dipakai data/Account.kt. */
class Uri private constructor(private val u: URI) {
    val fragment: String? get() = u.fragment
    fun getQueryParameter(key: String): String? = u.rawQuery?.split('&')?.firstOrNull { it.substringBefore('=') == key }
        ?.substringAfter('=', "")?.let { URLDecoder.decode(it, "UTF-8") }
    override fun toString() = u.toString()

    companion object { fun parse(s: String) = Uri(URI(s)) }
}
