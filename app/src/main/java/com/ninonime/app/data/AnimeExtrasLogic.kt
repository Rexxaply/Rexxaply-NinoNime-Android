package com.ninonime.app.data

import com.ninonime.app.data.source.TitleNorm
import kotlinx.serialization.json.JsonArray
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

/** Satu relasi anime (tab SEASON): [relation] = "Sequel", "Prequel", "Parent story", dst; [id] = id AniList. */
data class RelatedAnime(val relation: String, val id: Int, val title: String)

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
            rt to RelatedAnime(relationLabel(rt), id, titleOf(n))
        }.distinctBy { it.second.id }.sortedBy { relationRank(it.first) }.map { it.second }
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
}
