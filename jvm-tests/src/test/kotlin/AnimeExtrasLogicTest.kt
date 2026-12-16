package com.ninonime.app.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Tab Karakter & Staff / Soundtrack di Detail: pencocokan judul → mal_id, pembaca JSON Jikan & AnimeThemes, urutan, penggabungan audio. */
class AnimeExtrasLogicTest {
    private fun obj(s: String) = Json.parseToJsonElement(s) as JsonObject
    private fun arr(s: String) = Json.parseToJsonElement(s) as JsonArray

    // ------------------------------------------------------------ pencocokan mal_id
    @Test fun cleanQuery_buangEmbelEmbelSitus() {
        assertEquals("Koori no Jouheki Season 2", AnimeExtrasLogic.cleanQuery("Nonton Koori no Jouheki Season 2 Subtitle Indonesia [BD] (Batch)"))
        assertEquals("Zatsu Tabi", AnimeExtrasLogic.cleanQuery("Zatsu Tabi Sub Indo"))
    }

    private val hasil = arr("""[
      {"mal_id":1,"title":"Koori no Jouheki","title_english":"Ice Wall","type":"TV"},
      {"mal_id":2,"title":"Koori no Jouheki 2nd Season","titles":[{"type":"Default","title":"Koori no Jouheki 2nd Season"}],"type":"TV"},
      {"mal_id":3,"title":"Koori no Jouheki","type":"Music"}
    ]""")

    @Test fun pickMal_judulSamaDipilih() {
        assertEquals(1, AnimeExtrasLogic.pickMal("Koori no Jouheki Sub Indo", hasil)?.malId)
    }

    @Test fun pickMal_musimDuaTidakSalahKeMusimSatu() {
        assertEquals(2, AnimeExtrasLogic.pickMal("Koori no Jouheki Season 2", hasil)?.malId)
        assertNull(AnimeExtrasLogic.pickMal("Koori no Jouheki Season 3", hasil))
    }

    @Test fun pickMal_tidakYakinMakaNull() {
        assertNull(AnimeExtrasLogic.pickMal("Anime Lain Sama Sekali", hasil))
        assertNull(AnimeExtrasLogic.pickMal("", hasil))
    }

    @Test fun pickMal_judulInggrisJugaCocok() {
        assertEquals(1, AnimeExtrasLogic.pickMal("Ice Wall", hasil)?.malId)
    }

    // ------------------------------------------------------------ karakter
    private val chars = obj("""{"data":[
      {"character":{"mal_id":10,"name":"Sup, A","images":{"jpg":{"image_url":"https://cdn/a.jpg"}}},"role":"Supporting","favorites":5,
       "voice_actors":[{"person":{"mal_id":100,"name":"JP One","images":{"jpg":{"image_url":"https://cdn/p1.jpg"}}},"language":"Japanese"}]},
      {"character":{"mal_id":11,"name":"Main, B","images":{"webp":{"image_url":"https://cdn/b.webp"},"jpg":{"image_url":"https://cdn/b.jpg"}}},"role":"Main","favorites":1,
       "voice_actors":[{"person":{"mal_id":101,"name":"EN Two","images":{"jpg":{"image_url":"https://cdn/p2.jpg"}}},"language":"English"},
                       {"person":{"mal_id":102,"name":"JP Two","images":{"jpg":{"image_url":"https://cdn/p3.jpg"}}},"language":"Japanese"}]},
      {"character":{"mal_id":12,"name":"Main, C","images":{"jpg":{"image_url":"https://cdn/images/questionmark_23.gif"}}},"role":"Main","favorites":900,"voice_actors":[]}
    ]}""")

    @Test fun karakter_mainDuluLaluFavorit() {
        val c = AnimeExtrasLogic.parseCharacters(chars)
        assertEquals(listOf(12, 11, 10), c.map { it.id })
        assertTrue(c[0].main && c[1].main && !c[2].main)
    }

    @Test fun karakter_fotoWebpDiutamakan_dummyDikosongkan() {
        val c = AnimeExtrasLogic.parseCharacters(chars).associateBy { it.id }
        assertEquals("https://cdn/b.webp", c[11]?.image)
        assertEquals("", c[12]?.image)
    }

    @Test fun bahasa_japaneseDulu_dinamis() {
        assertEquals(listOf("Japanese", "English"), AnimeExtrasLogic.languages(AnimeExtrasLogic.parseCharacters(chars)))
    }

    @Test fun seiyuu_menurutBahasa() {
        val c = AnimeExtrasLogic.parseCharacters(chars).first { it.id == 11 }
        assertEquals("JP Two", AnimeExtrasLogic.voiceFor(c, "Japanese")?.person?.name)
        assertEquals("EN Two", AnimeExtrasLogic.voiceFor(c, "english")?.person?.name)
        assertNull(AnimeExtrasLogic.voiceFor(c, "Korean"))
    }

    @Test fun karakter_jsonKosongAtauRusak_tidakCrash() {
        assertTrue(AnimeExtrasLogic.parseCharacters(obj("{}")).isEmpty())
        assertTrue(AnimeExtrasLogic.parseCharacters(obj("""{"data":[{"role":"Main"},{"character":{"name":"x"}}]}""")).isEmpty())
    }

    // ------------------------------------------------------------ staff
    @Test fun staff_peranPentingDulu() {
        val s = AnimeExtrasLogic.parseStaff(obj("""{"data":[
          {"person":{"mal_id":1,"name":"Key Animator","images":{"jpg":{"image_url":"u1"}}},"positions":["Key Animation"]},
          {"person":{"mal_id":2,"name":"Sutradara","images":{"jpg":{"image_url":"u2"}}},"positions":["Director","Episode Director"]},
          {"person":{"mal_id":3,"name":"Komposer","images":{"jpg":{"image_url":"u3"}}},"positions":["Music"]}
        ]}"""))
        assertEquals(listOf(2, 3, 1), s.map { it.person.id })
        assertEquals(listOf("Director", "Episode Director"), s[0].positions)
    }

    // ------------------------------------------------------------ tema Jikan
    @Test fun temaJikan_barisLengkap() {
        val t = AnimeExtrasLogic.parseThemeLine("""#2: "Gurenge (紅蓮華)" by LiSA (eps 1-12)""", ThemeKind.OP, 1)
        assertEquals(ThemeKind.OP, t.kind); assertEquals(2, t.no)
        assertEquals("Gurenge (紅蓮華)", t.title); assertEquals("LiSA", t.artist); assertEquals("eps 1-12", t.eps)
    }

    @Test fun temaJikan_tanpaNomorTanpaEps_nomorDariUrutan() {
        val t = AnimeExtrasLogic.parseThemeLine("\"Judul\" by Artis (CV: Seseorang)", ThemeKind.ED, 3)
        assertEquals(4, t.no); assertEquals("Judul", t.title); assertEquals("Artis (CV: Seseorang)", t.artist); assertEquals("", t.eps)
    }

    @Test fun temaJikan_bentukAneh_tetapTampilSebagaiJudul() {
        val t = AnimeExtrasLogic.parseThemeLine("Lagu tanpa tanda kutip", ThemeKind.OP, 0)
        assertEquals("Lagu tanpa tanda kutip", t.title); assertEquals("", t.artist); assertEquals(1, t.no)
    }

    @Test fun temaJikan_opDanEd() {
        val l = AnimeExtrasLogic.parseThemes(obj("""{"data":{"openings":["1: \"A\" by X"],"endings":["1: \"B\" by Y","2: \"C\" by Z (eps 5-8)"]}}"""))
        assertEquals(listOf("OP1", "ED1", "ED2"), l.map { "${it.kind}${it.no}" })
    }

    // ------------------------------------------------------------ AnimeThemes + gabung
    private val at = obj("""{"anime":[{"animethemes":[
      {"type":"OP","sequence":1,"song":{"title":"A","artists":[{"name":"X"},{"name":"X2"}]},
       "animethemeentries":[{"episodes":"1-12","videos":[{"audio":{"link":"https://a.animethemes.moe/A.ogg"}}]}]},
      {"type":"ED","sequence":null,"song":{"title":"B","artists":[{"name":"Y"}]},
       "animethemeentries":[{"episodes":"1-12","videos":[{"audio":null}]}]},
      {"type":"XX","sequence":1}
    ]}]}""")

    @Test fun animeThemes_audioDanArtis() {
        val l = AnimeExtrasLogic.parseAnimeThemes(at)
        assertEquals(2, l.size)
        assertEquals("https://a.animethemes.moe/A.ogg", l[0].audio); assertEquals("X, X2", l[0].artist)
        assertEquals(1, l[1].no); assertEquals("", l[1].audio)
    }

    @Test fun animeThemes_linkBukanHttpsDitolak() {
        val l = AnimeExtrasLogic.parseAnimeThemes(obj("""{"anime":[{"animethemes":[{"type":"OP","sequence":1,"song":{"title":"A"},
          "animethemeentries":[{"videos":[{"audio":{"link":"http://x/a.ogg"}}]}]}]}]}"""))
        assertEquals("", l[0].audio)
    }

    @Test fun gabung_audioMenempelDiLaguJikan() {
        val jikan = AnimeExtrasLogic.parseThemes(obj("""{"data":{"openings":["1: \"A\" by X (eps 1-12)"],"endings":["1: \"B\" by Y"]}}"""))
        val m = AnimeExtrasLogic.mergeThemes(jikan, AnimeExtrasLogic.parseAnimeThemes(at))
        assertEquals(2, m.size)
        assertEquals("https://a.animethemes.moe/A.ogg", m[0].audio); assertEquals("eps 1-12", m[0].eps)
        assertTrue(m[1].audio.isEmpty())
    }

    @Test fun gabung_jikanKosong_isiDariAnimeThemes() {
        val m = AnimeExtrasLogic.mergeThemes(emptyList(), AnimeExtrasLogic.parseAnimeThemes(at))
        assertEquals(listOf("OP1", "ED1"), m.map { "${it.kind}${it.no}" })
        assertNotNull(m.firstOrNull { it.audio.isNotEmpty() })
    }

    @Test fun gabung_nomorBeda_dicocokkanLewatJudul() {
        val jikan = listOf(ThemeSong(ThemeKind.OP, 1, "A", "X", ""), ThemeSong(ThemeKind.OP, 2, "Lagu Lain", "Q", ""))
        val atl = listOf(ThemeSong(ThemeKind.OP, 1, "Lagu Lain", "Q", "", "https://a/x.ogg"), ThemeSong(ThemeKind.OP, 2, "A", "X", "", "https://a/y.ogg"))
        val m = AnimeExtrasLogic.mergeThemes(jikan, atl)
        assertEquals("https://a/y.ogg", m.first { it.title == "A" }.audio)
        assertFalse(m.first { it.title == "Lagu Lain" }.audio.isEmpty())
    }

    // ------------------------------------------------------------ relasi musim & galeri sampul
    @Test fun relasi_hanyaAnime_urutanPrioritas() {
        val r = AnimeExtrasLogic.parseRelations(obj("""{"data":[
          {"relation":"Adaptation","entry":[{"mal_id":50,"type":"manga","name":"Manga"}]},
          {"relation":"Side story","entry":[{"mal_id":30,"type":"anime","name":"Side"}]},
          {"relation":"Sequel","entry":[{"mal_id":20,"type":"anime","name":"Lanjutan"},{"mal_id":21,"type":"manga","name":"Novel"}]},
          {"relation":"Other","entry":[{"mal_id":40,"type":"anime","name":"Lain"}]},
          {"relation":"Prequel","entry":[{"mal_id":10,"type":"anime","name":"Awal"}]},
          {"relation":"Summary","entry":[{"mal_id":20,"type":"anime","name":"Lanjutan (dobel)"}]}
        ]}"""))
        assertEquals(listOf(10, 20, 30, 40), r.map { it.malId })
        assertEquals(listOf("Prequel", "Sequel", "Side story", "Other"), r.map { it.relation })
    }

    @Test fun relasi_kosongAtauRusak_tidakCrash() {
        assertTrue(AnimeExtrasLogic.parseRelations(obj("{}")).isEmpty())
        assertTrue(AnimeExtrasLogic.parseRelations(obj("""{"data":[{"relation":"Sequel"},{"entry":[{"type":"anime"}]}]}""")).isEmpty())
    }

    @Test fun relasi_urutanAsliDijagaDalamSatuRelasi() {
        val r = AnimeExtrasLogic.parseRelations(obj("""{"data":[{"relation":"Sequel","entry":[
          {"mal_id":3,"type":"anime","name":"C"},{"mal_id":1,"type":"anime","name":"A"},{"mal_id":2,"type":"anime","name":"B"}]}]}"""))
        assertEquals(listOf(3, 1, 2), r.map { it.malId })
    }

    @Test fun gambar_webpBesarDiutamakan_httpDitolak_tanpaDuplikat() {
        val l = AnimeExtrasLogic.parsePictures(obj("""{"data":[
          {"jpg":{"image_url":"https://c/1.jpg","large_image_url":"https://c/1l.jpg"},"webp":{"large_image_url":"https://c/1.webp"}},
          {"jpg":{"large_image_url":"https://c/2l.jpg"}},
          {"jpg":{"image_url":"http://c/3.jpg"}},
          {"jpg":{"large_image_url":"https://c/2l.jpg"}}
        ]}"""))
        assertEquals(listOf("https://c/1.webp", "https://c/2l.jpg"), l)
    }

    // ------------------------------------------------------------ Cour N ↔ Part N ↔ Nth Season
    @Test fun canon_courDanPart_jadiSeason() {
        assertEquals("Judul Season 2", AnimeExtrasLogic.canon("Judul Cour 2"))
        assertEquals("Judul Season 3", AnimeExtrasLogic.canon("Judul part 3"))
    }

    @Test fun varian_courDua_memberiPartDanOrdinalDanNamaDasar() {
        val v = AnimeExtrasLogic.queryVariants("Chitose-kun wa Ramune Bin no Naka Cour 2 Sub Indo")
        assertEquals(
            listOf("Chitose-kun wa Ramune Bin no Naka Cour 2", "Chitose-kun wa Ramune Bin no Naka Part 2",
                "Chitose-kun wa Ramune Bin no Naka 2nd Season", "Chitose-kun wa Ramune Bin no Naka"), v,
        )
    }

    @Test fun varian_tanpaPenanda_satuSaja() {
        assertEquals(listOf("Frieren"), AnimeExtrasLogic.queryVariants("Frieren Sub Indo"))
        assertTrue(AnimeExtrasLogic.queryVariants("   ").isEmpty())
    }

    @Test fun pickMal_courDua_cocokDenganSecondSeasonDanPart() {
        val r = arr("""[
          {"mal_id":1,"type":"TV","title":"Chitose-kun wa Ramune Bin no Naka"},
          {"mal_id":2,"type":"TV","title":"Chitose-kun wa Ramune Bin no Naka 2nd Season"}]""")
        assertEquals(2, AnimeExtrasLogic.pickMal("Chitose-kun wa Ramune Bin no Naka Cour 2", r)?.malId)
        val r2 = arr("""[{"mal_id":3,"type":"TV","title":"Chitose-kun wa Ramune Bin no Naka Part 2"}]""")
        assertEquals(3, AnimeExtrasLogic.pickMal("Chitose-kun wa Ramune Bin no Naka Cour 2", r2)?.malId)
    }

    @Test fun pickMal_courDua_tidakSalahPilihMusimSatu() {
        val r = arr("""[{"mal_id":1,"type":"TV","title":"Chitose-kun wa Ramune Bin no Naka"}]""")
        assertNull(AnimeExtrasLogic.pickMal("Chitose-kun wa Ramune Bin no Naka Cour 2", r))
    }

    @Test fun karakter_gambarNullAtauKosong_fallbackKeWebp_tidakCrash() {
        val l = AnimeExtrasLogic.parseCharacters(obj("""{"data":[
          {"role":"Main","favorites":null,"character":{"mal_id":1,"name":"A","images":{"jpg":{"image_url":null},"webp":{"image_url":"https://c/a.webp"}}},"voice_actors":null},
          {"role":"Supporting","character":{"mal_id":2,"name":"B","images":null}}]}"""))
        assertEquals(listOf("https://c/a.webp", ""), l.map { it.image })
    }
}
