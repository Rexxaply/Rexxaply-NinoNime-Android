package com.ninonime.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/** Bubble chat gratis yang sudah terbuka dan kemajuannya (`supabase/nn-bubble.sql`). Yang memutuskan terbuka atau tidak adalah server. */
object Bubbles {
    private var stats by mutableStateOf<Map<String, Int>>(emptyMap())
    private var open by mutableStateOf<Set<Int>>(emptySet())
    /** false = kemajuannya belum pernah berhasil dimuat. */
    var ready by mutableStateOf(false); private set

    fun have(f: BubbleFeat): Int = (stats[f.kind.key] ?: 0).coerceAtMost(f.goal)
    fun isOpen(f: BubbleFeat): Boolean = f.index in open || Account.profile?.role == "developer"

    internal fun put(stats: Map<String, Int>, open: Set<Int>) { this.stats = stats; this.open = open; ready = true }

    /** Kembaliannya bubble yang baru saja terbuka sejak terakhir dimuat. */
    suspend fun load(): List<BubbleFeat> = try {
        val o = Supa.rpc("nn_bubble_feats") as? JsonObject
        if (o?.bool("ok") != true) emptyList() else {
            val now = (o["open"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.intOrNull }.toSet()
            val fresh = if (ready) now - open else emptySet()
            put((o["stats"] as? JsonObject).orEmpty().mapNotNull { (k, v) -> (v as? JsonPrimitive)?.content?.toDoubleOrNull()?.let { k to it.toInt() } }.toMap(), now)
            fresh.mapNotNull(BubbleFeat::of)
        }
    } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() }
}
