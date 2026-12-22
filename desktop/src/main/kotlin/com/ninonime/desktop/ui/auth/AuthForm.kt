package com.ninonime.desktop.ui.auth

import com.ninonime.app.data.ApiError
import kotlinx.coroutines.CancellationException

/** Aturan isian yang sama dengan HP (ui/auth/AuthScreen.kt), dipisah supaya bisa diuji. */
object AuthForm {
    private val email = Regex("^(?!.*\\.\\.)[A-Za-z0-9._%+-]{1,64}@[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?(?:\\.[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?)*\\.[A-Za-z]{2,}$")
    const val EMAIL_HINT = "Format email belum benar. Contoh: nama@email.com"

    fun validEmail(v: String) = v.length <= 254 && !v.startsWith(".") && !v.contains(".@") && email.matches(v)

    /** Saat mengetik keypass → "NK-ABCD-EFGH-JKLM", dan apakah 12 karakternya sudah lengkap. */
    fun keypass(input: String): Pair<String, Boolean> {
        val all = input.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }
        val prefixed = all.startsWith("NK") && all.length != 12
        val body = (if (prefixed) all.drop(2) else all).take(12)
        val text = (if (prefixed) (if (body.isNotEmpty()) "NK-" else "NK") else "") + body.chunked(4).joinToString("-")
        return text to (body.length == 12)
    }
}

/** Menjalankan permintaan akun; mengembalikan pesan galat yang bisa ditampilkan, atau null bila berhasil. */
suspend fun attempt(fallback: String, block: suspend () -> Unit): String? = try { block(); null }
catch (e: CancellationException) { throw e } catch (e: ApiError) { e.message ?: fallback } catch (e: Exception) { fallback }
