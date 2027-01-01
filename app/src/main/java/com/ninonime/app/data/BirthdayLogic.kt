package com.ninonime.app.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/** Karakter yang berulang tahun. [shows] = semua judul tiap animenya, yang paling terkenal di depan; [date] = bulan to tanggal menurut AniList. */
data class BirthdayChar(val id: Int, val name: String, val image: String, val fans: Int, val shows: List<List<String>>, val date: Pair<Int, Int>? = null)

/** Yang ditampilkan: [show] = judul animenya, [watched] = id anime di riwayat yang cocok; null = bukan dari tontonannya. */
data class BirthdayPick(val char: BirthdayChar, val show: String, val watched: Int?)

/** Membaca jawaban AniList dan mengurutkan karakternya (murni, uji `BirthdayLogicTest`). */
object BirthdayLogic {
    const val QUERY = "query{Page(perPage:50){characters(isBirthday:true,sort:[FAVOURITES_DESC]){id name{full} image{large} favourites dateOfBirth{month day} " +
        "media(type:ANIME,sort:[POPULARITY_DESC],perPage:6){nodes{isAdult title{romaji english} synonyms}}}}}"
    /** Karakter di luar tontonan hanya tampil bila memang dikenal orang. */
    const val FAMOUS = 200
    const val MOST = 12

    private fun JsonObject.o(k: String) = this[k] as? JsonObject
    private fun JsonObject.a(k: String) = (this[k] as? JsonArray).orEmpty()
    private fun JsonObject.s(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()

    fun parse(root: JsonObject): List<BirthdayChar> = root.o("data")?.o("Page")?.a("characters").orEmpty().mapNotNull { e ->
        val c = e as? JsonObject ?: return@mapNotNull null
        val shows = c.o("media")?.a("nodes").orEmpty().mapNotNull { it as? JsonObject }.filter { (it["isAdult"] as? JsonPrimitive)?.booleanOrNull != true }.map { m ->
            val t = m.o("title")
            (listOf(t?.s("romaji").orEmpty(), t?.s("english").orEmpty()) + m.a("synonyms").mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.filter(::latin).take(5)).filter { it.isNotBlank() }.distinct()
        }.filter { it.isNotEmpty() }
        val id = (c["id"] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null
        val name = c.o("name")?.s("full").orEmpty(); val image = c.o("image")?.s("large").orEmpty()
        // gambar "default.jpg" = AniList belum punya fotonya
        if (name.isEmpty() || !image.startsWith("https://") || image.endsWith("default.jpg") || shows.isEmpty()) null
        else BirthdayChar(id, name, image, (c["favourites"] as? JsonPrimitive)?.intOrNull ?: 0, shows, c.o("dateOfBirth")?.let { d -> ((d["month"] as? JsonPrimitive)?.intOrNull ?: 0) to ((d["day"] as? JsonPrimitive)?.intOrNull ?: 0) }?.takeIf { it.first in 1..12 && it.second > 0 })
    }

    /** Judul dalam aksara lain tidak pernah cocok dengan judul di riwayat, jadi tidak perlu disimpan. */
    private fun latin(t: String) = t.any { it.isLetter() } && t.all { it.code < 0x250 || !it.isLetter() }

    /** Tanggal milik [all], dari yang paling banyak disebut. */
    fun dateOf(all: List<BirthdayChar>): Pair<Int, Int>? = all.mapNotNull { it.date }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key

    fun encode(all: List<BirthdayChar>): String = buildJsonArray {
        for (c in all) add(buildJsonArray {
            add(JsonPrimitive(c.id)); add(JsonPrimitive(c.name)); add(JsonPrimitive(c.image)); add(JsonPrimitive(c.fans)); add(JsonPrimitive(c.date?.first ?: 0)); add(JsonPrimitive(c.date?.second ?: 0))
            add(JsonArray(c.shows.map { s -> JsonArray(s.map { JsonPrimitive(it) }) }))
        })
    }.toString()

    fun decode(j: JsonArray): List<BirthdayChar> = j.mapNotNull { it as? JsonArray }.filter { it.size == 7 }.mapNotNull { r ->
        fun t(i: Int) = (r[i] as? JsonPrimitive)?.contentOrNull.orEmpty()
        fun n(i: Int) = (r[i] as? JsonPrimitive)?.intOrNull ?: 0
        val shows = (r[6] as? JsonArray).orEmpty().mapNotNull { s -> (s as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }?.ifEmpty { null } }
        if (n(0) == 0 || shows.isEmpty()) null else BirthdayChar(n(0), t(1), t(2), n(3), shows, (n(4) to n(5)).takeIf { it.first > 0 && it.second > 0 })
    }

    /** [mine] = kunci judul dari riwayat tontonan ke id animenya; [key] = pembuat kuncinya. Yang dari tontonan sendiri di depan, lalu yang paling disukai. */
    fun line(all: List<BirthdayChar>, mine: Map<String, Int>, key: (String) -> String): List<BirthdayPick> {
        fun own(c: BirthdayChar): BirthdayPick? = c.shows.firstNotNullOfOrNull { names -> names.firstNotNullOfOrNull { mine[key(it)] }?.let { BirthdayPick(c, names.first(), it) } }
        return all.sortedByDescending { it.fans }.mapNotNull { c -> own(c) ?: if (c.fans >= FAMOUS) BirthdayPick(c, c.shows.first().first(), null) else null }.sortedBy { it.watched == null }.take(MOST)
    }
}
