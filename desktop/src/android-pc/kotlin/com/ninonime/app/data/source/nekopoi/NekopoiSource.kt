package com.ninonime.app.data.source.nekopoi

import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimePage
import com.ninonime.app.data.ApiError
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.ScheduleItem
import com.ninonime.app.data.source.ContentDetail
import com.ninonime.app.data.source.VideoSource
import com.ninonime.app.data.source.VideoStream
import java.time.DayOfWeek

/** Kosong: folder 18+ tidak ada di PC (lihat Mature.kt di folder ini). */
object NekopoiSource : VideoSource {
    private val none = AnimePage(emptyList(), false)
    override val sourceId = "tidak-ada"
    override val name = ""
    override val category = ContentCategory.MATURE
    override suspend fun getHot(): List<Anime> = emptyList()
    override suspend fun getLatest(page: Int): List<Anime> = emptyList()
    override suspend fun getCompleted(page: Int): List<Anime> = emptyList()
    override suspend fun getMovies(page: Int): List<Anime> = emptyList()
    override suspend fun getByGenre(genre: String, page: Int): List<Anime> = emptyList()
    override suspend fun getSchedule(): Map<DayOfWeek, List<ScheduleItem>> = emptyMap()
    override suspend fun search(query: String, page: Int): List<Anime> = emptyList()
    override suspend fun getDetail(sourceKey: String): ContentDetail = throw ApiError("Tidak tersedia di PC.")
    override suspend fun getStreams(episodeKey: String): List<VideoStream> = emptyList()
    @Suppress("RedundantSuspendModifier")
    suspend fun categoryPageInfo(slug: String, page: Int): AnimePage = none
    @Suppress("RedundantSuspendModifier")
    suspend fun genrePageInfo(genre: String, page: Int): AnimePage = none
}
