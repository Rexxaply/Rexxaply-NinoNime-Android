package com.ninonime.desktop.data

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Satu-satunya pintu data untuk UI desktop. Semua `suspend` supaya implementasi jaringan nanti tinggal ditukar
 * tanpa mengubah layar. Fase 1: [MockRepository].
 */
interface MediaRepository {
    suspend fun home(): HomeFeed
    /** [category] null = semua kategori. */
    suspend fun browse(category: Category?): List<Title>
    suspend fun search(query: String): List<Title>
    /** null = judul tidak ditemukan. */
    suspend fun detail(id: String): TitleDetail?
    suspend fun schedule(): List<ScheduleDay>
}

val LocalRepository = staticCompositionLocalOf<MediaRepository> { error("MediaRepository belum disediakan") }
