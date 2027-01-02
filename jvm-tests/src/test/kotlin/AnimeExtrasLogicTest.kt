package com.ninonime.app.data

import com.ninonime.app.data.AnimeAbout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Tab Detail: pencocokan judul → AniList, pembaca JSON AniList GraphQL (karakter, staff, relasi, sampul) & AnimeThemes. */
class AnimeExtrasLogicTest {
    private fun obj(s: String) = Json.parseToJsonElement(s) as JsonObject
    private fun arr(s: String) = Json.parseToJsonElement(s) as JsonArray

    // ------------------------------------------------------------ judul
    @Test fun cleanQuery_buangEmbelEmbelSitus() {
        assertEquals("Koori no Jouheki Season 2", AnimeExtrasLogic.cleanQuery("Nonton Koori no Jouheki Season 2 Subtitle Indonesia [BD] (Batch)"))
        assertEquals("Zatsu Tabi", AnimeExtrasLogic.cleanQuery("Zatsu Tabi Sub Indo"))
    }

    @Test fun canon_courPartDanOrdinal_jadiSeason() {
        assertEquals("Judul Season 2", AnimeExtrasLogic.canon("Judul Cour 2"))
        assertEquals("Judul Season 3", AnimeExtrasLogic.canon("Judul part 3"))
        assertEquals("Judul Season 2", AnimeExtrasLogic.canon("Judul 2nd Cour"))
    }

    @Test fun varian_courDua_memberiPartDanOrdinalDanNamaDasar() {
        assertEquals(
            listOf("Chitose-kun wa Ramune Bin no Naka Cour 2", "Chitose-kun wa Ramune Bin no Naka Part 2",
                "Chitose-kun wa Ramune Bin no Naka 2nd Season", "Chitose-kun wa Ramune Bin no Naka"),
            AnimeExtrasLogic.queryVariants("Chitose-kun wa Ramune Bin no Naka Cour 2 Sub Indo"),
        )
    }

    @Test fun varian_tanpaPenanda_satuSaja() {
        assertEquals(listOf("Frieren"), AnimeExtrasLogic.queryVariants("Frieren Sub Indo"))
        assertTrue(AnimeExtrasLogic.queryVariants("   ").isEmpty())
    }

    // ------------------------------------------------------------ pencocokan AniList
    private val hasil = arr("""[
      {"id":10,"idMal":100,"title":{"romaji":"Koori no Jouheki","english":"Ice Wall","native":null},"synonyms":[],"format":"TV"},
      {"id":20,"idMal":200,"title":{"romaji":"Koori no Jouheki 2nd Season","english":null,"native":null},"synonyms":null,"format":"TV"},
      {"id":30,"idMal":null,"title":{"romaji":"Koori no Jouheki","english":null,"native":null},"format":"MUSIC"}
    ]""")

    @Test fun pick_judulSamaDipilih_formatMusicDibuang() {
        val m = AnimeExtrasLogic.pickAniList("Koori no Jouheki Sub Indo".let(AnimeExtrasLogic::cleanQuery), hasil)
        assertEquals(10, m?.anilistId); assertEquals(100, m?.malId); assertEquals("Koori no Jouheki", m?.title)
    }

    @Test fun pick_musimDuaTidakSalahKeMusimSatu() {
        assertEquals(20, AnimeExtrasLogic.pickAniList("Koori no Jouheki Season 2", hasil)?.anilistId)
    }

    @Test fun pick_judulInggrisDanSinonimJugaCocok() {
        assertEquals(10, AnimeExtrasLogic.pickAniList("Ice Wall", hasil)?.anilistId)
        val s = arr("""[{"id":5,"idMal":55,"title":{"romaji":"Chitose-kun wa Ramune Bin no Naka","english":null,"native":null},"synonyms":["Chiramune"],"format":"TV"}]""")
        assertEquals(5, AnimeExtrasLogic.pickAniList("Chiramune", s)?.anilistId)
    }

    @Test fun pick_tidakYakin_null_idMalKosongJadiNol() {
        assertNull(AnimeExtrasLogic.pickAniList("Judul Yang Tidak Ada", hasil))
        assertEquals(0, AnimeExtrasLogic.parseMatch(obj("""{"id":7,"idMal":null,"title":{"romaji":"X"}}"""))?.malId)
        assertNull(AnimeExtrasLogic.parseMatch(null))
    }

    @Test fun pick_courDua_cocokDenganPartDuaDanSecondSeason() {
        val r = arr("""[
          {"id":1,"idMal":1,"title":{"romaji":"Chitose-kun wa Ramune Bin no Naka","english":"Chitose Is in the Ramune Bottle","native":null},"format":"TV"},
          {"id":2,"idMal":2,"title":{"romaji":"Chitose-kun wa Ramune Bin no Naka Part 2","english":"Chitose Is in the Ramune Bottle 2nd Cour","native":null},"format":"TV"}]""")
        assertEquals(2, AnimeExtrasLogic.pickAniList("Chitose-kun wa Ramune Bin no Naka Cour 2", r)?.anilistId)
        val r2 = arr("""[{"id":3,"idMal":3,"title":{"romaji":"Chitose-kun wa Ramune Bin no Naka 2nd Season"},"format":"TV"}]""")
        assertEquals(3, AnimeExtrasLogic.pickAniList("Chitose-kun wa Ramune Bin no Naka Cour 2", r2)?.anilistId)
    }

    @Test fun pick_courDua_tidakSalahPilihMusimSatu() {
        val r = arr("""[{"id":1,"idMal":1,"title":{"romaji":"Chitose-kun wa Ramune Bin no Naka"},"format":"TV"}]""")
        assertNull(AnimeExtrasLogic.pickAniList("Chitose-kun wa Ramune Bin no Naka Cour 2", r))
    }

    // ------------------------------------------------------------ karakter & seiyuu
    private val cast = obj("""{"data":{"Media":{"characters":{"edges":[
      {"role":"SUPPORTING","node":{"id":2,"name":{"full":"Mikasa","native":"ミカサ"},"image":{"large":"https://s4.anilist.co/c2.png"}},
       "voiceActors":[{"id":11,"name":{"full":"Yui Ishikawa"},"languageV2":"Japanese","image":{"large":"https://s4.anilist.co/s11.png"}}]},
      {"role":"MAIN","node":{"id":1,"name":{"full":"Eren Yeager","native":null},"image":{"large":"https://s4.anilist.co/c1.png"}},
       "voiceActors":[
         {"id":21,"name":{"full":"Bryce Papenbrook"},"languageV2":"English","image":{"large":"https://s4.anilist.co/s21.png"}},
         {"id":22,"name":{"full":"Yuuki Kaji"},"languageV2":"Japanese","image":null},
         {"id":23,"name":{"full":null},"languageV2":"Korean","image":null}]},
      {"role":"MAIN","node":{"id":3,"name":{"full":null,"native":null},"image":null},"voiceActors":null},
      {"role":"BACKGROUND","node":null}
    ]}}}}""")

    @Test fun karakter_mainDuluLaluUrutanAniList_namaKosongDibuang() {
        val l = AnimeExtrasLogic.parseCharacters(cast)
        assertEquals(listOf(1, 2), l.map { it.id })
        assertTrue(l[0].main); assertTrue(!l[1].main)
        assertEquals("https://s4.anilist.co/c1.png", l[0].image)
    }

    @Test fun seiyuu_bahasaDinamis_japaneseDulu_dataNullAman() {
        val l = AnimeExtrasLogic.parseCharacters(cast)
        assertEquals(listOf("Japanese", "English"), AnimeExtrasLogic.languages(l))
        assertEquals("Yuuki Kaji", AnimeExtrasLogic.voiceFor(l[0], "Japanese")?.person?.name)
        assertEquals("", AnimeExtrasLogic.voiceFor(l[0], "Japanese")?.person?.image)       // image null → kosong, bukan crash
        assertEquals(2, l[0].voices.size)                                                    // seiyuu tanpa nama dibuang
        assertNull(AnimeExtrasLogic.voiceFor(l[1], "English"))
    }

    @Test fun karakter_jsonKosongRusakAtauGalat_tidakCrash() {
        assertTrue(AnimeExtrasLogic.parseCharacters(obj("{}")).isEmpty())
        assertTrue(AnimeExtrasLogic.parseCharacters(obj("""{"data":{"Media":null}}""")).isEmpty())
        assertTrue(AnimeExtrasLogic.parseCharacters(obj("""{"data":{"Media":{"characters":null}}}""")).isEmpty())
        assertTrue(AnimeExtrasLogic.parseCharacters(obj("""{"data":{"Media":{"characters":{"edges":[1,"x",null]}}}}""")).isEmpty())
    }

    @Test fun gambarDefaultAniList_dikosongkan() {
        val l = AnimeExtrasLogic.parseCharacters(obj("""{"data":{"Media":{"characters":{"edges":[
          {"role":"MAIN","node":{"id":1,"name":{"full":"A"},"image":{"large":"https://s4.anilist.co/file/anilistcdn/character/large/default.jpg"}}}]}}}}"""))
        assertEquals("", l[0].image)
    }

    // ------------------------------------------------------------ staff
    @Test fun staff_peranPentingDulu_peranGandaDigabung_namaKosongDibuang() {
        val s = AnimeExtrasLogic.parseStaff(obj("""{"data":{"Media":{"staff":{"edges":[
          {"role":"Key Animation","node":{"id":5,"name":{"full":"Animator"},"image":{"large":"https://s4.anilist.co/5.png"}}},
          {"role":"Music","node":{"id":6,"name":{"full":"Komposer"},"image":null}},
          {"role":"Director","node":{"id":7,"name":{"full":"Sutradara"},"image":null}},
          {"role":"Episode Director (ep 1)","node":{"id":7,"name":{"full":"Sutradara"},"image":null}},
          {"role":"Producer","node":{"id":8,"name":{"full":null},"image":null}}
        ]}}}}"""))
        assertEquals(listOf("Sutradara", "Komposer", "Animator"), s.map { it.person.name })
        assertEquals(listOf("Director", "Episode Director (ep 1)"), s[0].positions)
    }

    @Test fun staff_directorOfPhotographyBukanDirector_perantambahanDalamKurungTetapDikenali() {
        val s = AnimeExtrasLogic.parseStaff(obj("""{"data":{"Media":{"staff":{"edges":[
          {"role":"Director of Photography","node":{"id":1,"name":{"full":"DP"}}},
          {"role":"Music (eps 1-3)","node":{"id":2,"name":{"full":"Komposer"}}},
          {"role":"Director","node":{"id":3,"name":{"full":"Sutradara"}}}]}}}}"""))
        assertEquals(listOf("Sutradara", "Komposer", "DP"), s.map { it.person.name })
    }

    @Test fun staff_kosongAtauRusak_tidakCrash() {
        assertTrue(AnimeExtrasLogic.parseStaff(obj("{}")).isEmpty())
        assertTrue(AnimeExtrasLogic.parseStaff(obj("""{"data":{"Media":{"staff":{"edges":null}}}}""")).isEmpty())
    }

    // ------------------------------------------------------------ AnimeThemes (audio)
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

    // jawaban GraphQL nyata untuk Tsuihou Sareta Cheat Fuyo Majutsushi (AniList 207329)
    private val clips = obj("""{"data":{"filterAnimeByExternalSite":[{"themes":[
      {"type":"OP","sequence":null,"song":{"title":{"romaji":"Ember Torch","native":"エンバートーチ"},"staff":[{"role":"Performance","alias":null,"artist":{"name":{"main":"sumika"}}}]},
       "entries":[{"episodes":"1-","videos":{"nodes":[{"audio":{"link":"https://a.animethemes.moe/OP1.ogg"}}]}},{"episodes":"11","videos":{"nodes":[{"audio":{"link":"https://a.animethemes.moe/OP1v2.ogg"}}]}}]},
      {"type":"ED","sequence":null,"song":{"title":{"romaji":"Role Playing Life","native":"ロールプレイングライフ"},"staff":[{"role":"Performance","alias":null,"artist":{"name":{"main":"Luov"}}}]},
       "entries":[{"episodes":"2-","videos":{"nodes":[{"audio":{"link":"https://a.animethemes.moe/ED1.ogg"}}]}},{"episodes":"11","videos":{"nodes":[{"audio":{"link":"https://a.animethemes.moe/ED1v2.ogg"}}]}}]}]}]}}""")

    @Test fun animeThemes_graphql_audioDipasangkanKeDaftarMal() {
        val c = AnimeExtrasLogic.parseThemeClips(clips); assertEquals(4, c.size)
        val mal = listOf(
            ThemeSong(ThemeKind.OP, 1, "Ember Torch (エンバートーチ)", "sumika", "eps 2-12"),
            ThemeSong(ThemeKind.ED, 1, "Ember Torch (エンバートーチ)", "sumika", "eps 1"),
            ThemeSong(ThemeKind.ED, 2, "Role-Playing Life (ロールプレイングライフ)", "Luov", "eps 2-10"),
            ThemeSong(ThemeKind.ED, 3, "Role-Playing Life", "Lily Flambert (CV: Lynn)", "eps 11"),
            ThemeSong(ThemeKind.ED, 4, "Lagu Lain", "X", ""),
        )
        assertEquals(listOf("OP1", "OP1", "ED1", "ED1v2", ""), AnimeExtrasLogic.attachClips(mal, c).map { it.audio.substringAfterLast('/').removeSuffix(".ogg") })
        assertEquals(listOf("Ember Torch (エンバートーチ)" to "sumika", "Role Playing Life (ロールプレイングライフ)" to "Luov"), AnimeExtrasLogic.songsOf(c).map { it.title to it.artist })
        assertTrue(AnimeExtrasLogic.parseThemeClips(obj("{}")).isEmpty()); assertTrue(AnimeExtrasLogic.parseThemeClips(obj("""{"data":{"filterAnimeByExternalSite":[]}}""")).isEmpty())
    }

    @Test fun animeThemes_linkBukanHttpsDitolak_dataKosongAman() {
        val l = AnimeExtrasLogic.parseAnimeThemes(obj("""{"anime":[{"animethemes":[{"type":"OP","sequence":1,"song":{"title":"A"},
          "animethemeentries":[{"videos":[{"audio":{"link":"http://x/a.ogg"}}]}]}]}]}"""))
        assertEquals("", l[0].audio)
        assertTrue(AnimeExtrasLogic.parseAnimeThemes(obj("""{"anime":[]}""")).isEmpty())
        assertTrue(AnimeExtrasLogic.parseAnimeThemes(obj("{}")).isEmpty())
    }

    // ------------------------------------------------------------ relasi (SEASON)
    @Test fun relasi_hanyaAnime_urutanPrioritas_labelRapi() {
        val r = AnimeExtrasLogic.parseRelations(obj("""{"data":{"Media":{"relations":{"edges":[
          {"relationType":"SOURCE","node":{"id":50,"type":"MANGA","title":{"romaji":"Manga"}}},
          {"relationType":"SIDE_STORY","node":{"id":30,"type":"ANIME","title":{"romaji":"Side","english":"Side EN"}}},
          {"relationType":"SEQUEL","node":{"id":20,"type":"ANIME","title":{"romaji":"Lanjutan"}}},
          {"relationType":"OTHER","node":{"id":40,"type":"ANIME","title":{"romaji":null,"english":"Lain"}}},
          {"relationType":"PREQUEL","node":{"id":10,"type":"ANIME","title":{"romaji":"Awal"}}},
          {"relationType":"PARENT","node":{"id":15,"type":"ANIME","title":{"romaji":"Induk"}}},
          {"relationType":"SUMMARY","node":{"id":20,"type":"ANIME","title":{"romaji":"Lanjutan (dobel)"}}},
          {"relationType":"ALTERNATIVE","node":{"id":60,"type":"ANIME","title":{"romaji":"Alt"}}}
        ]}}}}"""))
        assertEquals(listOf(10, 20, 15, 30, 60, 40), r.map { it.id })
        assertEquals(listOf("Prequel", "Sequel", "Parent story", "Side story", "Alternative version", "Other"), r.map { it.relation })
        assertEquals("Lain", r.last().title)                          // romaji null → english
    }

    @Test fun relasi_kosongAtauRusak_tidakCrash() {
        assertTrue(AnimeExtrasLogic.parseRelations(obj("{}")).isEmpty())
        assertTrue(AnimeExtrasLogic.parseRelations(obj("""{"data":{"Media":{"relations":{"edges":[{"relationType":"SEQUEL"},{"node":{"type":"ANIME"}}]}}}}""")).isEmpty())
    }

    @Test fun relasi_urutanAsliDijagaDalamSatuRelasi() {
        val r = AnimeExtrasLogic.parseRelations(obj("""{"data":{"Media":{"relations":{"edges":[
          {"relationType":"SEQUEL","node":{"id":3,"type":"ANIME","title":{"romaji":"C"}}},
          {"relationType":"SEQUEL","node":{"id":1,"type":"ANIME","title":{"romaji":"A"}}},
          {"relationType":"SEQUEL","node":{"id":2,"type":"ANIME","title":{"romaji":"B"}}}]}}}}"""))
        assertEquals(listOf(3, 1, 2), r.map { it.id })
    }

    @Test fun relasi_jenisTakDikenal_labelDirapikan() {
        assertEquals("Side story", AnimeExtrasLogic.relationLabel("side_story"))
        assertEquals("Compilation", AnimeExtrasLogic.relationLabel("COMPILATION"))
    }

    // ------------------------------------------------------------ sampul (COVER)
    @Test fun sampul_coverBannerLokal_tanpaDuplikat_httpDitolak() {
        val root = obj("""{"data":{"Media":{"coverImage":{"extraLarge":"https://s4.anilist.co/xl.jpg","large":"https://s4.anilist.co/l.jpg"},"bannerImage":"https://s4.anilist.co/b.jpg"}}}""")
        val l = AnimeExtrasLogic.parseCovers(root, "https://cdn.myanimelist.net/p.jpg")
        assertEquals(listOf("https://s4.anilist.co/xl.jpg", "https://s4.anilist.co/b.jpg", "https://cdn.myanimelist.net/p.jpg"), l.map { it.url })
        assertEquals(listOf(false, true, false), l.map { it.wide })
        assertEquals(2, AnimeExtrasLogic.parseCovers(root, "https://s4.anilist.co/xl.jpg").size)         // poster lokal yang sama tidak diulang
        assertEquals(2, AnimeExtrasLogic.parseCovers(root, "http://x/p.jpg").size)
    }

    @Test fun sampul_tanpaCover_pakaiLokalSaja_nullAman() {
        assertEquals(listOf("https://c/p.jpg"), AnimeExtrasLogic.parseCovers(obj("""{"data":{"Media":{"coverImage":null,"bannerImage":null}}}"""), "https://c/p.jpg").map { it.url })
        assertTrue(AnimeExtrasLogic.parseCovers(obj("{}")).isEmpty())
        assertNotNull(AnimeExtrasLogic.media(obj("""{"data":{"Media":{}}}""")))
    }

    // ------------------------------------------------------------ galat GraphQL
    @Test fun graphqlError_pesanDiambil() {
        assertEquals("Too Many Requests.", AnimeExtrasLogic.graphqlError(obj("""{"errors":[{"message":"Too Many Requests.","status":429}],"data":null}""")))
        assertNull(AnimeExtrasLogic.graphqlError(obj("""{"data":{"Media":null}}""")))
    }

    // ------------------------------------------------------------ relasi: banner, sampul, metadata
    @Test fun relasi_bannerCoverFormatTahunEpisode() {
        val r = AnimeExtrasLogic.parseRelations(obj("""{"data":{"Media":{"relations":{"edges":[
          {"relationType":"SEQUEL","node":{"id":1,"type":"ANIME","format":"TV","seasonYear":2020,"episodes":12,"bannerImage":"https://s4.anilist.co/b.jpg",
            "coverImage":{"extraLarge":"https://s4.anilist.co/xl.jpg","large":"https://s4.anilist.co/l.jpg"},"title":{"romaji":"A"}}},
          {"relationType":"SIDE_STORY","node":{"id":2,"type":"ANIME","format":"MOVIE","seasonYear":null,"episodes":1,"bannerImage":null,
            "coverImage":{"extraLarge":null,"large":"https://s4.anilist.co/l2.jpg"},"title":{"romaji":"B"}}},
          {"relationType":"SPIN_OFF","node":{"id":3,"type":"ANIME","format":"TV_SHORT","episodes":null,"bannerImage":"http://x/b.jpg","coverImage":null,"title":{"romaji":"C"}}}
        ]}}}}"""))
        assertEquals("https://s4.anilist.co/b.jpg", r[0].banner); assertEquals("https://s4.anilist.co/xl.jpg", r[0].cover)
        assertEquals("TV · 2020 · 12 eps", r[0].meta)
        assertEquals("", r[1].banner); assertEquals("https://s4.anilist.co/l2.jpg", r[1].cover)          // banner null → kosong, cover jatuh ke 'large'
        assertEquals("Movie · 1 eps", r[1].meta)
        assertEquals("", r[2].banner); assertEquals("", r[2].cover); assertEquals("TV Short", r[2].meta)   // http ditolak, null aman
    }

    // ------------------------------------------------------------ daftar lagu dari halaman MyAnimeList
    private val malHtml = """
      <h2>Theme Songs</h2><div id="songs" class="theme-songs pl8" style="display:none;">
      <span class="theme-songs-op">Opening</span><div class="di-b"><script>var x = 1;</script>
      <table border="0" width="100%"><tr>
        <td width="8%"><div class="oped-preview-button" onClick="playPreview('1','x')"></div><audio id="preview_1"><source src="" type="audio/mp3"></audio></td>
        <td width="84%" style="vertical-align: middle;">1:&nbsp;<a href="javascript:openMusicLinkPopup('1', 'Guren no Yumiya', 'Linked\x20Horizon', 'x');">&quot;Guren no Yumiya (&#32005;&#34030;&#12398;&#24339;&#30690;)&quot;</a>&nbsp;by Linked Horizon&nbsp;(eps 1-13)<input type="hidden" id="spotify_url_1" value="https://open.spotify.com/track/x"/>
        </td><td width="8%"></td></tr>
        <tr><td width="8%"></td>
        <td width="84%" style="vertical-align: middle;">2:&nbsp;<a href="#">&quot;Jiyuu no Tsubasa&quot;</a>&nbsp;by Linked Horizon&nbsp;(eps 14-25)</td></tr></table></div>
      <span class="theme-songs-ed">Ending</span><div class="di-b">
      <table border="0" width="100%"><tr><td width="8%"></td>
        <td width="84%">1:&nbsp;<a href="#">&quot;Utsukushiki Zankoku na Sekai&quot;</a>&nbsp;by Yoko Hikasa</td></tr></table></div>
      <h2>Reviews</h2><table><tr><td width="84%">bukan lagu</td></tr></table>"""

    @Test fun malThemes_opDanEd_judulArtisEpisode() {
        val l = AnimeExtrasLogic.parseMalThemes(malHtml)
        assertEquals(listOf("OP1", "OP2", "ED1"), l.map { "${it.kind}${it.no}" })
        assertEquals("Guren no Yumiya (紅蓮の弓矢)", l[0].title); assertEquals("Linked Horizon", l[0].artist); assertEquals("eps 1-13", l[0].eps)
        assertEquals("Jiyuu no Tsubasa", l[1].title)
        assertEquals("Yoko Hikasa", l[2].artist); assertEquals("", l[2].eps); assertEquals("", l[2].audio)
    }

    @Test fun malThemes_tanpaBagianLagu_atauRusak_kosongTanpaCrash() {
        assertTrue(AnimeExtrasLogic.parseMalThemes("").isEmpty())
        assertTrue(AnimeExtrasLogic.parseMalThemes("<html><body>tidak ada lagu</body></html>").isEmpty())
        assertTrue(AnimeExtrasLogic.parseMalThemes("""<span class="theme-songs-op">Opening</span><td width="84%">""").isEmpty())
    }

    @Test fun malThemes_hanyaOpening_atauHanyaEnding() {
        val op = AnimeExtrasLogic.parseMalThemes("""<span class="theme-songs-op">Opening</span><table><tr><td width="84%">1: "A" by X</td></tr></table>""")
        assertEquals(listOf(ThemeKind.OP), op.map { it.kind })
        val ed = AnimeExtrasLogic.parseMalThemes("""<span class="theme-songs-ed">Ending</span><table><tr><td width="84%">#1: "B" by Y (eps 1)</td></tr></table>""")
        assertEquals(listOf(ThemeKind.ED), ed.map { it.kind }); assertEquals("eps 1", ed[0].eps)
    }

    @Test fun barisTema_bentukAneh_tetapTampilSebagaiJudul() {
        val t = AnimeExtrasLogic.parseThemeLine("Lagu tanpa format", ThemeKind.ED, 2)
        assertEquals("Lagu tanpa format", t.title); assertEquals(3, t.no); assertEquals("", t.artist)
    }

    // ------------------------------------------------------------ iTunes: cover & cuplikan
    private val itunes = obj("""{"resultCount":3,"results":[
      {"trackName":"Guren No Yumiya (Cover)","artistName":"Penyanyi Lain","artworkUrl100":"https://is1.mzstatic.com/a/100x100bb.jpg","previewUrl":"https://audio-ssl.itunes.apple.com/x0.m4a"},
      {"trackName":"Guren No Yumiya","artistName":"Linked Horizon","artworkUrl100":"https://is1.mzstatic.com/b/100x100bb.jpg","previewUrl":"https://audio-ssl.itunes.apple.com/x1.m4a"},
      {"trackName":"Lain","artistName":"Linked Horizon","artworkUrl100":null,"previewUrl":null}]}""")

    @Test fun itunes_judulDanArtisCocok_cover300() {
        val m = AnimeExtrasLogic.parseItunes(itunes, "Guren no Yumiya (紅蓮の弓矢)", "Linked Horizon")
        assertEquals("https://is1.mzstatic.com/b/300x300bb.jpg", m?.cover); assertEquals("https://audio-ssl.itunes.apple.com/x1.m4a", m?.preview)
    }

    @Test fun itunes_artisBeda_atauJudulBeda_null() {
        assertNull(AnimeExtrasLogic.parseItunes(itunes, "Guren no Yumiya", "Artis Tidak Dikenal"))
        assertNull(AnimeExtrasLogic.parseItunes(itunes, "Judul Lain Sekali", "Linked Horizon"))
        assertNull(AnimeExtrasLogic.parseItunes(obj("{}"), "A", "B")); assertNull(AnimeExtrasLogic.parseItunes(itunes, "", ""))
    }

    @Test fun itunes_artisKosong_cukupJudul_hasilTanpaHttpsDitolak() {
        assertEquals("https://audio-ssl.itunes.apple.com/x1.m4a", AnimeExtrasLogic.parseItunes(itunes, "Guren no Yumiya", "")?.preview)
        val http = obj("""{"results":[{"trackName":"Satu","artistName":"A","artworkUrl100":"http://x/100x100bb.jpg","previewUrl":"http://x/p.m4a"}]}""")
        assertNull(AnimeExtrasLogic.parseItunes(http, "Satu", "A"))
    }

    @Test fun songQuery_songNative() {
        assertEquals("Guren no Yumiya", AnimeExtrasLogic.songQuery("\"Guren no Yumiya (紅蓮の弓矢)\""))
        assertEquals("紅蓮の弓矢", AnimeExtrasLogic.songNative("Guren no Yumiya (紅蓮の弓矢)"))
        assertNull(AnimeExtrasLogic.songNative("Judul (TV Size)"))
    }

    // ------------------------------------------------------------ buka Info langsung dari kartu SEASON
    @Test fun relasi_idMalDanJudulInggrisDibawa() {
        val r = AnimeExtrasLogic.parseRelations(obj("""{"data":{"Media":{"relations":{"edges":[
          {"relationType":"SEQUEL","node":{"id":1,"idMal":777,"type":"ANIME","title":{"romaji":"Shingeki no Kyojin 2","english":"Attack on Titan Season 2"}}},
          {"relationType":"SIDE_STORY","node":{"id":2,"idMal":null,"type":"ANIME","title":{"romaji":"Same","english":"same"}}}]}}}}"""))
        assertEquals(777, r[0].malId); assertEquals("Attack on Titan Season 2", r[0].alt)
        assertEquals(0, r[1].malId); assertEquals("", r[1].alt)                    // judul Inggris sama dgn romaji → kosong
    }

    @Test fun cocokJudul_persisDanCourSamaDenganSeason() {
        val wants = listOf("Chitose-kun wa Ramune Bin no Naka 2nd Season")
        val c = listOf(listOf("Chitose-kun wa Ramune Bin no Naka"), listOf("Chitose-kun wa Ramune Bin no Naka Cour 2 Sub Indo"))
        assertEquals(1, AnimeExtrasLogic.bestTitleMatch(wants, c))
    }

    @Test fun cocokJudul_musimBerbedaTidakDipilih_dan_kosongBilaTakYakin() {
        val wants = listOf("Shingeki no Kyojin Season 2")
        assertNull(AnimeExtrasLogic.bestTitleMatch(wants, listOf(listOf("Shingeki no Kyojin"), listOf("Shingeki no Kyojin Season 3"))))
        assertNull(AnimeExtrasLogic.bestTitleMatch(emptyList(), listOf(listOf("Apa saja"))))
        assertNull(AnimeExtrasLogic.bestTitleMatch(listOf("Judul A"), listOf(listOf("Sesuatu Lain Sama Sekali"))))
    }

    // ------------------------------------------------------------ YouTube InnerTube (lagu penuh)
    private fun ytSearch(vararg videos: String): JsonObject = obj(
        """{"contents":{"twoColumnSearchResultsRenderer":{"primaryContents":{"sectionListRenderer":{"contents":[{"itemSectionRenderer":{"contents":[${videos.joinToString(",")}]}}]}}}}}"""
    )

    private fun ytVideo(id: String, title: String, len: String, owner: String, badges: String = ""): String {
        val b = if (badges.isEmpty()) "[]" else """[{"metadataBadgeRenderer":{"label":"$badges"}}]"""
        return """{"videoRenderer":{"videoId":"$id","title":{"runs":[{"text":"$title"}]},"lengthText":{"simpleText":"$len"},"ownerText":{"runs":[{"text":"$owner"}]},"badges":$b}}"""
    }

    @Test fun youTubeQuery_judulBersihArtisOfficialAudio() {
        assertEquals("Unravel TK from Ling tosite sigure official audio", AnimeExtrasLogic.youTubeQuery("Unravel (日本語)", "TK from Ling tosite sigure"))
        assertEquals("Ember Torch sumika official audio", AnimeExtrasLogic.youTubeQuery("Ember Torch (エンバートーチ)", "sumika"))
        assertEquals("unravel official audio", AnimeExtrasLogic.youTubeQuery("unravel", "   "))
    }

    @Test fun ytSearch_pilihOfficialAudioBukanLiveCoverAtauLoop() {
        val root = ytSearch(
            ytVideo("liveId_____", "unravel (Live)", "4:30", "Some Channel"),
            ytVideo("coverId____", "Unravel - Cover", "4:05", "Cover Channel"),
            ytVideo("loopId_____", "Unravel 1 Hour Loop", "1:00:00", "Loops"),
            ytVideo("shortId____", "unravel", "0:45", "Shorts"),
            ytVideo("mvId_______", "unravel Music Video", "4:03", "TK from Ling tosite sigure"),
            ytVideo("audioId____", "unravel", "4:04", "TK from Ling tosite sigure - Topic", "Official Audio"),
        )
        assertEquals("audioId____", AnimeExtrasLogic.parseYouTubeSearch(root, "unravel", "TK from Ling tosite sigure"))
    }

    @Test fun ytSearch_judulJepangDalamKurung_cocokLewatVarianKatakana() {
        val root = ytSearch(
            ytVideo("lyricId____", "Ember Torch - SUMIKA (Lirik Lagu)", "3:28", "Kawai Lyrics"),
            ytVideo("otherId____", "エンバートーチ / sumika", "3:31", "Some Channel"),
            ytVideo("officialMv_", "sumika / エンバートーチ【Music Video】", "3:55", "sumika official"),
        )
        assertEquals("officialMv_", AnimeExtrasLogic.parseYouTubeSearch(root, "Ember Torch (エンバートーチ)", "sumika"))
    }

    // hasil pencarian nyata untuk ED Tsuihou Sareta Cheat Fuyo Majutsushi (dipendekkan)
    @Test fun ytSearch_laguKarakter_pilihVersiPengisiSuaranya() {
        val cv = "Lily Flambert (CV: Lynn)"
        assertEquals(listOf("Lynn"), AnimeExtrasLogic.voiceNames(cv)); assertEquals("Lynn", AnimeExtrasLogic.performer(cv)); assertEquals("sumika", AnimeExtrasLogic.performer(" sumika "))
        assertEquals(listOf("Foo Bar", "Baz"), AnimeExtrasLogic.voiceNames("A (CV：Foo Bar), B (CV: Baz)"))
        assertEquals(listOf("Role-Playing Life Lynn", "ロールプレイングライフ Lynn"), AnimeExtrasLogic.youTubeQueries("Role-Playing Life (ロールプレイングライフ)", cv))
        val luov = ytVideo("luovMv_____", "Luov「ロールプレイングライフ」Music Video", "3:42", "Luov")
        val violin = ytVideo("violin_____", "The Laid-Off Cheat-Granting Mage ED | “Role-Playing Life” | English Vocal+Violin Arrange", "3:16", "SAKURA Anime Violin")
        val lynn = ytVideo("lynnTv_____", "【Lynn】Role-Playing Life / ロールプレイングライフ | Tsuihou sareta Cheat Fuyo Majutsushi ED (Ep 11)", "1:31", "Anigame")
        for (t in listOf("Role-Playing Life", "Role-Playing Life (ロールプレイングライフ)")) {
            assertEquals("lynnTv_____", AnimeExtrasLogic.parseYouTubeSearch(ytSearch(violin, luov, lynn), t, cv))
            assertNull(AnimeExtrasLogic.parseYouTubeSearch(ytSearch(violin, luov), t, cv))          // lebih baik kosong daripada penyanyi lain
        }
    }

    @Test fun ytSearch_urutanCalon_buatanAiDanPotonganTvDiBelakang() {
        val r = AnimeExtrasLogic.rankYouTubeSearch(ytSearch(
            ytVideo("aiAlice____", "Tendou Alice (BA AI) - Role-Playing Life/ロールプレイングライフ) (By Luov)", "3:33", "Airako"),
            ytVideo("aniOne_____", "”Role-Playing Life”- Luov |《The Laid-Off Cheat-Granting Mage》Ani-One", "1:35", "Ani-One Asia"),
            ytVideo("lirik", "Ending Full Roleplaying Life by Luov (Lyrics)", "3:32", "Noyami Music"),
            ytVideo("mv123456___", "Luov「ロールプレイングライフ」Music Video", "3:42", "Luov"),
        ), "Role-Playing Life (ロールプレイングライフ)", "Luov")
        assertEquals(listOf("mv123456___", "aniOne_____"), r.map { it.id }.filter { it != "lirik" })          // "lirik" (5 huruf) bukan id video yang sah
    }

    /** Id-nya ditulis ke skrip halaman pemutar YouTube: apa pun selain 11 huruf id tidak boleh lolos. */
    @Test fun ytSearch_idYangBentuknyaLain_dibuang() {
        fun pick(id: String) = AnimeExtrasLogic.parseYouTubeSearch(ytSearch(ytVideo(id, "unravel", "4:04", "TK from Ling tosite sigure - Topic")), "unravel", "TK from Ling tosite sigure")
        assertEquals("a-B_3456789", pick("a-B_3456789"))
        for (bad in listOf("", "audioId", "a-B_34567890", "abc'});x()//", "abcdefghij'", "abcdefghij<", "abcdefghij ", "abcdefghij\\n", "abcdefghijé")) assertNull(pick(bad), bad)
    }

    @Test fun ytAudio_ukuranBerkasDibawa_dariContentLengthAtauAlamatnya() {
        fun size(f: String) = AnimeExtrasLogic.parseYouTubeAudio(obj("""{"playabilityStatus":{"status":"OK"},"streamingData":{"adaptiveFormats":[{"mimeType":"audio/mp4","bitrate":1,$f}]}}"""))?.size
        assertEquals(3582872L, size(""""contentLength":"3582872","url":"https://example.com/a?x=1""""))
        assertEquals(77L, size(""""url":"https://example.com/a?x=1&clen=77&y=2"""")); assertEquals(0L, size(""""url":"https://example.com/a""""))
    }

    @Test fun ytSearch_salahJudulAtauLiveTanpaDurasi_null() {
        assertNull(AnimeExtrasLogic.parseYouTubeSearch(ytSearch(ytVideo("x__________", "Completely Different Song", "3:30", "Channel")), "unravel", "TK"))
        assertNull(AnimeExtrasLogic.parseYouTubeSearch(ytSearch(ytVideo("y__________", "unravel", "LIVE", "TK")), "unravel", "TK"))
        assertNull(AnimeExtrasLogic.parseYouTubeSearch(ytSearch(ytVideo("z__________", "unravel", "4:00", "Channel")), "", "TK"))
        assertNull(AnimeExtrasLogic.parseYouTubeSearch(obj("{}"), "unravel", "TK"))
    }

    @Test fun ytAudio_utamakanAudioMp4BerbitrateTertinggi() {
        val root = obj(
            """{"playabilityStatus":{"status":"OK"},"streamingData":{"adaptiveFormats":[
              {"mimeType":"audio/webm; codecs=\"opus\"","bitrate":160000,"url":"https://example.com/a.webm"},
              {"mimeType":"audio/mp4; codecs=\"mp4a.40.5\"","bitrate":50000,"url":"https://example.com/a139.m4a"},
              {"mimeType":"audio/mp4; codecs=\"mp4a.40.2\"","bitrate":130000,"url":"https://example.com/a140.m4a"},
              {"mimeType":"video/mp4; codecs=\"avc1\"","bitrate":2000000,"url":"https://example.com/v.mp4"}
            ]}}"""
        )
        assertEquals("https://example.com/a140.m4a", AnimeExtrasLogic.parseYouTubeAudio(root)?.url)
        assertEquals(false, AnimeExtrasLogic.parseYouTubeAudio(root)?.isHls)
    }

    @Test fun ytAudio_cadanganWebm_dan_nullBilaTakAdaUrlLangsung() {
        val webmOnly = obj(
            """{"playabilityStatus":{"status":"OK"},"streamingData":{"adaptiveFormats":[
              {"mimeType":"audio/webm; codecs=\"opus\"","bitrate":120000,"url":"https://example.com/w.webm"},
              {"mimeType":"audio/mp4; codecs=\"mp4a.40.2\"","bitrate":130000}
            ]}}"""
        )
        assertEquals("https://example.com/w.webm", AnimeExtrasLogic.parseYouTubeAudio(webmOnly)?.url)
        val cipherOnly = obj("""{"playabilityStatus":{"status":"OK"},"streamingData":{"adaptiveFormats":[{"mimeType":"audio/mp4","bitrate":130000,"signatureCipher":"s=abc"}]}}""")
        assertNull(AnimeExtrasLogic.parseYouTubeAudio(cipherOnly))
        assertNull(AnimeExtrasLogic.parseYouTubeAudio(obj("""{"playabilityStatus":{"status":"LOGIN_REQUIRED"}}""")))
        // status bukan OK harus ditolak walau streamingData berisi URL
        val blocked = obj("""{"playabilityStatus":{"status":"UNPLAYABLE"},"streamingData":{"adaptiveFormats":[{"mimeType":"audio/mp4","bitrate":130000,"url":"https://example.com/a.m4a"}]}}""")
        assertNull(AnimeExtrasLogic.parseYouTubeAudio(blocked))
    }

    @Test fun ytAudio_hlsManifestDidukungDanDidahulukanUntukIos() {
        val root = obj(
            """{"playabilityStatus":{"status":"OK"},"streamingData":{
              "hlsManifestUrl":"https://example.com/hls.m3u8",
              "adaptiveFormats":[
                {"mimeType":"audio/webm; codecs=\"opus\"","bitrate":160000,"url":"https://example.com/a.webm"},
                {"mimeType":"audio/mp4; codecs=\"mp4a.40.2\"","bitrate":130000,"url":"https://example.com/a140.m4a"}
              ]}}"""
        )
        // default: direct dulu, HLS terakhir
        assertEquals(listOf("https://example.com/a140.m4a", "https://example.com/a.webm", "https://example.com/hls.m3u8"),
            AnimeExtrasLogic.parseYouTubeAudios(root).map { it.url })
        // IOS: HLS dulu
        val top = AnimeExtrasLogic.parseYouTubeAudio(root, preferHls = true)
        assertEquals("https://example.com/hls.m3u8", top?.url)
        assertEquals(true, top?.isHls)
        assertEquals(listOf("https://example.com/hls.m3u8", "https://example.com/a140.m4a", "https://example.com/a.webm"),
            AnimeExtrasLogic.parseYouTubeAudios(root, preferHls = true).map { it.url })
        // hanya HLS tanpa adaptiveFormats
        val hlsOnly = obj("""{"playabilityStatus":{"status":"OK"},"streamingData":{"hlsManifestUrl":"https://example.com/only.m3u8"}}""")
        val m = AnimeExtrasLogic.parseYouTubeAudio(hlsOnly)
        assertEquals("https://example.com/only.m3u8", m?.url)
        assertEquals(true, m?.isHls)
    }

    @Test fun youTubeVisitorData_diambilDariResponseContext() {
        assertEquals("Cgs123%3D%3D", AnimeExtrasLogic.youTubeVisitorData(obj("""{"responseContext":{"visitorData":"Cgs123%3D%3D"}}""")))
        assertNull(AnimeExtrasLogic.youTubeVisitorData(obj("""{"responseContext":{}}""")))
        assertNull(AnimeExtrasLogic.youTubeVisitorData(obj("{}")))
    }

    @Test fun about_studioMusimAsalDanJudulLain() {
        val a = AnimeExtrasLogic.parseAbout(obj("""{"data":{"Media":{"title":{"romaji":"Sousou no Frieren","english":"Frieren","native":"葬送のフリーレン"},"season":"FALL","seasonYear":2023,"source":"MANGA","duration":24,"studios":{"nodes":[{"name":"MADHOUSE"}]}}}}"""))!!
        assertEquals(listOf("MADHOUSE"), a.studios); assertEquals("Musim Gugur 2023", a.season); assertEquals("Manga", a.source); assertEquals(24, a.minutes); assertEquals(3, a.titles.size)
        // yang belum diketahui kosong, bukan galat
        val b = AnimeExtrasLogic.parseAbout(obj("""{"data":{"Media":{"title":{"romaji":"X","english":"x","native":null},"season":null,"seasonYear":2027,"source":null,"duration":null,"studios":{"nodes":[]}}}}"""))!!
        assertEquals(AnimeAbout(emptyList(), "2027", "", 0, listOf("X")), b)
        assertNull(AnimeExtrasLogic.parseAbout(obj("""{"data":{"Media":null}}""")))
    }
}
