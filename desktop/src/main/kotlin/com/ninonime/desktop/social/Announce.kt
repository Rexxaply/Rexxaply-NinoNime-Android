package com.ninonime.desktop.social

import com.ninonime.app.data.Supa
import com.ninonime.app.data.str
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull

/** Pengumuman developer yang tersemat di atas Chat Publik; bisa disembunyikan 24 jam (penandanya sama dengan di HP). */
internal class Announce(val id: Long, val title: String, val body: String) {
    fun hide() = Supa.prefs().edit().putLong("ann_hide_$id", System.currentTimeMillis() + 24L * 3600_000L).apply()

    companion object {
        suspend fun now(): Announce? = if (Supa.session == null) null else runCatching {
            val o = Supa.rpc("nn_ann_current") as? JsonObject
            val id = (o?.get("id") as? JsonPrimitive)?.longOrNull ?: 0
            if (o == null || id <= 0 || System.currentTimeMillis() < Supa.prefs().getLong("ann_hide_$id", 0L)) null else Announce(id, o.str("title").orEmpty(), o.str("body").orEmpty())
        }.getOrNull()
    }
}
