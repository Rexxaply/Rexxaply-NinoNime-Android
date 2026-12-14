package com.ninonime.app.ui.komik

import com.ninonime.app.data.komik.KomikApi
import com.ninonime.app.data.komik.KomikReader

/**
 * Menentukan chapter yang dibuka tombol "Lanjut baca": chapter terakhir di riwayat akun (nomor chapter dicocokkan ke daftar chapter),
 * atau chapter terakhir yang dibuka di HP ini; kalau belum pernah membaca, chapter pertama. Halaman terakhir dari riwayat ikut dipulihkan.
 */
object KomikResume {
    suspend fun target(src: String, id: String, chapterLabel: String, page: Int): String? {
        val d = KomikCache.detail(src, id) ?: runCatching { KomikApi.detail(src, id).also { KomikCache.putDetail(src, id, it) } }.getOrNull()
        val chs = d?.chapters.orEmpty()
        val byLabel = if (chapterLabel.isNotEmpty()) chs.firstOrNull { it.ch == chapterLabel } else null
        val local = KomikReader.lastChapterId(src, id)?.takeIf { l -> chs.isEmpty() || chs.any { it.id == l } }
        val cid = byLabel?.id ?: local ?: chs.lastOrNull()?.id ?: return null
        // posisi halaman dari riwayat akun (mis. dibaca di perangkat lain) bila di HP ini belum tercatat
        if (byLabel != null && page > 1 && KomikReader.readPos(src, id, cid) <= 1) KomikReader.savePos(src, id, cid, page, Int.MAX_VALUE)
        return cid
    }
}
