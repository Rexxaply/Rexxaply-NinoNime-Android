package com.ninonime.desktop.data

import kotlinx.coroutines.delay
import java.time.LocalDate

/** Data fiktif untuk meninjau UI. Semua judul rekaan; jeda kecil supaya status "memuat" terlihat. */
class MockRepository(private val latencyMs: Long = 250) : MediaRepository {
    private val prefixes = listOf("Pedang", "Bayangan", "Lentera", "Gerbang", "Bintang", "Naga", "Kabut", "Senja")
    private val suffixes = listOf("Fajar", "Perak", "Langit", "Terakhir", "Samudra")
    private val genrePool = listOf("Aksi", "Fantasi", "Petualangan", "Romantis", "Komedi", "Misteri", "Drama")

    private val all: List<Title> = List(40) { i ->
        Title(
            id = "mock-$i",
            name = "${prefixes[i % prefixes.size]} ${suffixes[i / prefixes.size]}",
            category = Category.entries[i % 3],
            year = 2019 + i % 7,
            rating = 6.5 + (i * 37 % 30) / 10.0,
            genres = listOf(genrePool[i % 7], genrePool[(i * 3 + 2) % 7], genrePool[(i * 5 + 1) % 7]).distinct(),
            status = if (i % 4 == 0) "Tamat" else "Berlangsung",
            synopsis = "Seorang pengelana muda menemukan peta yang menuntunnya ke tempat yang tak tercatat di buku mana pun. " +
                "Di sepanjang jalan ia bertemu sekutu tak terduga, rahasia lama, dan pilihan yang mengubah nasib banyak orang. " +
                "(Sinopsis contoh untuk pratinjau tampilan.)",
            episodeCount = 12 + (i * 5 % 14),
            hue = (i * 47 % 360).toFloat(),
        )
    }

    override suspend fun home(): HomeFeed {
        delay(latencyMs)
        return HomeFeed(
            hero = all[3],
            continueWatching = all.slice(listOf(5, 12, 18, 21, 27, 33)).mapIndexed { n, t -> t.copy(progress = 0.15f + 0.13f * n) },
            hot = all.sortedByDescending { it.rating }.take(10),
            latest = all.takeLast(12).reversed(),
            explore = all,
        )
    }

    override suspend fun browse(category: Category?): List<Title> {
        delay(latencyMs)
        return if (category == null) all else all.filter { it.category == category }
    }

    override suspend fun search(query: String): List<Title> {
        delay(latencyMs)
        val q = query.trim()
        return if (q.isEmpty()) emptyList() else all.filter { it.name.contains(q, ignoreCase = true) || it.genres.any { g -> g.contains(q, ignoreCase = true) } }
    }

    override suspend fun detail(id: String): TitleDetail? {
        delay(latencyMs)
        val t = all.firstOrNull { it.id == id } ?: return null
        return TitleDetail(
            title = t,
            episodes = List(t.episodeCount) { Episode(it + 1, "Episode ${it + 1}", "${22 + it % 4} mnt") },
            servers = listOf("Server 1", "Server 2", "Server 3"),
            qualities = listOf("360p", "480p", "720p", "1080p"),
        )
    }

    override suspend fun schedule(): List<ScheduleDay> {
        delay(latencyMs)
        val names = listOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu")
        val today = LocalDate.now().dayOfWeek.value - 1
        return names.mapIndexed { d, n ->
            ScheduleDay(n, d == today, List(3 + d % 3) { k -> ScheduleEntry(all[(d * 5 + k * 7) % all.size], "%02d:%02d".format(9 + k * 3, if (k % 2 == 0) 0 else 30)) })
        }
    }
}
