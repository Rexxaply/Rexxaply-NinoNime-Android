package com.ninonime.app.data

/** Pose maskot NinoNime. [file] = nama gambarnya di `res/drawable-nodpi` (dipakai HP dan PC). Pose reaksi chapter ada sendiri di `ic_react_*`. */
enum class Mascot(val file: String) {
    WAVE("maskot_wave"), SLEEPY("maskot_sleepy"), READ("maskot_read"), MUSIC("maskot_music"), POPCORN("maskot_popcorn"), PARTY("maskot_party"), SEARCH("maskot_search"),
    EMPTY("maskot_empty"), OFFLINE("maskot_offline"), FIX("maskot_fix"), CONFUSED("maskot_confused"), PHONE("maskot_phone"), LOVE("maskot_love"), BIRTHDAY("maskot_birthday"),
    COIN("maskot_coin"), TROPHY("maskot_trophy"), CHEER("maskot_cheer"), POINT("maskot_point"),
}

/** Pose mana untuk keadaan apa (murni, uji `MascotPickTest`). */
object MascotPick {
    private val NET = Regex("internet|wifi|jaringan|koneksi|sambung|network|dns|timeout|unable to resolve", RegexOption.IGNORE_CASE)
    private val SERVER = Regex("\\b(http )?(5\\d\\d|403|429)\\b|tidak menjawab|gangguan|bermasalah|belum bisa dimuat|gagal", RegexOption.IGNORE_CASE)
    private val MISS = Regex("tidak ada yang cocok|tidak ditemukan|belum ketemu|tidak ada hasil|tidak ada judul", RegexOption.IGNORE_CASE)

    /** Gagal memuat: salah sambungan di HP/PC ini, atau sumbernya yang bermasalah. [online] = perangkat ini sedang tersambung. */
    fun failed(text: String, online: Boolean = true): Mascot = if (!online || NET.containsMatchIn(text)) Mascot.OFFLINE else Mascot.FIX

    /** Pose untuk pesan kosong atau gagal dari nama ikonnya dan tulisannya. */
    fun of(icon: String, text: String, online: Boolean = true): Mascot = when {
        MISS.containsMatchIn(text) -> Mascot.SEARCH
        icon == "refresh" || NET.containsMatchIn(text) || SERVER.containsMatchIn(text) -> failed(text, online)
        else -> when (icon) {
            "search" -> Mascot.SEARCH
            "msg" -> Mascot.PHONE
            "heart", "favorite" -> Mascot.LOVE
            "gift", "coin" -> Mascot.COIN
            "trophy", "leader" -> Mascot.TROPHY
            "schedule", "cal" -> Mascot.SLEEPY
            "read", "book" -> Mascot.READ
            "info" -> Mascot.CONFUSED
            else -> Mascot.EMPTY
        }
    }

    /** Pose di sebelah salam Beranda, mengikuti jamnya. */
    fun greet(hour: Int): Mascot = when (hour) {
        in 4..10 -> Mascot.WAVE
        in 11..14 -> Mascot.READ
        in 15..17 -> Mascot.MUSIC
        in 18..21 -> Mascot.POPCORN
        else -> Mascot.SLEEPY
    }
}
