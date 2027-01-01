package com.ninonime.app.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/** Anime yang memuat seorang karakter atau diisi suaranya. [part] = "Karakter utama" dan seterusnya, [roles] = karakter yang disuarakan di anime itu. */
data class PersonShow(val show: Adaptation, val cover: String, val banner: String, val year: Int, val eps: Int, val part: String, val roles: List<CastPerson>) {
    val meta: String get() = listOf(AnimeExtrasLogic.formatLabel(show.format), if (year > 0) "$year" else "", if (eps > 0 && !show.movie) "$eps eps" else "").filter { it.isNotEmpty() }.joinToString(" · ")
}

/** Halaman satu karakter atau satu pengisi suara. [born] = bulan to tanggal lahirnya, [voices] hanya milik karakter, [next] = masih ada anime berikutnya. */
data class PersonPage(
    val id: Int, val name: String, val native: String, val alias: String, val image: String, val fans: Int, val born: Pair<Int, Int>?,
    val facts: List<Pair<String, String>>, val about: String, val voices: List<VoiceActor>, val shows: List<PersonShow>, val next: Boolean,
) {
    val banner: String get() = shows.firstOrNull { it.banner.isNotEmpty() }?.banner.orEmpty()
}

/** Membaca karakter dan pengisi suara dari AniList (murni, uji `PeopleLogicTest`). */
object PeopleLogic {
    private const val SHOW = "node{id type format status isAdult countryOfOrigin seasonYear startDate{year} episodes bannerImage coverImage{large} title{romaji english native} synonyms}"
    private const val WHO = "id name{full native alternative} image{large} description(asHtml:false) gender age bloodType dateOfBirth{year month day} favourites"
    const val CHARACTER = "query(\$id:Int,\$p:Int){x:Character(id:\$id){$WHO media(type:ANIME,sort:[POPULARITY_DESC],page:\$p,perPage:25){pageInfo{hasNextPage} " +
        "edges{characterRole voiceActors{id name{full native} languageV2 image{large}} $SHOW}}}}"
    const val VOICE = "query(\$id:Int,\$p:Int){x:Staff(id:\$id){$WHO homeTown yearsActive dateOfDeath{year month day} media:characterMedia(sort:[POPULARITY_DESC],page:\$p,perPage:25){pageInfo{hasNextPage} " +
        "edges{characterRole characters{id name{full native} image{large}} $SHOW}}}}"

    private fun JsonObject.o(k: String) = this[k] as? JsonObject
    private fun JsonObject.a(k: String) = (this[k] as? JsonArray).orEmpty()
    private fun JsonObject.s(k: String) = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull?.trim().orEmpty()
    private fun JsonObject.i(k: String) = (this[k] as? JsonPrimitive)?.intOrNull ?: 0
    private fun JsonObject.texts(k: String) = a(k).mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim() }.filter { it.isNotEmpty() }
    private fun pic(u: String?) = u?.takeIf { it.startsWith("https://") && !it.endsWith("default.jpg") }.orEmpty()

    private val MONTHS = listOf("Januari", "Februari", "Maret", "April", "Mei", "Juni", "Juli", "Agustus", "September", "Oktober", "November", "Desember")
    private val PARTS = mapOf("MAIN" to "Karakter utama", "SUPPORTING" to "Karakter pendukung", "BACKGROUND" to "Figuran")
    private val LANGS = mapOf("Japanese" to "Jepang", "English" to "Inggris", "Korean" to "Korea", "Chinese" to "Mandarin", "Spanish" to "Spanyol", "Portuguese" to "Portugis", "French" to "Prancis", "German" to "Jerman", "Italian" to "Italia", "Hebrew" to "Ibrani", "Hungarian" to "Hungaria", "Arabic" to "Arab")
    fun language(l: String): String = LANGS[l] ?: l

    /** "1 Januari 2003"; tahun 0 = tanpa tahun, kosong bila bulannya tidak diketahui. */
    fun date(year: Int, month: Int, day: Int): String =
        if (month !in 1..12) (if (year > 0) "$year" else "") else listOf(if (day > 0) "$day" else "", MONTHS[month - 1], if (year > 0) "$year" else "").filter { it.isNotEmpty() }.joinToString(" ")

    private fun human(o: JsonObject): CastPerson? {
        val n = o.o("name"); val name = n?.s("full").orEmpty().ifEmpty { n?.s("native").orEmpty() }
        return if (o.i("id") == 0 || name.isEmpty()) null else CastPerson(o.i("id"), name, pic(o.o("image")?.s("large")))
    }

    /** null = orangnya tidak ada di AniList. */
    fun parse(root: JsonObject): PersonPage? {
        val x = root.o("data")?.o("x") ?: return null
        val me = human(x) ?: return null
        val edges = x.o("media")?.a("edges").orEmpty().mapNotNull { it as? JsonObject }
        val voices = edges.flatMap { it.a("voiceActors") }.mapNotNull { v -> (v as? JsonObject)?.let { o -> human(o)?.let { VoiceActor(it, o.s("languageV2")) } } }.distinctBy { it.person.id }
            .sortedBy { v -> LANGS.keys.indexOf(v.language).let { if (it < 0) LANGS.size else it } }
        val b = x.o("dateOfBirth"); val dead = x.o("dateOfDeath"); val years = x.a("yearsActive").mapNotNull { (it as? JsonPrimitive)?.intOrNull }
        val (size, about) = about(x.s("description"))
        val age = x.s("age").let { a -> if (a.isNotEmpty() && a.all { it.isDigit() || it in "-–+? " }) "$a tahun" else a }
        val facts = listOf(
            "Tanggal lahir" to date(b?.i("year") ?: 0, b?.i("month") ?: 0, b?.i("day") ?: 0), "Umur" to if (dead != null && dead.i("year") > 0) "" else age,
            "Jenis kelamin" to when (val g = x.s("gender")) { "Female" -> "Perempuan"; "Male" -> "Laki-laki"; "Non-binary" -> "Nonbiner"; else -> g },
            "Golongan darah" to x.s("bloodType"), "Tinggi badan" to size["Height"].orEmpty(), "Berat badan" to size["Weight"].orEmpty(),
            "Asal" to x.s("homeTown"), "Tahun aktif" to when (years.size) { 0 -> ""; 1 -> "Sejak ${years[0]}"; else -> "${years[0]} sampai ${years[1]}" },
            "Meninggal" to (dead?.let { date(it.i("year"), it.i("month"), it.i("day")) }.orEmpty()),
        ).filter { it.second.isNotEmpty() }
        return PersonPage(
            me.id, me.name, x.o("name")?.s("native").orEmpty().takeIf { it != me.name }.orEmpty(), x.o("name")?.texts("alternative").orEmpty().take(4).joinToString(", "), me.image, x.i("favourites"),
            b?.let { it.i("month") to it.i("day") }?.takeIf { it.first > 0 && it.second > 0 }, facts, about, voices, shows(edges), (x.o("media")?.o("pageInfo")?.s("hasNextPage")) == "true",
        )
    }

    /** Anime yang sama bisa muncul beberapa kali (satu pengisi suara, dua karakter); perannya digabung di satu baris. */
    private fun shows(edges: List<JsonObject>): List<PersonShow> = merge(edges.mapNotNull { e ->
        val n = e.o("node") ?: return@mapNotNull null
        val t = n.o("title"); val names = listOf(t?.s("romaji").orEmpty(), t?.s("english").orEmpty()).filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.ifEmpty { listOf(t?.s("native").orEmpty()).filter { it.isNotEmpty() } }
        if (n.i("id") == 0 || names.isEmpty() || n.s("type") != "ANIME" || n.s("isAdult") == "true") return@mapNotNull null
        val year = n.i("seasonYear").takeIf { it > 0 } ?: n.o("startDate")?.i("year") ?: 0
        val show = Adaptation(n.i("id"), names, (listOf(t?.s("native").orEmpty()) + n.texts("synonyms")).filter { it.isNotEmpty() }.take(6), n.s("format"), n.s("status"), year * 10_000, n.s("countryOfOrigin") == "CN")
        PersonShow(show, pic(n.o("coverImage")?.s("large")), pic(n.s("bannerImage")), year, n.i("episodes"), PARTS[e.s("characterRole")].orEmpty(), e.a("characters").mapNotNull { (it as? JsonObject)?.let(::human) })
    })

    fun merge(l: List<PersonShow>): List<PersonShow> = l.groupBy { it.show.id }.values.map { g -> g.first().copy(roles = g.flatMap { it.roles }.distinctBy { it.id }) }

    private val SPOILER = Regex("""~!.*?!~""", RegexOption.DOT_MATCHES_ALL)
    private val IMAGE = Regex("""!?\[[^\]]*]\([^)]*\.(?:jpe?g|png|gif|webp)[^)]*\)|(?:img|youtube|webm)\d*%?\([^)]*\)""", RegexOption.IGNORE_CASE)
    private val LINK = Regex("""\[([^\]]*)]\((?:[^()]|\([^()]*\))*\)""")
    private val TAG = Regex("""<[^>\n]{1,200}>""")
    private val FIELD = Regex("""^\s*(?:__|\*\*)\s*([^_*:\n]{2,40}?)\s*:?\s*(?:__|\*\*)\s*:?\s*(.*)$""")
    private val BLANKS = Regex("""\n{3,}""")

    /**
     * Keterangan AniList menjadi tulisan biasa. Bocoran cerita (`~!…!~`) dibuang, begitu juga baris yang isinya tautan saja.
     * Tinggi dan berat badan ("__Height:__ 184 cm") dipindah ke biodata.
     */
    fun about(raw: String): Pair<Map<String, String>, String> {
        val size = HashMap<String, String>(); val out = ArrayList<String>()
        for (line in SPOILER.replace(raw.replace("\r", ""), "").replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n").split('\n')) {
            val onlyLinks = LINK.containsMatchIn(line) && LINK.replace(line, "").all { it.isWhitespace() || it in "|,·•/-" } && !line.trimStart().startsWith("•")
            if (onlyLinks) continue
            var t = TAG.replace(LINK.replace(IMAGE.replace(line, ""), "$1"), "")
            val f = FIELD.matchEntire(t)
            if (f != null) {
                val key = f.groupValues[1].trim(); val value = plain(f.groupValues[2])
                val kind = listOf("Height", "Weight").firstOrNull { key.equals(it, true) }
                if (kind != null) { if (value.isNotEmpty()) size.putIfAbsent(kind, value.take(40)); continue }
                t = if (value.isEmpty()) "$key:" else "$key: $value"
            }
            out += plain(t)
        }
        // judul kecil yang isinya sudah dibuang ikut hilang
        val kept = out.filterIndexed { i, s -> !(s.endsWith(":") && out.getOrNull(i + 1).isNullOrBlank()) }
        return size to BLANKS.replace(kept.joinToString("\n"), "\n\n").trim()
    }

    private fun plain(s: String) = s.replace("__", "").replace("**", "").replace("~~~", "").replace("&amp;", "&").replace("&quot;", "\"").replace("&#039;", "'").trim()
}
