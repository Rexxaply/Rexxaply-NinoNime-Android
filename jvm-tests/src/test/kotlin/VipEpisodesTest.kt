package com.ninonime.app.data.source.drama

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class VipEpisodesTest {
    private val base = "https://tv1.nontondrama.vip"

    @Test fun parsesMultiSeasonJsonSeasonDataScript() {
        val html = """
            <html><body>
            <a href="https://tv1.nontondrama.vip/signal-season-1-episode-1-2016">Ep 1</a>
            <script id="season-data" type="application/json">
            {
              "1": [
                {"episode_no": 1, "slug": "signal-season-1-episode-1-2016", "title": "Episode 1"},
                {"episode_no": 4, "slug": "signal-season-1-episode-4-2016", "title": "Episode 4"}
              ],
              "2": [
                {"episode_no": 1, "slug": "signal-season-2-episode-1-2016", "title": "Episode 1"},
                {"episode_no": 4, "slug": "signal-season-2-episode-4-2016", "title": "Episode 4"}
              ]
            }
            </script>
            </body></html>
        """.trimIndent()

        val eps = VipEpisodes.parseAll(html, base)
        assertEquals(
            listOf(1 to 1, 1 to 4, 2 to 1, 2 to 4),
            eps.map { it.season to it.no },
        )
        assertEquals("/signal-season-1-episode-4-2016", eps.first { it.season == 1 && it.no == 4 }.path)
        assertEquals("/signal-season-2-episode-4-2016", eps.first { it.season == 2 && it.no == 4 }.path)
    }

    @Test fun parsesSeasonDataArrayAndOptionFallback() {
        val html = """
            <script id='season-data'>
            [
              {"season": 1, "episodes": [{"episode": 1, "url": "https://tv1.nontondrama.vip/show-season-1-episode-1"}]},
              {"season": 2, "episodes": [{"episode": 2, "url": "/show-season-2-episode-2"}]}
            ]
            </script>
            <select><option value="/show-season-2-episode-3">S2E3</option></select>
        """.trimIndent()

        val eps = VipEpisodes.parseAll(html, base)
        assertEquals(listOf(1 to 1, 2 to 2, 2 to 3), eps.map { it.season to it.no })
        assertEquals("/show-season-2-episode-3", eps.last().path)
    }

    @Test fun crossSourceSeriesMatchingHandlesSeasonTagAndYearGap() {
        assertEquals("Signal", VipEpisodes.stripSeason("Signal Season 2 (2026)"))
        assertEquals("Signal", VipEpisodes.stripSeason("Signal - Series"))
        assertEquals("Signal", VipEpisodes.searchQueries("Signal Season 2").first())

        val cands = listOf(
            MbCandidate("Signal (2016) - Series", "s:/signal-2016", 2016, false, true),
            MbCandidate("Signal The Movie", "m:/signal-movie", 2021, true, true),
        )
        // Signal Season 2 (2026) di IDLIX tetap cocok ke Signal (2016) Series di LK21
        val hit = VipEpisodes.pickCandidate(cands, "Signal Season 2", 2026, movie = false, season = 2)
        assertEquals("s:/signal-2016", hit?.detailPath)

        // Film dengan tahun beda jauh tetap ditolak agar remake tidak tertukar
        val movies = listOf(MbCandidate("Resident Evil", "m:/resident-evil-2002", 2002, true, true))
        assertNull(VipEpisodes.pickCandidate(movies, "Resident Evil", 2026, movie = true))
    }
}
