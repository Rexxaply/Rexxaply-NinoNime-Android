package com.ninonime.desktop.account

import com.ninonime.app.BuildConfig
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ApiError
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.Library
import com.ninonime.app.data.Social
import com.ninonime.app.data.WatchHistory
import com.ninonime.app.data.bool
import com.ninonime.app.data.komik.BackupHistRow
import com.ninonime.app.data.komik.BackupLibRow
import com.ninonime.app.data.komik.KomikBackup
import com.ninonime.app.data.komik.KomikLibrary
import com.ninonime.app.data.komik.KomikReadMarks
import com.ninonime.app.data.komik.ParsedBackup
import com.ninonime.app.data.str
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Berkas cadangan yang sama bentuknya dengan buatan HP, jadi bisa dipulihkan di keduanya. */
object Backup {
    fun name() = "ninonime-backup-${java.time.LocalDate.now()}.json"

    private suspend fun fresh() { runCatching { Library.load() }; runCatching { KomikLibrary.refresh() } }

    suspend fun save(f: File): String {
        fresh()
        val fav = Library.items.orEmpty()
        val json = buildJsonObject {
            put("kind", "ninonime-backup"); put("version", 2); put("app", BuildConfig.VERSION_NAME); put("at", System.currentTimeMillis())
            put("history", WatchHistory.exportJson())
            put("favorites", buildJsonArray { fav.forEach { add(buildJsonObject { put("id", it.id); put("t", it.title); put("c", it.cover); put("n", it.notify); put("k", it.category.name); put("s", it.sourceId); put("a", it.air) }) } })
            put("komik", KomikBackup.buildNinokuuJson(
                lib = KomikLibrary.lib.map { BackupLibRow(it.src, it.id, it.title, it.cover, it.notify, it.shelf, it.addedAt) },
                hist = KomikLibrary.hist.map { BackupHistRow(it.src, it.id, it.title, it.cover, it.chapter, it.page, it.readAt) },
                readChs = KomikReadMarks.exportAll(),
            ))
        }
        withContext(Dispatchers.IO) { f.writeText(json.toString()) }
        return "Tersimpan: ${fav.size} favorit, ${WatchHistory.entries.size} riwayat tontonan, ${KomikLibrary.lib.size} koleksi komik, dan ${KomikLibrary.hist.size} riwayat baca."
    }

    /** Digabung dengan yang sudah ada, tidak menimpa. */
    suspend fun restore(f: File): String {
        if (f.length() > 60L * 1024 * 1024) throw ApiError("Berkasnya terlalu besar untuk sebuah cadangan.")
        return when (val b = KomikBackup.parseBackupFile(withContext(Dispatchers.IO) { f.readText() })) {
            is ParsedBackup.NinoNime -> {
                val hist = (b.raw["history"] as? JsonObject)?.let { WatchHistory.importJson(it) } ?: 0
                val (added, failed) = favorites(b.raw["favorites"] as? JsonArray)
                val comics = b.komik?.let { ", " + comics(it) }.orEmpty()
                "Dipulihkan: $hist riwayat tontonan, $added favorit baru$comics." + if (failed > 0) " $failed favorit belum tersimpan, ulangi saat internetnya lancar." else ""
            }
            is ParsedBackup.Ninokuu -> "Dipulihkan: ${comics(b)}."
            is ParsedBackup.BkPortable -> throw ApiError("Cadangan BacaKomik perlu dicocokkan judulnya satu per satu. Pulihkan dari aplikasi HP, hasilnya langsung muncul di sini juga.")
        }
    }

    private suspend fun comics(b: ParsedBackup.Ninokuu): String {
        KomikReadMarks.importAll(b.readChs)
        val r = KomikLibrary.importBulk(b.lib, b.hist)
        return "${r.addedLib} koleksi komik baru, ${r.updatedHist} riwayat baca"
    }

    private suspend fun favorites(rows: JsonArray?): Pair<Int, Int> {
        runCatching { Library.load() }
        val have = Library.items.orEmpty().mapTo(HashSet()) { it.id }
        var added = 0; var failed = 0
        for (e in rows.orEmpty()) {
            val o = e as? JsonObject ?: continue
            val id = o.str("id")?.toIntOrNull() ?: continue
            if (!have.add(id)) continue
            val a = Anime(id, o.str("t").orEmpty(), cover = o.str("c").orEmpty(), category = ContentCategory.entries.firstOrNull { it.name == o.str("k") } ?: ContentCategory.ANIME, sourceId = o.str("s").orEmpty())
            try { Social.save(a, o.bool("n")); added++ } catch (x: CancellationException) { throw x } catch (x: Exception) { failed++ }
        }
        if (added > 0) runCatching { Library.load() }
        return added to failed
    }
}
