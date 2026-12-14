package com.ninonime.app.data.komik

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.Supa
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import java.net.URLEncoder

/**
 * Tanda "sudah dibaca" per chapter (aturan sama dengan Ninokuu): HANYA chapter yang benar-benar dibuka yang bertanda.
 * Membuka chapter 102 tidak menandai chapter 1–101 sebagai terbaca. Disimpan di HP per komik; "terakhir dibaca" diambil dari
 * tabel `history` akun (sama dengan Ninokuu), jadi penanda bookmark ikut tersinkron antar aplikasi.
 * Pembaca chapter nanti cukup memanggil [mark] sekali saat chapter dibuka.
 */
object KomikReadMarks {
    private const val CAP = 3000
    private fun key(src: String, id: String) = "nk_rc:$src|$id"
    /** Naik tiap ada perubahan supaya layar yang membaca [ids] ikut tergambar ulang. */
    var version by mutableIntStateOf(0)
        private set

    fun ids(src: String, id: String): Set<String> {
        @Suppress("UNUSED_EXPRESSION") version
        return Supa.prefs().getString(key(src, id), null)?.split('\n')?.filter { it.isNotEmpty() }?.toHashSet().orEmpty()
    }

    fun mark(src: String, id: String, chapterId: String) {
        if (chapterId.isEmpty()) return
        val cur = ids(src, id)
        if (chapterId in cur) return
        val all = (cur.toList() + chapterId).takeLast(CAP)
        Supa.prefs().edit().putString(key(src, id), all.joinToString("\n")).apply()
        version++
    }

    /** chapter_id yang terakhir dibaca di akun (null bila belum pernah / gagal). */
    suspend fun lastChapter(src: String, id: String): String? {
        KomikReader.lastChapterId(src, id)?.let { return it }   // tabel history akun tidak menyimpan chapter_id → pakai catatan di HP
        val q = "history?select=chapter_id&source=eq.${URLEncoder.encode(src, "UTF-8")}&comic_id=eq.${URLEncoder.encode(id, "UTF-8")}&limit=1"
        val a = Supa.rest(q) as? JsonArray ?: return null
        return (a.firstOrNull() as? JsonObject)?.get("chapter_id")?.str()?.takeIf { it.isNotEmpty() }
    }
}
