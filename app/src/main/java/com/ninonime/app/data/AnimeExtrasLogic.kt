package com.ninonime.app.data

import com.ninonime.app.data.source.TitleNorm
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/**
 * Logika MURNI tab Detail (dites di jvm-tests; tanpa API Android/Compose): pencocokan judul → AniList, pembaca JSON AniList GraphQL
 * (karakter, staff, relasi, sampul) dan AnimeThemes. Pengambilan data (jaringan, cache) ada di [AnimeExtras].
 * Semua pembaca null-safe: field opsional yang kosong/null tidak pernah melempar galat.
 */

/** Orang (seiyuu atau staf) dengan foto portrait dari AniList. */
data class CastPerson(val id: Int, val name: String, val image: String)

data class VoiceActor(val person: CastPerson, val language: String)

data class CastCharacter(val id: Int, val name: String, val image: String, val main: Boolean, val voices: List<VoiceActor>)

data class StaffMember(val person: CastPerson, val positions: List<String>)

enum class ThemeKind { OP, ED }

/** Satu lagu pembuka/penutup. [audio] kosong bila AnimeThemes tidak punya berkasnya. */
data class ThemeSong(val kind: ThemeKind, val no: Int, val title: String, val artist: String, val eps: String, val audio: String = "")

/** Satu relasi anime (tab SEASON): [relation] = "Sequel", "Prequel", "Parent story", dst; [id] = id AniList. [banner]/[cover] kosong bila tak ada. */
data class RelatedAnime(
    val relation: String, val id: Int, val title: String,
    val banner: String = "", val cover: String = "", val format: String = "", val year: Int? = null, val eps: Int? = null,
    /** id MyAnimeList (0 = tidak ada) dan judul Inggris (kosong bila sama/tak ada): dipakai membuka info anime langsung di aplikasi. */
    val malId: Int = 0, val alt: String = "",
) {
    /** Baris metadata kecil: `TV · 2020 · 12 eps` (bagian yang kosong dilewati). */
    val meta: String get() = listOfNotNull(format.takeIf { it.isNotEmpty() }, year?.toString(), eps?.takeIf { it > 0 }?.let { "$it eps" }).joinToString(" · ")
}

/** Keterangan judul dari AniList untuk kolom info. Yang tidak diketahui kosong. */
data class AnimeAbout(val studios: List<String>, val season: String, val source: String, val minutes: Int, val titles: List<String>)

/** Cover album kotak 300x300 dan cuplikan 30 detik dari iTunes Search API untuk satu lagu (salah satunya boleh kosong). */
data class ThemeMeta(val cover: String, val preview: String)

/** URL audio dari `/youtubei/v1/player` YouTube: audio langsung atau manifest HLS ([isHls] = true). */
data class YouTubeMedia(val url: String, val isHls: Boolean, val size: Long = 0)

/** Satu calon video lagu dari pencarian YouTube; makin besar [score] makin yakin. */
data class YouTubePick(val id: String, val score: Double)

/** Gambar tab COVER; [wide] = banner (lebar), selain itu poster. */
data class CoverImage(val url: String, val wide: Boolean)

/** Hasil pencocokan judul → AniList. [malId] 0 = AniList tidak punya padanan MyAnimeList. */
data class AniMatch(val anilistId: Int, val malId: Int, val title: String)

object AnimeExtrasLogic {
    // ---------------------------------------------------------------- JSON kecil
    private fun JsonObject.o(k: String): JsonObject? = this[k] as? JsonObject
    private fun JsonObject.a(k: String): JsonArray? = this[k] as? JsonArray
    private fun JsonObject.s(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull
    private fun JsonObject.i(k: String): Int? = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.intOrNull
    private fun JsonArray.objs(): List<JsonObject> = mapNotNull { it as? JsonObject }

    /** Akar `data.Media` dari respons GraphQL (null bila tidak ada). */
    fun media(root: JsonObject): JsonObject? = root.o("data")?.o("Media")

    /** Pesan galat GraphQL (`errors[0].message`) atau null bila tidak ada galat. */
    fun graphqlError(root: JsonObject): String? = root.a("errors")?.objs()?.firstOrNull()?.s("message")?.takeIf { it.isNotBlank() }

    // ---------------------------------------------------------------- pencocokan judul → AniList
    private val WORD = Regex("""[^\p{L}\p{N}]+""")
    private fun words(t: String): Set<String> = WORD.split(t.lowercase()).filter { it.isNotEmpty() }.toSet()
    private fun jaccard(a: String, b: String): Double {
        val x = words(a); val y = words(b)
        if (x.isEmpty() || y.isEmpty()) return 0.0
        return x.intersect(y).size.toDouble() / x.union(y).size
    }
    private fun seasonTag(key: String) = key.substringAfter('|', "")
    private fun namesOf(d: JsonObject): List<String> {
        val t = d.o("title")
        return listOfNotNull(t?.s("romaji"), t?.s("english"), t?.s("native")) + (d.a("synonyms")?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: emptyList())
    }

    private val QUERY_NOISE = listOf(
        Regex("""\[[^\]]*]|\((?:tv|batch|sub\s*indo|subtitle\s*indonesia)\)""", RegexOption.IGNORE_CASE),
        Regex("""\b(?:nonton|batch|sub(?:title)?\s+indo(?:nesia)?)\b""", RegexOption.IGNORE_CASE),
    )

    private val COUR = Regex("""\b(?:cour|cours|part|bagian)\s*(\d{1,2})\b|\b(\d{1,2})(?:st|nd|rd|th)\s+cour\b""", RegexOption.IGNORE_CASE)

    /**
     * Padanan penanda lanjutan: "Cour 2" / "Part 2" / "Bagian 2" dianggap sama dengan "Season 2" (di AniList/MyAnimeList judulnya bisa "Part 2" atau "2nd Season").
     * Dipakai di kedua sisi saat membandingkan, supaya "Chitose-kun wa Ramune Bin no Naka Cour 2" cocok dengan "… 2nd Season" / "… Part 2".
     */
    fun canon(title: String): String = COUR.replace(title) { "Season ${courNo(it)}" }
    private fun courNo(m: MatchResult) = m.groupValues[1].ifEmpty { m.groupValues[2] }

    private fun ordinal(n: Int) = when { n % 100 in 11..13 -> "${n}th"; n % 10 == 1 -> "${n}st"; n % 10 == 2 -> "${n}nd"; n % 10 == 3 -> "${n}rd"; else -> "${n}th" }

    /**
     * Kata kunci pencarian AniList untuk satu judul, berurutan dari yang paling mirip: judul bersih → "Cour N" jadi "Part N" → "Nth Season" →
     * nama dasar tanpa penanda (pickAniList yang memilih entri musim yang benar). Tanpa penanda lanjutan: hanya satu kata kunci.
     */
    fun queryVariants(title: String): List<String> {
        val q = cleanQuery(title)
        if (q.isEmpty()) return emptyList()
        val m = COUR.find(q) ?: return listOf(q)
        val n = courNo(m).toIntOrNull() ?: return listOf(q)
        fun rep(r: String) = q.replaceRange(m.range, r).replace(Regex("""\s+"""), " ").trim()
        return listOf(q, rep("Part $n"), rep("${ordinal(n)} Season"), rep("")).filter { it.isNotEmpty() }.distinct()
    }

    /** Judul untuk kata kunci pencarian AniList: embel-embel situs ("Sub Indo", "[BD]", "Nonton", "(Batch)") dibuang. */
    fun cleanQuery(title: String): String =
        QUERY_NOISE.fold(title) { t, r -> r.replace(t, " ") }.replace(Regex("""\s+"""), " ").trim()

    private fun titleOf(d: JsonObject): String = d.o("title")?.let { it.s("romaji") ?: it.s("english") ?: it.s("native") }.orEmpty()

    /** `Media` tunggal → [AniMatch] (null bila tak punya id). */
    fun parseMatch(m: JsonObject?): AniMatch? = m?.i("id")?.let { AniMatch(it, m.i("idMal") ?: 0, titleOf(m)) }

    /**
     * Pilih hasil `Page.media` AniList yang benar-benar judul yang sama dengan [title] (sumber Samehadaku/Kuronime): kunci [TitleNorm] persis,
     * atau kemiripan kata ≥ 0,8 dengan penanda musim yang sama ("Cour 2" = "Part 2" = "2nd Season"). Tidak yakin → null, karena karakter
     * anime yang salah lebih buruk daripada kosong. Format MUSIC dibuang.
     */
    fun pickAniList(title: String, results: JsonArray): AniMatch? {
        val title = canon(title)
        val q = TitleNorm.key(title)
        if (q.isEmpty()) return null
        val cand = results.objs().filter { it.i("id") != null && !it.s("format").equals("MUSIC", true) }
        cand.firstOrNull { d -> namesOf(d).any { TitleNorm.key(canon(it)) == q } }?.let { return parseMatch(it) }
        val best = cand.mapNotNull { d ->
            val s = namesOf(d).map(::canon).filter { seasonTag(TitleNorm.key(it)) == seasonTag(q) }.maxOfOrNull { jaccard(it, title) } ?: return@mapNotNull null
            d to s
        }.maxByOrNull { it.second }
        return best?.takeIf { it.second >= 0.8 }?.first?.let(::parseMatch)
    }

    /**
     * Cari kandidat (hasil pencarian sumber, tiap kandidat = daftar judulnya) yang benar-benar anime yang sama dengan [wants]: kunci judul
     * persis (setelah embel-embel situs dibuang & "Cour N" = "Season N"), atau kemiripan kata ≥ 0,8 dengan penanda musim yang sama.
     * Mengembalikan indeks kandidat; null bila tidak yakin (lebih baik gagal daripada membuka musim yang salah).
     */
    fun bestTitleMatch(wants: List<String>, candidates: List<List<String>>): Int? {
        val ws = wants.map { canon(cleanQuery(it)) }.filter { it.isNotEmpty() }
        val wk = ws.map { TitleNorm.key(it) }.filter { it.isNotEmpty() }.toSet()
        if (wk.isEmpty()) return null
        fun names(c: List<String>) = c.map { canon(cleanQuery(it)) }.filter { it.isNotEmpty() }
        candidates.indexOfFirst { c -> names(c).any { TitleNorm.key(it) in wk } }.takeIf { it >= 0 }?.let { return it }
        var best = -1; var bestScore = 0.0
        candidates.forEachIndexed { i, c ->
            val sc = names(c).maxOfOrNull { n -> ws.filter { w -> seasonTag(TitleNorm.key(n)) == seasonTag(TitleNorm.key(w)) }.maxOfOrNull { w -> jaccard(n, w) } ?: 0.0 } ?: 0.0
            if (sc > bestScore) { bestScore = sc; best = i }
        }
        return if (best >= 0 && bestScore >= 0.8) best else null
    }

    // ---------------------------------------------------------------- karakter
    private fun person(id: Int?, name: JsonObject?, image: JsonObject?): CastPerson? =
        id?.let { CastPerson(it, name?.s("full")?.trim().orEmpty().ifEmpty { name?.s("native").orEmpty() }, image?.s("large")?.takeIf { u -> u.startsWith("https://") && !u.contains("default.jpg") }.orEmpty()) }

    /** `Media.characters.edges` → karakter utama dulu (MAIN), lalu urutan AniList (relevansi). Hanya yang punya nama. */
    fun parseCharacters(root: JsonObject): List<CastCharacter> {
        val rows = media(root)?.o("characters")?.a("edges")?.objs() ?: return emptyList()
        return rows.mapNotNull { e ->
            val n = e.o("node") ?: return@mapNotNull null
            val c = person(n.i("id"), n.o("name"), n.o("image"))?.takeIf { it.name.isNotEmpty() } ?: return@mapNotNull null
            val voices = e.a("voiceActors")?.objs()?.mapNotNull { v ->
                person(v.i("id"), v.o("name"), v.o("image"))?.takeIf { it.name.isNotEmpty() }?.let { VoiceActor(it, v.s("languageV2").orEmpty()) }
            } ?: emptyList()
            CastCharacter(c.id, c.name, c.image, e.s("role").equals("MAIN", true), voices)
        }.distinctBy { it.id }.sortedByDescending { it.main }            // sort stabil: urutan relevansi AniList tetap dalam tiap kelompok
    }

    /** Bahasa pengisi suara yang ada, Japanese paling depan lalu menurut abjad. */
    fun languages(chars: List<CastCharacter>): List<String> =
        chars.flatMap { c -> c.voices.map { it.language } }.filter { it.isNotBlank() }.distinct()
            .sortedWith(compareBy<String> { it != "Japanese" }.thenBy { it })

    fun voiceFor(c: CastCharacter, language: String): VoiceActor? = c.voices.firstOrNull { it.language.equals(language, true) }

    // ---------------------------------------------------------------- staff
    private val POSITION_ORDER = listOf("Director", "Original Creator", "Series Composition", "Character Design", "Music", "Chief Animation Director", "Sound Director", "Producer")
    private fun positionRank(p: StaffMember): Int =
        p.positions.minOfOrNull { pos ->
            val base = pos.replace(Regex("""\s*\(.*$"""), "").trim()                 // "Director (eps 1-3)" = "Director"; "Director of Photography" bukan Director
            POSITION_ORDER.indexOfFirst { base.equals(it, true) }.let { if (it < 0) POSITION_ORDER.size else it }
        } ?: POSITION_ORDER.size

    /** `Media.staff.edges` → peran penting (Director, Music, …) lebih dulu; orang yang sama dengan beberapa peran digabung. */
    fun parseStaff(root: JsonObject): List<StaffMember> {
        val rows = media(root)?.o("staff")?.a("edges")?.objs() ?: return emptyList()
        val byId = LinkedHashMap<Int, Pair<CastPerson, MutableList<String>>>()
        for (e in rows) {
            val n = e.o("node") ?: continue
            val p = person(n.i("id"), n.o("name"), n.o("image"))?.takeIf { it.name.isNotEmpty() } ?: continue
            val role = e.s("role")?.trim().orEmpty()
            val entry = byId.getOrPut(p.id) { p to mutableListOf() }
            if (role.isNotEmpty() && role !in entry.second) entry.second += role
        }
        return byId.values.map { (p, r) -> StaffMember(p, r) }.sortedBy { positionRank(it) }
    }

    // ---------------------------------------------------------------- AnimeThemes (audio)
    /** Respons AnimeThemes `anime?filter[external_id]=…&include=animethemes.song.artists,animethemes.animethemeentries.videos.audio`. */
    fun parseAnimeThemes(root: JsonObject): List<ThemeSong> {
        val anime = root.a("anime")?.objs()?.firstOrNull() ?: return emptyList()
        return anime.a("animethemes")?.objs()?.mapNotNull { t ->
            val kind = when (t.s("type")?.uppercase()) { "OP" -> ThemeKind.OP; "ED" -> ThemeKind.ED; else -> return@mapNotNull null }
            val song = t.o("song")
            val entries = t.a("animethemeentries")?.objs() ?: emptyList()
            val audio = entries.asSequence().flatMap { it.a("videos")?.objs() ?: emptyList() }.mapNotNull { it.o("audio")?.s("link") }.firstOrNull { it.startsWith("https://") }.orEmpty()
            ThemeSong(
                kind, t.i("sequence") ?: 1, song?.s("title").orEmpty(),
                song?.a("artists")?.objs()?.mapNotNull { it.s("name") }?.joinToString(", ").orEmpty(),
                entries.firstOrNull()?.s("episodes").orEmpty().trim(), audio,
            )
        } ?: emptyList()
    }

    /** Satu rekaman AnimeThemes (versi TV, ±1:30). Lagu yang sama bisa punya beberapa, mis. dinyanyikan karakter lain di satu episode. */
    data class ThemeClip(val kind: ThemeKind, val no: Int, val titles: List<String>, val artist: String, val eps: String, val audio: String)

    /** Respons GraphQL AnimeThemes `filterAnimeByExternalSite` → semua rekamannya. Nama kolomnya diganti layanannya akhir 2026 (dulu findAnimeByExternalSite, animethemes, performances). */
    fun parseThemeClips(root: JsonObject): List<ThemeClip> {
        val anime = root.o("data")?.a("filterAnimeByExternalSite")?.objs()?.firstOrNull() ?: return emptyList()
        val count = HashMap<ThemeKind, Int>()
        return anime.a("themes")?.objs().orEmpty().flatMap { t ->
            val kind = when (t.s("type")?.uppercase()) { "OP" -> ThemeKind.OP; "ED" -> ThemeKind.ED; else -> return@flatMap emptyList() }
            val order = (count[kind] ?: 0) + 1; count[kind] = order
            val song = t.o("song")
            val titles = listOfNotNull(song?.o("title")?.s("romaji"), song?.o("title")?.s("native")).filter { it.isNotBlank() }.distinct()
            val artist = song?.a("staff")?.objs().orEmpty().filter { it.s("role")?.startsWith("perform", true) != false }.mapNotNull { p -> p.s("alias") ?: p.o("artist")?.o("name")?.s("main") }.distinct().joinToString(", ")
            t.a("entries")?.objs().orEmpty().map { e ->
                val audio = e.o("videos")?.a("nodes")?.objs().orEmpty().mapNotNull { it.o("audio")?.s("link") }.firstOrNull { it.startsWith("https://") }.orEmpty()
                ThemeClip(kind, t.i("sequence") ?: order, titles, artist, e.s("episodes").orEmpty().trim(), audio)
            }
        }
    }

    /** Daftar lagu dari [clips] saja (halaman MyAnimeList tidak terjangkau): satu baris per lagu, rekaman pertamanya. */
    fun songsOf(clips: List<ThemeClip>): List<ThemeSong> = clips.groupBy { it.kind to it.no }.map { (k, l) ->
        val c = l.first(); val t = c.titles
        ThemeSong(k.first, k.second, if (t.size > 1) "${t[0]} (${t[1]})" else t.firstOrNull().orEmpty(), c.artist, c.eps, l.firstOrNull { it.audio.isNotEmpty() }?.audio.orEmpty())
    }

    /** "eps 1-12, 15", "2-", "11" → rentang episode; kosong / tak dikenal → semua episode. */
    private fun epRanges(raw: String): List<IntRange> = Regex("""(\d+)\s*(?:([-–~])\s*(\d+)?)?""").findAll(raw).map { m ->
        val a = m.groupValues[1].toIntOrNull() ?: 0
        a..(if (m.groupValues[2].isEmpty()) a else m.groupValues[3].toIntOrNull() ?: Int.MAX_VALUE)
    }.toList().ifEmpty { listOf(0..Int.MAX_VALUE) }

    /**
     * Pasangkan audio [clips] ke daftar [songs] (MyAnimeList, tanpa audio) lewat judulnya. Lagu yang sama dengan penyanyi lain dibedakan lewat
     * episodenya: yang dipilih rekaman yang memuat episode pertama lagu itu, lalu yang cakupannya paling sempit ("11" menang dari "2-").
     */
    fun attachClips(songs: List<ThemeSong>, clips: List<ThemeClip>): List<ThemeSong> = songs.map { s ->
        if (s.audio.isNotEmpty()) return@map s
        val names = titleVariants(s.title).map { plain(it) }.filter { it.isNotEmpty() }.toSet()
        val first = epRanges(s.eps).minOf { it.first }
        fun width(c: ThemeClip) = epRanges(c.eps).sumOf { it.last.toLong() - it.first + 1 }
        val c = clips.filter { c -> c.audio.isNotEmpty() && c.titles.any { plain(it) in names } }
            .minWithOrNull(compareBy({ c -> if (epRanges(c.eps).any { first in it }) 0 else 1 }, { if (it.kind == s.kind) 0 else 1 }, { width(it) }))
        if (c == null) s else s.copy(audio = c.audio)
    }

    // ---------------------------------------------------------------- relasi musim (SEASON)
    private val RELATION_ORDER = listOf("PREQUEL", "SEQUEL", "PARENT", "SIDE_STORY", "SPIN_OFF", "ALTERNATIVE", "SUMMARY")
    private fun relationRank(r: String): Int = RELATION_ORDER.indexOf(r.uppercase()).let { if (it < 0) RELATION_ORDER.size else it }

    /** Label tampilan jenis relasi AniList (`relationType(version: 2)`). */
    fun relationLabel(r: String): String = when (r.uppercase()) {
        "PREQUEL" -> "Prequel"; "SEQUEL" -> "Sequel"; "PARENT" -> "Parent story"; "SIDE_STORY" -> "Side story"; "SPIN_OFF" -> "Spin-off"
        "ALTERNATIVE" -> "Alternative version"; "SUMMARY" -> "Summary"
        else -> r.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
    }

    /**
     * `Media.relations.edges` → hanya node bertipe ANIME (manga/novel dibuang), diurutkan PREQUEL, SEQUEL, PARENT, SIDE_STORY, SPIN_OFF,
     * ALTERNATIVE, SUMMARY, lalu relasi lain; urutan asli dijaga dalam satu relasi. Satu anime hanya tampil sekali.
     */
    fun parseRelations(root: JsonObject): List<RelatedAnime> {
        val rows = media(root)?.o("relations")?.a("edges")?.objs() ?: return emptyList()
        return rows.mapNotNull { e ->
            val n = e.o("node") ?: return@mapNotNull null
            if (!n.s("type").equals("ANIME", true)) return@mapNotNull null
            val id = n.i("id") ?: return@mapNotNull null
            val rt = e.s("relationType").orEmpty()
            val ci = n.o("coverImage")
            fun https(u: String?) = u?.takeIf { it.startsWith("https://") }.orEmpty()
            rt to RelatedAnime(
                relationLabel(rt), id, titleOf(n), https(n.s("bannerImage")), https(ci?.s("extraLarge")).ifEmpty { https(ci?.s("large")) },
                formatLabel(n.s("format").orEmpty()), n.i("seasonYear"), n.i("episodes"),
                n.i("idMal") ?: 0, n.o("title")?.s("english")?.takeIf { it.isNotBlank() && !it.equals(titleOf(n), true) }.orEmpty(),
            )
        }.distinctBy { it.second.id }.sortedBy { relationRank(it.first) }.map { it.second }
    }

    private val SEASONS = mapOf("WINTER" to "Musim Dingin", "SPRING" to "Musim Semi", "SUMMER" to "Musim Panas", "FALL" to "Musim Gugur")
    private val SOURCES = mapOf("ORIGINAL" to "Orisinal", "MANGA" to "Manga", "LIGHT_NOVEL" to "Light novel", "WEB_NOVEL" to "Web novel", "NOVEL" to "Novel", "VISUAL_NOVEL" to "Visual novel",
        "VIDEO_GAME" to "Gim", "GAME" to "Gim", "WEB_MANGA" to "Web manga", "ONE_SHOT" to "One-shot", "FOUR_KOMA_MANGA" to "Manga 4 panel", "DOUJINSHI" to "Doujinshi", "COMIC" to "Komik")

    /** `Media` → studio utama, "Musim Gugur 2026", bahan asal, menit per episode, dan semua judulnya (romaji, Inggris, asli). */
    fun parseAbout(root: JsonObject): AnimeAbout? {
        val m = media(root) ?: return null
        val year = m.i("seasonYear")?.toString().orEmpty()
        return AnimeAbout(
            m.o("studios")?.a("nodes")?.objs().orEmpty().mapNotNull { it.s("name") }.distinct(),
            listOf(SEASONS[m.s("season").orEmpty()].orEmpty(), year).filter { it.isNotEmpty() }.joinToString(" "),
            SOURCES[m.s("source").orEmpty()].orEmpty(), m.i("duration") ?: 0,
            listOf("romaji", "english", "native").mapNotNull { m.o("title")?.s(it)?.trim()?.ifEmpty { null } }.distinctBy { it.lowercase() },
        )
    }

    /** Format AniList (TV, TV_SHORT, MOVIE, OVA, ONA, SPECIAL, MUSIC) → label singkat. */
    fun formatLabel(f: String): String = when (f.uppercase()) {
        "" -> ""; "TV_SHORT" -> "TV Short"; "MOVIE" -> "Movie"; "SPECIAL" -> "Special"; "MUSIC" -> "Music"
        else -> f.uppercase()
    }

    // ---------------------------------------------------------------- galeri sampul (COVER)
    /** `Media.coverImage` + `bannerImage` + poster lokal [local] (bila beda) → daftar gambar tanpa duplikat; hanya https. */
    fun parseCovers(root: JsonObject, local: String = ""): List<CoverImage> {
        val m = media(root)
        val ci = m?.o("coverImage")
        val out = ArrayList<CoverImage>()
        fun add(u: String?, wide: Boolean) { if (u != null && u.startsWith("https://") && out.none { it.url == u }) out += CoverImage(u, wide) }
        add(ci?.s("extraLarge") ?: ci?.s("large"), false)
        add(m?.s("bannerImage"), true)
        add(local, false)
        return out
    }

    // ---------------------------------------------------------------- daftar lagu dari halaman MyAnimeList (cadangan bila AnimeThemes gagal)
    private val THEME_NO = Regex("""^#?(\d+)\s*:\s*""")
    private val THEME_EPS = Regex("""\s*\(\s*(eps?\b[^)]*)\)\s*$""", RegexOption.IGNORE_CASE)
    private val THEME_BY = Regex("""^"(.+?)"\s+by\s+(.+)$""")
    private val TD84 = Regex("""<td width="84%"[^>]*>(.*?)</td>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val TAG = Regex("""<[^>]+>""")
    private val ENTITY = Regex("""&#(\d+);""")

    private fun htmlText(h: String): String =
        ENTITY.replace(TAG.replace(h, " ")) { m -> m.groupValues[1].toIntOrNull()?.let { runCatching { String(Character.toChars(it)) }.getOrNull() } ?: "" }
            .replace("&nbsp;", " ").replace("&quot;", "\"").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
            .replace(Regex("""\s+"""), " ").trim()

    /** Satu baris tema MAL, mis. `1: "Judul (日本語)" by Artis (eps 1-12)`. Baris yang bentuknya lain tetap tampil sebagai judul. */
    fun parseThemeLine(raw: String, kind: ThemeKind, index: Int): ThemeSong {
        var s = raw.trim()
        val no = THEME_NO.find(s)?.let { m -> s = s.substring(m.range.last + 1); m.groupValues[1].toIntOrNull() } ?: (index + 1)
        val eps = THEME_EPS.find(s)?.let { m -> s = s.substring(0, m.range.first); m.groupValues[1].trim() }.orEmpty()
        val by = THEME_BY.find(s.trim())
        return if (by != null) ThemeSong(kind, no, by.groupValues[1].trim(), by.groupValues[2].trim(), eps)
        else ThemeSong(kind, no, s.trim().trim('"'), "", eps)
    }

    /**
     * Halaman `myanimelist.net/anime/{id}`: bagian "Theme Songs" ditandai `theme-songs-op` (Opening) dan `theme-songs-ed` (Ending); tiap lagu
     * satu `<td width="84%">`. Null-safe: markup tak dikenal → daftar kosong (tidak melempar). Tanpa audio (MAL hanya memberi teks).
     */
    fun parseMalThemes(html: String): List<ThemeSong> {
        val op = html.indexOf("theme-songs-op")
        val ed = html.indexOf("theme-songs-ed")
        fun section(from: Int, to: Int, kind: ThemeKind): List<ThemeSong> {
            if (from < 0) return emptyList()
            val end = if (to > from) to else html.indexOf("</table>", from).let { if (it < 0) minOf(html.length, from + 20_000) else it }
            return TD84.findAll(html.substring(from, end)).map { htmlText(it.groupValues[1]) }.filter { it.isNotBlank() }
                .mapIndexed { i, t -> parseThemeLine(t, kind, i) }.toList()
        }
        return section(op, ed, ThemeKind.OP) + section(ed, -1, ThemeKind.ED)
    }

    // ---------------------------------------------------------------- iTunes Search API (cover album + cuplikan)
    private val PAREN = Regex("""\s*[(（\[【].*?[)）\]】]""")
    private val TITLE_PAREN = Regex("""[(（\[【]([^)）\]】]+)[)）\]】]""")
    private fun plain(s: String) = WORD.replace(s.lowercase(), "")

    /** Judul untuk pencarian: tanpa tanda kutip & keterangan dalam kurung ("Judul (日本語)" → "Judul"). */
    fun songQuery(title: String): String = PAREN.replace(title.trim().trim('"'), "").trim()

    /** Judul dalam kurung bila berhuruf non-Latin (untuk pencarian toko Jepang), selain itu null. */
    fun songNative(title: String): String? =
        Regex("""[(（]([^)）]+)[)）]""").find(title)?.groupValues?.get(1)?.trim()?.takeIf { s -> s.any { it.code > 0x2E80 } }

    /**
     * Respons iTunes Search (`entity=song`) → cover 300x300 + cuplikan 30 dtk dari hasil yang JUDULNYA sama (dan artisnya mirip bila diketahui).
     * Tidak yakin → null: cover lagu yang salah lebih buruk daripada poster anime.
     */
    fun parseItunes(root: JsonObject, title: String, artist: String): ThemeMeta? {
        val want = plain(songQuery(title)).ifEmpty { return null }
        val artistWords = words(artist).filter { it.length >= 3 }.toSet()
        val hit = (root.a("results")?.objs() ?: return null).filter { d ->
            val name = plain(songQuery(d.s("trackName").orEmpty()))
            val nameOk = name.isNotEmpty() && (name == want || (minOf(name.length, want.length) >= 4 && (name.contains(want) || want.contains(name))))
            val artistOk = artistWords.isEmpty() || words(d.s("artistName").orEmpty()).any { it in artistWords }
            nameOk && artistOk
        }.minByOrNull { if (PAREN.containsMatchIn(it.s("trackName").orEmpty())) 1 else 0 }       // judul polos lebih disukai daripada "(Cover)" / "(Live)"
            ?: return null
        val cover = hit.s("artworkUrl100")?.replace("100x100bb", "300x300bb")?.takeIf { it.startsWith("https://") }.orEmpty()
        val preview = hit.s("previewUrl")?.takeIf { it.startsWith("https://") }.orEmpty()
        return if (cover.isEmpty() && preview.isEmpty()) null else ThemeMeta(cover, preview)
    }

    // ---------------------------------------------------------------- YouTube InnerTube (lagu penuh)
    private val CV = Regex("""\bCV\s*[:：.．]?\s*([^()（）\[\]]+)""", RegexOption.IGNORE_CASE)

    /** Pengisi suara di "Lily Flambert (CV: Lynn)" → ["Lynn"]; artis biasa → kosong. */
    fun voiceNames(artist: String): List<String> =
        CV.findAll(artist).flatMap { it.groupValues[1].split(',', '、', '&', '/', '・') }.map { it.trim() }.filter { it.isNotEmpty() }.distinct().toList()

    /** Nama penyanyi untuk dicari: lagu karakter dicari lewat pengisi suaranya, karena nama karakter + "(CV: …)" hampir tidak pernah ditulis orang. */
    fun performer(artist: String): String = voiceNames(artist).take(2).joinToString(" ").ifEmpty { artist.trim() }

    /**
     * Kueri pencarian berurutan; yang berikutnya hanya dipakai bila hasil sebelumnya belum meyakinkan. Lagu karakter TANPA "official audio":
     * kata itu mendorong lagu populer lain naik dan versi pengisi suaranya hilang dari hasil.
     */
    fun youTubeQueries(title: String, artist: String): List<String> {
        val who = performer(artist)
        val plain = listOf(songQuery(title), who).filter { it.isNotEmpty() }.joinToString(" ")
        val native = songNative(title)?.let { listOf(it, who).filter { x -> x.isNotEmpty() }.joinToString(" ") }
        return (if (voiceNames(artist).isEmpty()) listOf(youTubeQuery(title, artist), native ?: plain) else listOfNotNull(plain, native)).distinct()
    }

    /** Kueri pencarian lagu penuh: judul bersih (tanpa kurung Latin/Jepang) + artis + "official audio". */
    fun youTubeQuery(title: String, artist: String): String =
        listOf(songQuery(title), artist.trim(), "official audio").filter { it.isNotEmpty() }.joinToString(" ")

    /**
     * Varian judul untuk pencocokan YouTube: judul bersih tanpa kurung + isi tiap kurung (mis. "Ember Torch (エンバートーチ)"
     * → "Ember Torch" dan "エンバートーチ"), supaya judul campuran Romaji + Katakana/Kanji tetap dikenali.
     */
    private fun titleVariants(raw: String): List<String> {
        val t = raw.trim()
        if (t.isEmpty()) return emptyList()
        val out = ArrayList<String>()
        songQuery(t).lowercase().takeIf { it.isNotEmpty() }?.let { out += it }
        for (m in TITLE_PAREN.findAll(t)) {
            val v = m.groupValues[1].trim().lowercase()
            if (v.isNotEmpty() && v !in out) out += v
        }
        return out
    }

    /** Status `playabilityStatus.status` respons player InnerTube (mis. "OK", "LOGIN_REQUIRED", "UNPLAYABLE") atau null. */
    fun youTubeStatus(root: JsonObject): String? = root.o("playabilityStatus")?.s("status")

    /** `responseContext.visitorData` dari respons InnerTube (dikirim ulang ke `/player` agar tidak LOGIN_REQUIRED); null bila tak ada. */
    fun youTubeVisitorData(root: JsonObject): String? =
        root.o("responseContext")?.s("visitorData")?.takeIf { it.isNotBlank() }

    /** "4:04" / "1:02:03" → detik; null bila bukan angka waktu. */
    private fun timeSec(raw: String?): Int? {
        val t = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val parts = t.split(':')
        if (parts.size !in 1..3) return null
        val n = parts.map { it.trim().toIntOrNull() ?: return null }
        return when (n.size) {
            1 -> n[0]
            2 -> n[0] * 60 + n[1]
            else -> n[0] * 3600 + n[1] * 60 + n[2]
        }
    }

    private fun runsText(o: JsonObject?): String =
        o?.s("simpleText") ?: o?.a("runs")?.objs()?.mapNotNull { it.s("text") }?.joinToString("").orEmpty()

    /** Kumpulkan semua `videoRenderer` / `compactVideoRenderer` di pohon JSON pencarian YouTube (struktur bisa berubah-ubah). */
    private fun collectVideoRenderers(el: JsonElement, out: MutableList<JsonObject>) {
        when (el) {
            is JsonObject -> for ((k, v) in el) {
                if ((k == "videoRenderer" || k == "compactVideoRenderer") && v is JsonObject) out += v
                else collectVideoRenderers(v, out)
            }
            is JsonArray -> for (v in el) collectVideoRenderers(v, out)
            else -> Unit
        }
    }

    private fun hasPhrase(text: String, phrase: String): Boolean =
        Regex("(?:^|[^\\p{L}\\p{N}])" + Regex.escape(phrase) + "(?:$|[^\\p{L}\\p{N}])").containsMatchIn(text)

    /** Versi lain dari lagunya (bukan yang dinyanyikan artisnya) dan besarnya hukuman; tidak berlaku bila kata itu memang ada di judul/artisnya. */
    private val OTHER_VERSION = listOf(
        "live" to 4.0, "cover" to 4.0, "karaoke" to 3.0, "instrumental" to 3.0, "nightcore" to 3.0,
        "loop" to 4.0, "1 hour" to 4.0, "slowed" to 2.0, "reverb" to 2.0, "remix" to 2.0, "sped up" to 2.0,
        "violin" to 3.0, "piano" to 3.0, "guitar" to 3.0, "drum" to 3.0, "acoustic" to 3.0, "arrange" to 3.0, "arrangement" to 3.0, "music box" to 4.0,
        "tutorial" to 4.0, "reaction" to 4.0, "mashup" to 4.0, "gmv" to 2.0, "8d audio" to 2.0, "ai" to 4.0, "suno" to 4.0,
        "lyrics" to 1.0, "lyric" to 1.0, "lirik" to 1.0,
    )
    /** Sama, untuk tulisan Jepang yang tidak dipisah spasi. */
    private val OTHER_VERSION_JP = listOf("カラオケ", "ピアノ", "歌ってみた", "弾いてみた", "叩いてみた", "カバー", "オルゴール", "裏側", "できるまで")

    /** Bentuk id video YouTube. Id ini ditulis ke dalam skrip halaman pemutar (ui/player/YtFrame), jadi yang bentuknya lain dibuang. */
    private val YT_ID = Regex("[A-Za-z0-9_-]{11}")

    /** `videoId` terbaik dari [rankYouTubeSearch]; null bila tak yakin. */
    fun parseYouTubeSearch(root: JsonObject, title: String, artist: String): String? = rankYouTubeSearch(root, title, artist).firstOrNull()?.id

    /**
     * Respons pencarian YouTube (`youtubei/v1/search`) → calon video untuk [title] + [artist], yang paling yakin di depan.
     * Kandidat wajib berdurasi 1:30–7:00 (membuang live/premiere/shorts/1 jam) dan judulnya cocok, termasuk lewat varian
     * dalam kurung Jepang/Latin ("Ember Torch (エンバートーチ)" ≈ "エンバートーチ"); skor mengutamakan channel "Topic" /
     * "official audio" / artis cocok dan menghukum live/cover/instrumental/aransemen/loop/lyric. Kosong bila tak yakin.
     */
    fun rankYouTubeSearch(root: JsonObject, title: String, artist: String): List<YouTubePick> {
        val wantVars = titleVariants(title)
        val wantPlains = wantVars.map { plain(it) }.filter { it.isNotEmpty() }
        if (wantPlains.isEmpty()) return emptyList()
        val wantWordSets = wantVars.map { words(it) }.filter { it.isNotEmpty() }
        // lagu karakter: cukup salah satu nama (pengisi suara atau karakternya) yang cocok
        val voices = voiceNames(artist)
        val artistSets = (if (voices.isEmpty()) listOf(artist) else voices + artist.replace(Regex("""[(（\[].*"""), ""))
            .map { a -> words(a).filter { it.length >= 3 }.toSet() }.filter { it.isNotEmpty() }
        val wantAllLower = wantVars.joinToString(" ") + " " + artist.lowercase()
        val picks = ArrayList<YouTubePick>()
        val cands = ArrayList<JsonObject>()
        collectVideoRenderers(root, cands)
        for (v in cands) {
            val id = v.s("videoId")?.takeIf { YT_ID.matches(it) } ?: continue
            val tt = runsText(v.o("title"))
            if (tt.isBlank()) continue
            val candVars = titleVariants(tt)
            val candPlains = candVars.map { plain(it) }.filter { it.isNotEmpty() }
            if (candPlains.isEmpty()) continue
            val exact = wantPlains.any { wp -> candPlains.any { it == wp } }
            val contains = wantPlains.any { wp ->
                candPlains.any { cp -> wp.length >= 3 && cp.contains(wp) || cp.length >= 3 && cp.length * 5 >= wp.length * 3 && wp.contains(cp) }
            }
            val candWords = candVars.flatMap { words(it) }.toSet()
            val overlap = if (wantWordSets.isEmpty()) 0.0 else
                wantWordSets.maxOf { ws -> ws.count { it in candWords }.toDouble() / ws.size }
            if (!exact && !contains && overlap < 0.5) continue
            val lenRo = v.o("lengthText") ?: v.a("thumbnailOverlays")?.objs()
                ?.firstNotNullOfOrNull { it.o("thumbnailOverlayTimeStatusRenderer")?.takeIf { s -> s.s("style") != "LIVE" }?.o("text") }
            val sec = timeSec(runsText(lenRo)) ?: continue
            if (sec < 90 || sec > 420) continue
            val owner = runsText(v.o("ownerText")).ifEmpty { runsText(v.o("longBylineText")).ifEmpty { runsText(v.o("shortBylineText")) } }
            val badges = (v.a("badges")?.objs().orEmpty() + v.a("ownerBadges")?.objs().orEmpty())
                .mapNotNull { it.o("metadataBadgeRenderer")?.s("label") }.joinToString(" ")
            val signal = "$tt $owner $badges".lowercase()
            var score = if (exact) 4.0 else if (contains) 3.0 else 2.0 * overlap
            val artistHit = artistSets.any { a -> a.count { hasPhrase(signal, it) } >= maxOf(1, (a.size + 1) / 2) }
            if (artistHit) score += 2.0
            else if (voices.isNotEmpty()) score -= 2.0          // judul yang sama biasanya juga ada versi penyanyi aslinya
            if (artistHit && v.a("ownerBadges")?.objs().orEmpty().any { it.o("metadataBadgeRenderer")?.s("style") == "BADGE_STYLE_TYPE_VERIFIED_ARTIST" }) score += 1.0
            if (sec < 110) score -= 1.5                          // potongan versi TV: dipakai hanya bila tidak ada yang penuh
            if (hasPhrase(signal, "topic")) score += 2.0
            if (hasPhrase(signal, "official audio")) score += 1.5
            else if (hasPhrase(signal, "audio")) score += 0.75
            if (hasPhrase(signal, "music video") || hasPhrase(signal, "official video")) score += 0.5
            for ((w, pen) in OTHER_VERSION) if (hasPhrase(signal, w) && !wantAllLower.contains(w)) score -= pen
            if (OTHER_VERSION_JP.any { it in signal && it !in wantAllLower }) score -= 4.0
            if (score >= 2.0) picks += YouTubePick(id, score)
        }
        return picks.distinctBy { it.id }.sortedByDescending { it.score }
    }

    /**
     * Semua opsi audio dari respons `youtubei/v1/player`, berurutan sesuai preferensi:
     * [preferHls] = true (klien IOS) → `hlsManifestUrl` dulu, lalu `adaptiveFormats`;
     * selain itu → `adaptiveFormats` dulu (`audio/mp4` ber-bitrate tertinggi, lalu `audio/webm`), lalu `hlsManifestUrl`.
     * Hanya diproses bila `playabilityStatus.status == "OK"`; format tanpa `url` langsung (hanya `signatureCipher`)
     * dilewati. Daftar kosong bila tidak ada audio yang bisa diputar.
     */
    fun parseYouTubeAudios(root: JsonObject, preferHls: Boolean = false): List<YouTubeMedia> {
        if (youTubeStatus(root) != "OK") return emptyList()
        val sd = root.o("streamingData") ?: return emptyList()
        val formats = (sd.a("adaptiveFormats")?.objs() ?: emptyList()) + (sd.a("formats")?.objs() ?: emptyList())
        val audio = formats.mapNotNull { f ->
            val mime = f.s("mimeType").orEmpty()
            if (!mime.startsWith("audio/", true)) return@mapNotNull null
            val url = f.s("url")?.takeIf { it.startsWith("https://") } ?: return@mapNotNull null
            val size = f.s("contentLength")?.toLongOrNull() ?: Regex("[?&]clen=(\\d+)").find(url)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
            Triple(YouTubeMedia(url, false, size), mime.startsWith("audio/mp4", true), f.i("bitrate") ?: 0)
        }
        val mp4 = audio.filter { it.second }.maxByOrNull { it.third }?.first
        val webm = audio.filter { !it.second }.maxByOrNull { it.third }?.first
        val hls = sd.s("hlsManifestUrl")?.takeIf { it.startsWith("https://") }?.let { YouTubeMedia(it, true) }
        val direct = listOfNotNull(mp4, webm)
        return if (preferHls) listOfNotNull(hls) + direct else direct + listOfNotNull(hls)
    }

    /** Opsi audio terbaik (pertama dari [parseYouTubeAudios]). */
    fun parseYouTubeAudio(root: JsonObject, preferHls: Boolean = false): YouTubeMedia? =
        parseYouTubeAudios(root, preferHls).firstOrNull()
}
