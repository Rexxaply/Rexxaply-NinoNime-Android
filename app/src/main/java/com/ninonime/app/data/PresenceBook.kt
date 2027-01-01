package com.ninonime.app.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/**
 * Protokol Supabase Realtime (Phoenix, vsn 1.0.0) untuk Presence, murni tanpa Android/jaringan supaya bisa diuji di JVM.
 * Buku ini mencatat siapa yang hadir di satu channel: kunci presence (id pengguna / id perangkat tamu) → kumpulan `phx_ref` sesinya.
 * Satu kunci dihitung SATU walau punya beberapa sesi (dua perangkat / dua koneksi), jadi tidak terhitung ganda.
 */
class PresenceBook(private val joinRef: String = "1") {
    sealed interface Ev {
        data object None : Ev
        /** Server menerima join: saatnya mengirim `track`. */
        data object Joined : Ev
        /** Daftar hadir berubah; [n] = jumlah kunci yang hadir. */
        data class Count(val n: Int) : Ev
        /** Channel ditutup / ditolak server: koneksi harus diulang. */
        data object Dead : Ev
        /** Server membalas heartbeat [ref] (soket masih hidup dua arah). */
        data class Beat(val ref: Int) : Ev
    }

    /** Pengguna yang sedang mengetik (dari data presence): [key] = kunci presence, [avatar] = alamat foto (boleh kosong). */
    data class Typer(val key: String, val name: String, val avatar: String, val sid: String = "")

    private val refs = HashMap<String, MutableSet<String>>()
    private val info = HashMap<String, HashMap<String, Typer?>>()
    val count get() = refs.size

    private val came = ArrayList<Entrance>()
    /** Yang baru membuka chat sejak terakhir ditanya, selain sesi ini. */
    fun arrivals(selfSid: String): List<Entrance> = came.filter { it.sid != selfSid }.also { came.clear() }

    fun reset() { refs.clear(); info.clear(); came.clear() }

    /** Yang sedang mengetik selain diri sendiri ([self]), urut kunci supaya tetap. */
    fun typers(selfSid: String): List<Typer> =
        info.entries.sortedBy { it.key }.mapNotNull { e -> e.value.values.firstOrNull { it != null && it.sid != selfSid } }

    fun handle(text: String): Ev {
        val o = runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return Ev.None
        val event = (o["event"] as? JsonPrimitive)?.contentOrNull ?: return Ev.None
        val payload = o["payload"] as? JsonObject
        return when (event) {
            "phx_reply" -> {
                if ((o["topic"] as? JsonPrimitive)?.contentOrNull == "phoenix") Ev.Beat((o["ref"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull() ?: 0)
                else if ((o["ref"] as? JsonPrimitive)?.contentOrNull != joinRef) Ev.None
                else if ((payload?.get("status") as? JsonPrimitive)?.contentOrNull == "ok") Ev.Joined else Ev.Dead
            }
            "presence_state" -> {
                refs.clear(); info.clear()
                payload?.forEach { (k, v) -> addMetas(k, v) }
                Ev.Count(count)
            }
            "presence_diff" -> {
                (payload?.get("joins") as? JsonObject)?.forEach { (k, v) -> addMetas(k, v); greet(k, v) }
                (payload?.get("leaves") as? JsonObject)?.forEach { (k, v) -> removeMetas(k, v) }
                Ev.Count(count)
            }
            "phx_close", "phx_error" -> Ev.Dead
            else -> Ev.None
        }
    }

    private fun metaRefs(v: Any?): List<String> =
        ((v as? JsonObject)?.get("metas") as? JsonArray).orEmpty().mapNotNull { ((it as? JsonObject)?.get("phx_ref") as? JsonPrimitive)?.contentOrNull }

    // sesi tanpa phx_ref tetap dihitung hadir (diberi penanda sendiri) supaya server yang tak mengirim ref tidak membuat angka 0
    private fun addMetas(key: String, v: Any?) {
        val r = metaRefs(v).ifEmpty { listOf("-") }
        refs.getOrPut(key) { HashSet() }.addAll(r)
        val metas = (v as? JsonObject)?.get("metas") as? JsonArray
        val m = info.getOrPut(key) { HashMap() }
        if (metas.isNullOrEmpty()) m["-"] = null
        else for (x in metas) {
            val o = x as? JsonObject ?: continue
            val ref = (o["phx_ref"] as? JsonPrimitive)?.contentOrNull ?: "-"
            val typing = (o["typing"] as? JsonPrimitive)?.booleanOrNull == true
            m[ref] = if (typing) Typer(key, (o["name"] as? JsonPrimitive)?.contentOrNull.orEmpty().take(30), (o["avatar"] as? JsonPrimitive)?.contentOrNull.orEmpty(), (o["sid"] as? JsonPrimitive)?.contentOrNull.orEmpty()) else null
        }
    }

    /** Hanya dari perubahan, bukan dari daftar hadir saat baru tersambung: yang sudah lama di sana tidak "masuk" lagi. */
    private fun greet(key: String, v: Any?) {
        for (x in ((v as? JsonObject)?.get("metas") as? JsonArray).orEmpty()) {
            val o = x as? JsonObject ?: continue
            fun t(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
            if (t("enter").isNotEmpty() && came.size < 20) came += Entrance(key, t("name").take(30), t("avatar"), EnterFx.of(t("enter")), t("sid"), t("plate").takeIf(Entrance.PLATE::matches).orEmpty())
        }
    }

    private fun removeMetas(key: String, v: Any?) {
        val set = refs[key] ?: return
        val r = metaRefs(v)
        if (r.isEmpty()) { set.clear(); info[key]?.clear() } else { set.removeAll(r.toSet()); r.forEach { info[key]?.remove(it) } }
        if (set.isEmpty()) { refs.remove(key); info.remove(key) }
    }

    companion object {
        private fun msg(topic: String, event: String, payload: JsonObject, ref: String?, joinRef: String? = null) = buildJsonObject {
            put("topic", topic); put("event", event); put("payload", payload)
            if (ref != null) put("ref", ref)
            if (joinRef != null) put("join_ref", joinRef)
        }.toString()

        fun join(topic: String, key: String, token: String, ref: String) = msg(topic, "phx_join", buildJsonObject {
            put("config", buildJsonObject {
                put("broadcast", buildJsonObject { put("ack", false); put("self", false) })
                put("presence", buildJsonObject { put("key", key) })
                put("private", false)
            })
            put("access_token", token)
        }, ref, ref)

        fun track(topic: String, ref: String, onlineAt: String, typing: Boolean = false, name: String = "", avatar: String = "", sid: String = "", enter: String = "", plate: String = "") = msg(topic, "presence", buildJsonObject {
            put("type", "presence"); put("event", "track")
            put("payload", buildJsonObject {
                put("online_at", onlineAt)
                if (enter.isNotEmpty()) { put("enter", enter.take(20)); if (plate.isNotEmpty()) put("plate", plate) }
                if (typing) put("typing", true)
                if (typing || enter.isNotEmpty()) { put("sid", sid.take(40)); put("name", name.take(30)); if (avatar.length <= 300) put("avatar", avatar) }
            })
        }, ref)

        fun untrack(topic: String, ref: String) = msg(topic, "presence", buildJsonObject { put("type", "presence"); put("event", "untrack") }, ref)
        fun leave(topic: String, ref: String) = msg(topic, "phx_leave", JsonObject(emptyMap()), ref)
        fun heartbeat(ref: String) = msg("phoenix", "heartbeat", JsonObject(emptyMap()), ref)
    }
}
