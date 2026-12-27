package com.ninonime.desktop.player

import com.ninonime.app.data.source.VideoStream
import com.ninonime.app.ui.player.serverDisplayName

/** Satu pilihan yang bisa diputar: nomor server di daftar aslinya dan nomor resolusi di dalamnya. */
data class Pick(val stream: Int, val variant: Int)

/** Satu resolusi dari satu server: [stream] = nomor di daftar aslinya, [variant] = pilihan di dalamnya (-1 = tidak ada). */
data class ServerQuality(val label: String, val height: Int, val stream: Int, val variant: Int)

/** Satu server sebagaimana dilihat pengguna; resolusinya sudah digabung, tertinggi dulu. */
data class ServerGroup(val name: String, val qualities: List<ServerQuality>, val failed: Boolean) {
    /** "1080p, 720p, 480p"; kosong bila servernya tidak menyebutkan. */
    val summary: String get() = qualities.map { it.label }.filter { it.isNotEmpty() }.joinToString(", ")
}

/** Sumber mengirim satu entri per resolusi ("NinoNime 1" empat kali). Di sini disatukan seperti di HP: server sendiri, resolusi sendiri. */
object ServerGroups {
    private val copy = Regex("""\s+#\d+$""")
    private val number = Regex("""(\d{3,4})\s*p""", RegexOption.IGNORE_CASE)

    /** [order] = urutan tampil; [seen] = resolusi yang terbaca dari videonya sendiri setelah diputar. */
    fun of(streams: List<VideoStream>, failed: Set<Int>, order: List<Int> = streams.indices.toList(), seen: Map<Pick, Int> = emptyMap()): List<ServerGroup> =
        order.map { IndexedValue(it, streams[it]) }.groupBy { serverDisplayName(it.value.serverName.replace(copy, "")) }.map { (name, l) ->
            val all = l.flatMap { (i, s) -> if (s.variants.size > 1) s.variants.mapIndexed { v, q -> quality(q.quality, q.height, i, v) } else listOf(quality(s.quality, 0, i, Servers.firstVariant(s))) }
            // resolusi yang sama dari dua salinan server: yang belum pernah gagal didahulukan
            val list = all.sortedBy { it.stream in failed }.distinctBy { it.label.lowercase() }.let { l -> l.map { real(it, seen[Pick(it.stream, it.variant)] ?: 0, l) } }.sortedByDescending { it.height }
            ServerGroup(name, list, l.all { it.index in failed })
        }

    private fun quality(text: String, height: Int, stream: Int, variant: Int): ServerQuality {
        val h = height.takeIf { it > 0 } ?: number.find(text)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        return ServerQuality(text.trim().ifEmpty { if (h > 0) "${h}p" else "" }, h, stream, variant)
    }

    /** "Otomatis" menjadi "Otomatis (1080p)", dan "800p" milik film layar lebar menjadi "1080p". Label yang sudah dipakai pilihan lain tidak digandakan. */
    private fun real(q: ServerQuality, seen: Int, all: List<ServerQuality>): ServerQuality = when {
        seen <= q.height -> q
        q.height == 0 -> q.copy(label = if (q.label.isEmpty()) "${seen}p" else "${q.label} (${seen}p)", height = seen)
        all.any { it !== q && it.height == seen } -> q
        else -> q.copy(label = "${seen}p", height = seen)
    }

    fun current(groups: List<ServerGroup>, stream: Int): ServerGroup? = groups.firstOrNull { g -> g.qualities.any { it.stream == stream } }

    /** Resolusi yang sedang diputar di [g]. */
    fun playing(g: ServerGroup, stream: Int, variant: Int): ServerQuality? = g.qualities.firstOrNull { it.stream == stream && (it.variant == variant || it.variant < 0) } ?: g.qualities.firstOrNull { it.stream == stream }

    /** Pindah server mempertahankan resolusi yang sekarang; tidak ada → yang terdekat di bawahnya, lalu yang tertinggi. */
    fun pick(g: ServerGroup, now: ServerQuality?): ServerQuality =
        g.qualities.firstOrNull { it.label.equals(now?.label, true) } ?: g.qualities.firstOrNull { now != null && now.height > 0 && it.height in 1..now.height } ?: g.qualities.first()
}
