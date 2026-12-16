package com.ninonime.app.data

import com.ninonime.app.data.source.TitleNorm
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/**
 * Logika MURNI tab Karakter & Staff dan Soundtrack di halaman Detail (dites di jvm-tests; tanpa API Android/Compose):
 * pencocokan judul → mal_id, pembaca JSON Jikan (characters / staff / themes) dan AnimeThemes.
 * Pengambilan data (jaringan, cache) ada di [AnimeExtras].
 */

/** Orang (seiyuu atau staf) dengan foto portrait dari MyAnimeList. */
data class CastPerson(val id: Int, val name: String, val image: String)

data class VoiceActor(val person: CastPerson, val language: String)

data class CastCharacter(
    val id: Int, val name: String, val image: String, val main: Boolean, val favorites: Int, val voices: List<VoiceActor>,
)

data class StaffMember(val person: CastPerson, val positions: List<String>)

enum class ThemeKind { OP, ED }

/** Satu lagu pembuka/penutup. [audio] kosong bila AnimeThemes tidak punya berkasnya. */
data class ThemeSong(val kind: ThemeKind, val no: Int, val title: String, val artist: String, val eps: String, val audio: String = "")

/** Satu relasi anime (tab SEASON): [relation] = "Sequel", "Prequel", "Parent story", dst. */
data class RelatedAnime(val relation: String, val malId: Int, val title: String)

/** Hasil pencocokan judul sumber → entri MyAnimeList. */
data class MalMatch(val malId: Int, val title: String)

object AnimeExtrasLogic {
    // ---------------------------------------------------------------- JSON kecil
    private fun JsonObject.o(k: String): JsonObject? = this[k] as? JsonObject
    private fun JsonObject.a(k: String): JsonArray? = this[k] as? JsonArray
    private fun JsonObject.s(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull
    private fun JsonObject.i(k: String): Int? = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.intOrNull
    private fun JsonArray.objs(): List<JsonObject> = mapNotNull { it as? JsonObject }

    // ---------------------------------------------------------------- pencocokan judul → mal_id
    private val WORD = Regex("""[^\p{L}\p{N}]+""")
    private fun words(t: String): Set<String> = WORD.split(t.lowercase()).filter { it.isNotEmpty() }.toSet()
    private fun jaccard(a: String, b: String): Double {
        val x = words(a); val y = words(b)
        if (x.isEmpty() || y.isEmpty()) return 0.0
        return x.intersect(y).size.toDouble() / x.union(y).size
    }
    private fun seasonTag(key: String) = key.substringAfter('|', "")
    private fun namesOf(d: JsonObject): List<String> =
        listOfNotNull(d.s("title"), d.s("title_english")) + (d.a("titles")?.objs()?.mapNotNull { it.s("title") } ?: emptyList())

    private val QUERY_NOISE = listOf(
        Regex("""\[[^\]]*]|\((?:tv|batch|sub\s*indo|subtitle\s*indonesia)\)""", RegexOption.IGNORE_CASE),
        Regex("""\b(?:nonton|batch|sub(?:title)?\s+indo(?:nesia)?)\b""", RegexOption.IGNORE_CASE),
    )

    private val COUR = Regex("""\b(?:cour|part|cours|bagian)\s*(\d{1,2})\b""", RegexOption.IGNORE_CASE)

    /**
     * Padanan penanda lanjutan: "Cour 2" / "Part 2" / "Bagian 2" dianggap sama dengan "Season 2" (di MyAnimeList judulnya bisa "Part 2" atau "2nd Season").
     * Dipakai di kedua sisi saat membandingkan, supaya "Chitose-kun wa Ramune Bin no Naka Cour 2" cocok dengan "… 2nd Season" / "… Part 2".
     */
    fun canon(title: String): String = COUR.replace(title) { "Season ${it.groupValues[1]}" }

    private fun ordinal(n: Int) = when { n % 100 in 11..13 -> "${n}th"; n % 10 == 1 -> "${n}st"; n % 10 == 2 -> "${n}nd"; n % 10 == 3 -> "${n}rd"; else -> "${n}th" }

    /**
     * Kata kunci pencarian Jikan untuk satu judul, berurutan dari yang paling mirip: judul bersih → "Cour N" jadi "Part N" → "Nth Season" →
     * nama dasar tanpa penanda (pickMal yang memilih entri musim yang benar). Tanpa penanda lanjutan: hanya satu kata kunci.
     */
    fun queryVariants(title: String): List<String> {
        val q = cleanQuery(title)
        if (q.isEmpty()) return emptyList()
        val m = COUR.find(q) ?: return listOf(q)
        val n = m.groupValues[1].toIntOrNull() ?: return listOf(q)
        fun rep(r: String) = q.replaceRange(m.range, r).replace(Regex("""\s+"""), " ").trim()
        return listOf(q, rep("Part $n"), rep("${ordinal(n)} Season"), rep("")).filter { it.isNotEmpty() }.distinct()
    }

    /** Judul untuk kata kunci pencarian Jikan: embel-embel situs ("Sub Indo", "[BD]", "Nonton", "(Batch)") dibuang. */
    fun cleanQuery(title: String): String =
        QUERY_NOISE.fold(title) { t, r -> r.replace(t, " ") }.replace(Regex("""\s+"""), " ").trim()

    /**
     * Pilih hasil pencarian Jikan yang benar-benar judul yang sama dengan [title] (sumber Samehadaku/Kuronime): kunci [TitleNorm] persis,
     * atau kemiripan kata ≥ 0,8 dengan penanda musim yang sama. Tidak yakin → null, karena karakter anime yang salah lebih buruk daripada kosong.
     * [limit=1] seperti usulan awal terlalu rawan salah pilih, jadi pemanggil meminta beberapa hasil dan memilih di sini.
     */
    fun pickMal(title: String, results: JsonArray): MalMatch? {
        val title = canon(title)
        val q = TitleNorm.key(title)
        if (q.isEmpty()) return null
        val cand = results.objs().filter { it.i("mal_id") != null && it.s("type") !in setOf("Music", "CM", "PV") }
        fun hit(d: JsonObject) = MalMatch(d.i("mal_id")!!, d.s("title") ?: d.s("title_english").orEmpty())
        cand.firstOrNull { d -> namesOf(d).any { TitleNorm.key(canon(it)) == q } }?.let { return hit(it) }
        val best = cand.mapNotNull { d ->
            val s = namesOf(d).map(::canon).filter { seasonTag(TitleNorm.key(it)) == seasonTag(q) }.maxOfOrNull { jaccard(it, title) } ?: return@mapNotNull null
            d to s
        }.maxByOrNull { it.second }
        return best?.takeIf { it.second >= 0.8 }?.first?.let(::hit)
    }

    // ---------------------------------------------------------------- karakter
    private fun image(o: JsonObject?): String =
        o?.o("images")?.let { im -> im.o("webp")?.s("image_url")?.takeIf { it.isNotBlank() } ?: im.o("jpg")?.s("image_url")?.takeIf { it.isNotBlank() } }.orEmpty()
            .takeUnless { it.contains("questionmark") || it.endsWith("/icon/") }.orEmpty()

    private fun person(o: JsonObject?): CastPerson? =
        o?.let { p -> p.i("mal_id")?.let { CastPerson(it, p.s("name").orEmpty(), image(p)) } }

    /** /anime/{id}/characters → karakter utama dulu, lalu yang paling banyak difavoritkan. */
    fun parseCharacters(root: JsonObject): List<CastCharacter> {
        val rows = root.a("data")?.objs() ?: return emptyList()
        return rows.mapNotNull { r ->
            val c = person(r.o("character")) ?: return@mapNotNull null
            val voices = r.a("voice_actors")?.objs()?.mapNotNull { v -> person(v.o("person"))?.let { VoiceActor(it, v.s("language").orEmpty()) } } ?: emptyList()
            CastCharacter(c.id, c.name, c.image, r.s("role").equals("Main", true), r.i("favorites") ?: 0, voices)
        }.distinctBy { it.id }.sortedWith(compareByDescending<CastCharacter> { it.main }.thenByDescending { it.favorites })
    }

    /** Bahasa pengisi suara yang ada, Japanese paling depan lalu menurut abjad. */
    fun languages(chars: List<CastCharacter>): List<String> =
        chars.flatMap { c -> c.voices.map { it.language } }.filter { it.isNotBlank() }.distinct()
            .sortedWith(compareBy<String> { it != "Japanese" }.thenBy { it })

    fun voiceFor(c: CastCharacter, language: String): VoiceActor? = c.voices.firstOrNull { it.language.equals(language, true) }

    // ---------------------------------------------------------------- staff
    private val POSITION_ORDER = listOf("Director", "Original Creator", "Series Composition", "Character Design", "Music", "Chief Animation Director", "Sound Director", "Producer")
    private fun positionRank(p: StaffMember): Int =
        p.positions.minOfOrNull { pos -> POSITION_ORDER.indexOfFirst { pos.equals(it, true) }.let { if (it < 0) POSITION_ORDER.size else it } } ?: POSITION_ORDER.size

    /** /anime/{id}/staff → peran penting (Director, Music, …) lebih dulu, urutan lain tetap seperti dari MyAnimeList. */
    fun parseStaff(root: JsonObject): List<StaffMember> {
        val rows = root.a("data")?.objs() ?: return emptyList()
        return rows.mapNotNull { r ->
            val p = person(r.o("person")) ?: return@mapNotNull null
            StaffMember(p, r.a("positions")?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf(String::isNotEmpty) } ?: emptyList())
        }.distinctBy { it.person.id }.sortedBy { positionRank(it) }
    }

    // ---------------------------------------------------------------- soundtrack (Jikan)
    private val THEME_NO = Regex("""^#?(\d+)\s*:\s*""")
    private val THEME_EPS = Regex("""\s*\(\s*(eps?\b[^)]*)\)\s*$""", RegexOption.IGNORE_CASE)
    private val THEME_BY = Regex("""^"(.+?)"\s+by\s+(.+)$""")

    /** Satu baris tema Jikan, mis. `#2: "Judul (Romaji)" by Artis (eps 1-12)`. Baris yang bentuknya lain tetap tampil sebagai judul. */
    fun parseThemeLine(raw: String, kind: ThemeKind, index: Int): ThemeSong {
        var s = raw.trim()
        val no = THEME_NO.find(s)?.let { m -> s = s.substring(m.range.last + 1); m.groupValues[1].toIntOrNull() } ?: (index + 1)
        val eps = THEME_EPS.find(s)?.let { m -> s = s.substring(0, m.range.first); m.groupValues[1].trim() }.orEmpty()
        val by = THEME_BY.find(s.trim())
        return if (by != null) ThemeSong(kind, no, by.groupValues[1].trim(), by.groupValues[2].trim(), eps)
        else ThemeSong(kind, no, s.trim().trim('"'), "", eps)
    }

    /** /anime/{id}/themes → daftar OP lalu ED. */
    fun parseThemes(root: JsonObject): List<ThemeSong> {
        val d = root.o("data") ?: return emptyList()
        fun lines(k: String, kind: ThemeKind) = d.a(k)?.mapIndexedNotNull { i, e ->
            (e as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }?.let { parseThemeLine(it, kind, i) }
        } ?: emptyList()
        return lines("openings", ThemeKind.OP) + lines("endings", ThemeKind.ED)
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

    /**
     * Gabung daftar Jikan (utama) dengan AnimeThemes (audio): cocokkan jenis + nomor, lalu judul bila nomor tak sama.
     * Jenis yang kosong di Jikan diisi dari AnimeThemes. Hasil: OP dulu, lalu ED, urut nomor.
     */
    fun mergeThemes(jikan: List<ThemeSong>, animeThemes: List<ThemeSong>): List<ThemeSong> {
        fun key(t: String) = TitleNorm.key(t)
        val out = ArrayList<ThemeSong>()
        for (kind in ThemeKind.entries) {
            val mine = jikan.filter { it.kind == kind }
            val theirs = animeThemes.filter { it.kind == kind }
            if (mine.isEmpty()) { out += theirs; continue }
            for (j in mine) {
                // judul yang sama lebih dipercaya daripada nomor (penomoran Jikan & AnimeThemes kadang berbeda); nomor dipakai bila judulnya tak cocok
                val at = theirs.firstOrNull { key(it.title).isNotEmpty() && key(it.title) == key(j.title) }
                    ?: theirs.firstOrNull { it.no == j.no && theirs.size == mine.size }
                out += if (at == null) j else j.copy(audio = at.audio, artist = j.artist.ifEmpty { at.artist }, eps = j.eps.ifEmpty { at.eps })
            }
        }
        return out.sortedWith(compareBy<ThemeSong> { it.kind.ordinal }.thenBy { it.no })
    }

    // ---------------------------------------------------------------- relasi musim (SEASON)
    private val RELATION_ORDER = listOf("Prequel", "Sequel", "Parent story", "Side story", "Spin-off", "Alternative version", "Summary")
    private fun relationRank(r: String): Int = RELATION_ORDER.indexOfFirst { it.equals(r, true) }.let { if (it < 0) RELATION_ORDER.size else it }

    /**
     * /anime/{id}/relations → hanya entri bertipe anime (manga/novel dibuang), diurutkan Prequel, Sequel, Parent story, Side story,
     * Spin-off, Alternative version, Summary, lalu relasi lain; urutan asli dijaga dalam satu relasi. Satu judul hanya tampil sekali.
     */
    fun parseRelations(root: JsonObject): List<RelatedAnime> {
        val rows = root.a("data")?.objs() ?: return emptyList()
        return rows.flatMap { r ->
            val rel = r.s("relation").orEmpty().trim()
            r.a("entry")?.objs()?.filter { it.s("type").equals("anime", true) }?.mapNotNull { e ->
                e.i("mal_id")?.let { RelatedAnime(rel, it, e.s("name").orEmpty()) }
            } ?: emptyList()
        }.distinctBy { it.malId }.sortedBy { relationRank(it.relation) }
    }

    // ---------------------------------------------------------------- galeri sampul (COVER)
    /** /anime/{id}/pictures → URL gambar besar (webp bila ada), tanpa duplikat. */
    fun parsePictures(root: JsonObject): List<String> =
        (root.a("data")?.objs() ?: emptyList()).mapNotNull { d ->
            val w = d.o("webp"); val j = d.o("jpg")
            (w?.s("large_image_url") ?: j?.s("large_image_url") ?: w?.s("image_url") ?: j?.s("image_url"))?.takeIf { it.startsWith("https://") }
        }.distinct()
}
