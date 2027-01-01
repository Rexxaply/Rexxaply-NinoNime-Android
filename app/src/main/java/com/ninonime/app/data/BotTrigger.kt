package com.ninonime.app.data

/**
 * Pemicu @NinoBot di Chat Publik (logika murni, diuji di jvm-tests). Sama persis dengan `hasTrigger` di Edge Function nn-chat-bot:
 * `@NinoBot`, `/tanya`, atau `/rek` sebagai kata utuh. Klien hanya memakainya untuk memutuskan perlu memanggil fungsi atau tidak;
 * keputusan sebenarnya (cooldown, cache, plafon, anti-loop) diambil di server.
 */
object BotTrigger {
    private val RE = Regex("""(^|[\s(])(@ninobot|/tanya|/rek)(?=$|[\s.,!?:;)])""", RegexOption.IGNORE_CASE)
    fun matches(text: String): Boolean = RE.containsMatchIn(text)

    /** Perintah yang ditawarkan saat pengguna mengetik "/" di kolom tulis. */
    class Command(val name: String, val hint: String)
    val COMMANDS = listOf(
        Command("/tanya", "Tanya NinoBot seputar anime, donghua, drama, atau film"),
        Command("/rek", "Minta rekomendasi tontonan dari NinoBot"),
        Command("/rek riwayatku", "Saran dari genre yang sering kamu tonton"),
    )
    private val SLASH_RE = Regex("""(?:^|\s)(/[A-Za-z]{0,10})$""")

    /** Awalan perintah yang sedang diketik tepat sebelum kursor (tanpa "/"), atau null bila bukan perintah. */
    fun slashQuery(before: String): String? = SLASH_RE.find(before)?.groupValues?.get(1)?.drop(1)

    /** Perintah yang cocok dengan awalan [query] (kosong = semua). */
    fun suggest(query: String): List<Command> = COMMANDS.filter { it.name.drop(1).startsWith(query, ignoreCase = true) }
}
