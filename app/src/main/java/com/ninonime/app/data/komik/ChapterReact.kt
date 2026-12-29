package com.ninonime.app.data.komik

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/** Lima reaksi di kartu pembatas chapter. [key] = nilai `reaction_type` di server. */
enum class ChapterReact(val key: String, val label: String) {
    LIKE("like", "Like"), LOVE("love", "Love"), LAUGH("laugh", "Laugh"), SAD("sad", "Sad"), ANGRY("angry", "Angry");
    companion object { fun of(key: String?): ChapterReact? = entries.firstOrNull { it.key == key } }
}

/** Reaksi satu chapter: jumlah tiap emote dan pilihanku (paling banyak satu). */
data class ReactState(val counts: Map<ChapterReact, Int> = emptyMap(), val mine: ChapterReact? = null) {
    fun count(r: ChapterReact): Int = counts[r] ?: 0

    /** Hasil ketukan pada [r]: yang sama = batal, yang lain = pindah. Jumlah tidak pernah di bawah 0. */
    fun tap(r: ChapterReact): ReactState = with(if (mine == r) null else r)

    /** Pilihanku menjadi [to]; jumlahnya menyesuaikan. */
    fun with(to: ChapterReact?): ReactState {
        if (to == mine) return this
        val c = HashMap(counts)
        mine?.let { c[it] = ((c[it] ?: 0) - 1).coerceAtLeast(0) }
        to?.let { c[it] = (c[it] ?: 0) + 1 }
        return ReactState(c, to)
    }
}

/** Jawaban nn_chapter_social / nn_chapter_react. */
data class ChapterSocialInfo(val react: ReactState, val comments: Int) {
    companion object {
        fun parse(o: JsonObject?): ChapterSocialInfo? {
            val r = o?.get("reactions") as? JsonObject ?: return null
            val counts = ChapterReact.entries.associateWith { ((r[it.key] as? JsonPrimitive)?.intOrNull ?: 0).coerceAtLeast(0) }.filterValues { it > 0 }
            val mine = ChapterReact.of((o["mine"] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull)
            return ChapterSocialInfo(ReactState(counts, mine), ((o["comments"] as? JsonPrimitive)?.intOrNull ?: 0).coerceAtLeast(0))
        }
    }
}

/** 1234 → "1,2 rb". */
fun shortCount(n: Int): String = if (n < 1000) "$n" else if (n < 1_000_000) "${n / 1000}${(n % 1000 / 100).let { if (it > 0) ",$it" else "" }} rb" else "${n / 1_000_000} jt"
