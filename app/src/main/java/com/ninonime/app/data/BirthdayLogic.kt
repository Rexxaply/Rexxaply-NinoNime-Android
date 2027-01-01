package com.ninonime.app.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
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
            (listOf(t?.s("romaji").orEmpty(), t?.s("english").orEmpty()) + m.a("synonyms").mapNotNull { (it as? JsonPrimitive)?.contentOrNull }).filter { it.isNotBlank() }.distinct()
        }.filter { it.isNotEmpty() }
        val id = (c["id"] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null
        val name = c.o("name")?.s("full").orEmpty(); val image = c.o("image")?.s("large").orEmpty()
        // gambar "default.jpg" = AniList belum punya fotonya
        if (name.isEmpty() || !image.startsWith("https://") || image.endsWith("default.jpg") || shows.isEmpty()) null
        else BirthdayChar(id, name, image, (c["favourites"] as? JsonPrimitive)?.intOrNull ?: 0, shows, c.o("dateOfBirth")?.let { d -> ((d["month"] as? JsonPrimitive)?.intOrNull ?: 0) to ((d["day"] as? JsonPrimitive)?.intOrNull ?: 0) }?.takeIf { it.first in 1..12 && it.second > 0 })
    }

    /** [mine] = kunci judul dari riwayat tontonan ke id animenya; [key] = pembuat kuncinya. Yang dari tontonan sendiri di depan, lalu yang paling disukai. */
    fun line(all: List<BirthdayChar>, mine: Map<String, Int>, key: (String) -> String): List<BirthdayPick> {
        fun own(c: BirthdayChar): BirthdayPick? = c.shows.firstNotNullOfOrNull { names -> names.firstNotNullOfOrNull { mine[key(it)] }?.let { BirthdayPick(c, names.first(), it) } }
        return all.sortedByDescending { it.fans }.mapNotNull { c -> own(c) ?: if (c.fans >= FAMOUS) BirthdayPick(c, c.shows.first().first(), null) else null }.sortedBy { it.watched == null }.take(MOST)
    }
}
