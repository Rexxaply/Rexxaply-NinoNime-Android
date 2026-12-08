package com.ninonime.app.data

/**
 * Pemicu @NinoBot di Chat Publik (logika murni, diuji di jvm-tests). Sama persis dengan `hasTrigger` di Edge Function nn-chat-bot:
 * `@NinoBot`, `/tanya`, atau `/rek` sebagai kata utuh. Klien hanya memakainya untuk memutuskan perlu memanggil fungsi atau tidak;
 * keputusan sebenarnya (cooldown, cache, plafon, anti-loop) diambil di server.
 */
object BotTrigger {
    private val RE = Regex("""(^|[\s(])(@ninobot|/tanya|/rek)(?=$|[\s.,!?:;)])""", RegexOption.IGNORE_CASE)
    fun matches(text: String): Boolean = RE.containsMatchIn(text)
}
