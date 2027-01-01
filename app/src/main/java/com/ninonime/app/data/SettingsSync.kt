package com.ninonime.app.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Aturan sinkron pengaturan antar perangkat (HP dan NinoNime Desktop). Murni Kotlin supaya bisa diuji di JVM; penyimpanan dan jaringannya di [SettingsSync].
 *
 * Tiap perangkat mengingat nilai yang terakhir disepakati dengan akun ([merge] base). Yang berubah sejak itu dikirim, yang tidak berubah mengikuti akun.
 * Yang melekat pada perangkatnya tidak ikut: ukuran jendela, volume PC, letak bilah navigasi tablet, lokasi unduhan, dan izin.
 */
object SettingsRules {
    enum class Kind { TEXT, FLAG, NUMBER }
    class Key(val name: String, val kind: Kind, val ok: (String) -> Boolean)

    private fun text(name: String, vararg allowed: String) = Key(name, Kind.TEXT) { it in allowed }
    private fun flag(name: String) = Key(name, Kind.FLAG) { it == "true" || it == "false" }
    private val SHORT = Regex("[^\\p{Cntrl}]{0,80}")

    val KEYS: Map<String, Key> = listOf(
        // pemutar
        Key("player_speed", Kind.NUMBER) { v -> v.toFloatOrNull()?.let { it in .25f..4f } == true },
        flag("player_autonext"), flag("player_sub_off"), flag("player_data_saver"), flag("cast_auto"),
        Key("player_sub_style", Kind.TEXT) { Regex("\\d,\\d,\\d,\\d").matches(it) }, Key("player_server", Kind.TEXT) { SHORT.matches(it) }, Key("player_server_drama", Kind.TEXT) { SHORT.matches(it) },
        // pembaca komik
        text("nk_set_mode", "scroll", "slide"), text("nk_read_dir", "ltr", "rtl"), flag("nk_set_autohide"), flag("nk_set_longshare"), flag("nk_set_saver"),
        text("nk_set_autoscroll", "off", "1", "2", "3"), text("nk_set_screen", "std", "full"), text("nk_set_autonext", "off", "1", "2", "3", "5"), text("nk_set_avatar", "lite", "normal"),
        // daftar
        text("nk_fav_view", "grid", "list"), text("nk_fav_sort", "update", "read", "added", "az", "za"), Key("nk_home_src", Kind.TEXT) { Regex("[a-z0-9]{1,30}").matches(it) },
        flag("cari_grid"), flag("cat_grid"),
        // chat
        Key("chat_wall", Kind.TEXT) { v -> ChatWall.entries.any { it.id == v } }, Key("chat_enter", Kind.TEXT) { v -> EnterFx.entries.any { it.id == v } },
        Key("chat_enter_plate", Kind.TEXT) { it.isEmpty() || Entrance.PLATE.matches(it) }, Key("chat_wall_own", Kind.TEXT) { it.isEmpty() || OwnWall.parse(it) != null },
    ).associateBy { it.name }

    /** Bentuk tulisan yang sama di semua perangkat; angka pecahan disimpan berbeda di HP dan PC. */
    fun text(name: String, v: Any): String = if (KEYS[name]?.kind == Kind.NUMBER) v.toString().toFloatOrNull()?.toString().orEmpty() else v.toString()

    fun valid(name: String, v: String): Boolean = KEYS[name]?.ok?.invoke(v) == true

    /** [apply] = ditulis di perangkat ini; [push] = dikirim ke akun. */
    class Merged(val apply: Map<String, String>, val push: Map<String, String>)

    /** [base] null = perangkat ini belum pernah menyamakan diri dengan akunnya: yang sudah ada di akun didahulukan. */
    fun merge(local: Map<String, String>, base: Map<String, String>?, remote: Map<String, String>): Merged {
        val apply = LinkedHashMap<String, String>(); val push = LinkedHashMap<String, String>()
        for (k in KEYS.keys) {
            val l = local[k]?.takeIf { valid(k, it) }; val r = remote[k]?.takeIf { valid(k, it) }
            when {
                l == r -> {}
                l == null -> apply[k] = r!!
                r == null -> push[k] = l
                base == null || base[k] == l -> apply[k] = r
                else -> push[k] = l
            }
        }
        return Merged(apply, push)
    }

    /** Ada pilihan yang diubah sejak terakhir disamakan. */
    fun changed(local: Map<String, String>, base: Map<String, String>?) = base != null && local.any { (k, v) -> valid(k, v) && base[k] != v }

    fun parse(o: JsonElement?): Map<String, String> = (o as? JsonObject).orEmpty().mapNotNull { (k, v) -> (v as? JsonPrimitive)?.contentOrNull?.let { k to it } }.toMap()
    fun json(m: Map<String, String>) = JsonObject(m.mapValues { JsonPrimitive(it.value) })
    /** Isi kolom `data` di tabel `settings`; bagian milik aplikasi lain tidak disentuh. */
    fun dataOf(rows: JsonArray): JsonObject = ((rows.firstOrNull() as? JsonObject)?.get("data") as? JsonObject) ?: JsonObject(emptyMap())
    const val PART = "ninonime"
}
