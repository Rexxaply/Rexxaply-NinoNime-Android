package com.ninonime.app.data

/** Yang dihitung server untuk membuka bubble gratis. [key] = nama angkanya dari `nn_bubble_feats` (supabase/nn-bubble.sql). */
enum class FeatKind(val key: String, private val say: String) {
    EPISODE("episode", "Tonton # episode sampai habis"), HOUR("hour", "Menonton selama # jam"), TITLE("title", "Tonton # judul berbeda"), CHAPTER("chapter", "Baca # chapter"),
    STREAK("streak", "Login # hari berturut-turut"), LIKE("like", "Sukai # episode"), COMMENT("comment", "Tulis # komentar");
    fun text(goal: Int) = say.replace("#", "$goal")
}

/** Bentuk bubble. CUT = sudutnya terpotong, PANEL = panel komik yang sedikit miring, BRUSH = tepi sapuan kuas. */
enum class BubbleShape { ROUND, SQUARE, CUT, PANEL, BRUSH }

/**
 * Bubble chat gratis yang dibuka dengan pencapaian; gambarnya [BubbleArt]. [index] = nomor temanya di server, melanjutkan tema rank dan Store (0..27),
 * jangan diganti. [goal] harus sama dengan `nn_bubble_goals` di supabase/nn-bubble.sql (dijaga `BubbleFeatTest`). [top], [low] = isi, [edge] ke [edge2] =
 * garis tepi dari atas ke bawah. [paper] = kertas terang, jadi tulisannya gelap.
 */
enum class BubbleFeat(val index: Int, val title: String, val kind: FeatKind, val goal: Int, val top: Int, val low: Int, val edge: Int, val edge2: Int, val shape: BubbleShape = BubbleShape.ROUND, val paper: Boolean = false) {
    POPCORN(28, "Popcorn", FeatKind.EPISODE, 10, 0x8A1A26, 0x3A0A12, 0xFFD98A, 0xD9762E),
    FILM(29, "Projector", FeatKind.EPISODE, 50, 0x30343F, 0x111319, 0xB9C4DA, 0x5B657A, BubbleShape.SQUARE),
    OWL(30, "Night Owl", FeatKind.HOUR, 24, 0x25307E, 0x0C1034, 0xA9B8FF, 0x4B59B8),
    FESTIVAL(31, "Matsuri", FeatKind.TITLE, 15, 0x4C1836, 0x1B0A1E, 0xFFB45C, 0xB8443C),
    MANGA(32, "Manga Panel", FeatKind.CHAPTER, 25, 0xFBF9F2, 0xE9E5D9, 0x14161D, 0x14161D, BubbleShape.PANEL, true),
    BOOKS(33, "Library Cat", FeatKind.CHAPTER, 200, 0x6B4226, 0x2C190E, 0xE3AE74, 0x8A5A34),
    FIRE(34, "Campfire", FeatKind.STREAK, 7, 0x3A1410, 0x5A1D0A, 0xFFC26B, 0xFF5A1F),
    MOON(35, "Moon Rabbit", FeatKind.STREAK, 30, 0x2B3163, 0x131532, 0xFFEBB8, 0x8C86C9),
    LETTER(36, "Love Letter", FeatKind.LIKE, 25, 0xFFF8F2, 0xFBE3E6, 0xE9A9B8, 0xD98AA0, BubbleShape.SQUARE, true),
    INK(37, "Ink Scroll", FeatKind.COMMENT, 10, 0x1D2F37, 0x0A1216, 0xD7ECF2, 0x6F929D, BubbleShape.BRUSH),
    SAKURA(38, "Sakura", FeatKind.TITLE, 5, 0x7A2C50, 0x2B1024, 0xFFC4DA, 0xC05C88),
    RAIN(39, "Rainy Day", FeatKind.HOUR, 5, 0x2B4A66, 0x0E1C2B, 0xA9DAF5, 0x3F6E92),
    STORM(40, "Thunder", FeatKind.EPISODE, 200, 0x2A3170, 0x090B20, 0xFFEC7A, 0x6C7BFF, BubbleShape.CUT),
    AURORA(41, "Aurora", FeatKind.HOUR, 100, 0x0C2C44, 0x060F1C, 0xE8F6FF, 0x3ED6A8),
    WAVE(42, "Great Wave", FeatKind.CHAPTER, 500, 0x1F5C8F, 0x0A2140, 0xF2F8FC, 0x4D8FC4),
    KOI(43, "Koi Pond", FeatKind.LIKE, 100, 0x12565A, 0x06242C, 0xF6D48E, 0x2F8F86);

    /** Tebal garis tepinya dalam dp. */
    val width: Float get() = when (shape) { BubbleShape.PANEL -> 2.2f; BubbleShape.BRUSH -> 1.8f; else -> 1.4f }
    val need: String get() = kind.text(goal)

    companion object {
        /** Jumlah semua tema bubble: rank, Store, dan pencapaian. */
        const val COUNT = 44
        fun of(index: Int): BubbleFeat? = entries.firstOrNull { it.index == index }
    }
}
