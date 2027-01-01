package com.ninonime.app.data

/** Efek saat masuk Chat Publik (murni). [id] ikut terkirim ke aplikasi lain, jangan diganti. Namanya bahasa Inggris atas permintaan Reza. [a], [b] = warna kartunya, [light] = warna hiasannya. */
enum class EnterFx(val id: String, val title: String, val a: Int, val b: Int, val light: Int) {
    NONE("none", "None", 0x1C2533, 0x141B27, 0xC9D0DC),
    SAKURA("sakura", "Sakura", 0x6B2450, 0x2A1838, 0xFF9CC2),
    LIGHTNING("lightning", "Lightning", 0x16407A, 0x131A3A, 0x7CC4FF),
    FLAME("flame", "Flame", 0x7A2410, 0x2A1214, 0xFF9A3C),
    STARDUST("stardust", "Stardust", 0x35246E, 0x161232, 0xC9B6FF),
    CONFETTI("confetti", "Confetti", 0x1F5A52, 0x14293A, 0xFFD36B),
    BUBBLE("bubble", "Bubble", 0x12526E, 0x10233C, 0x8FE6FF),
    PORTAL("portal", "Portal", 0x145A4C, 0x0F2030, 0x5DF0C0);

    companion object { fun of(id: String?) = entries.firstOrNull { it.id == id } ?: NONE }
}

/** Seseorang baru membuka chat. [key] = id akunnya. [plate] = id nameplate untuk kartunya, kosong = memakai [fx]. */
data class Entrance(val key: String, val name: String, val avatar: String, val fx: EnterFx, val sid: String = "", val plate: String = "") {
    companion object { val PLATE = Regex("^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$") }
}

/** Kapan kartu masuk boleh tampil: satu orang paling sering sekali dalam [GAP_MS], dan yang menunggu paling banyak [MAX]. */
class EntranceGate {
    private val last = HashMap<String, Long>()
    fun pass(key: String, now: Long, waiting: Int): Boolean {
        if (waiting >= MAX || now - (last[key] ?: Long.MIN_VALUE / 2) < GAP_MS) return false
        if (last.size > 500) last.clear()
        last[key] = now; return true
    }
    companion object { const val GAP_MS = 5 * 60_000L; const val MAX = 4; const val SHOW_MS = 3_600L }
}
