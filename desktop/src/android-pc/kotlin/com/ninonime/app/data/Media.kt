package com.ninonime.app.data

/** Foto di chat/komentar. Mengirim foto belum ada di PC. */
data class Photo(val key: String, val w: Int, val h: Int)
class PendingPhoto
object Media {
    @Suppress("RedundantSuspendModifier")
    suspend fun upload(p: PendingPhoto, kind: String): Photo = throw ApiError("Kirim foto belum tersedia di PC.")
    @Suppress("RedundantSuspendModifier")
    suspend fun remove(key: String) = Unit
}
