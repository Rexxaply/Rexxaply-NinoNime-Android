package com.ninonime.desktop

import android.content.Context
import com.ninonime.app.data.AnimeApi
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.HomeStore
import com.ninonime.app.data.Supa
import com.ninonime.app.data.config.RemoteConfig
import com.ninonime.app.data.source.MetadataCache
import com.ninonime.app.data.source.SourceRegistry
import com.ninonime.app.data.source.animasu.AnimasuSource
import com.ninonime.app.data.source.mynimeku.MyNimekuSource
import com.ninonime.app.data.source.samehadaku.SamehadakuSource
import com.ninonime.desktop.images.NetFetch
import com.ninonime.desktop.ui.auth.scan.PcSecret
import com.ninonime.desktop.ui.auth.scan.ServerPcLogin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.nio.file.Files
import kotlin.test.Test

/** Mencoba sumber asli dan mencatat jumlahnya di log. Tidak menggagalkan build: situs bisa sedang mati atau menolak alamat CI. */
class SourceProbe {
    @Test fun `sumber asli`() = runBlocking {
        if (System.getenv("CI") == null) return@runBlocking
        val d = Files.createTempDirectory("nn").toFile(); val c = Context(d, d)
        Supa.init(c); AnimeApi.init(c); HomeStore.init(c); MetadataCache.init(c); AnimasuSource.init(c); SamehadakuSource.init(c); RemoteConfig.init(c)
        suspend fun probe(name: String, block: suspend () -> Any?) = println("SUMBER|$name|" + runCatching { withTimeout(30_000) { block() } }.getOrElse { "gagal: ${it::class.simpleName} ${it.message?.take(120)}" })
        probe("konfigurasi") { RemoteConfig.refresh(); "ok" }
        // masuk lewat HP: kode dibuat, menunggu, dan sesinya tidak bisa diambil sebelum disetujui
        probe("masuk lewat HP") {
            val k = PcSecret(); val code = ServerPcLogin.start(k.hash)
            val early = runCatching { ServerPcLogin.open(code, k.value) }.exceptionOrNull()?.message
            "kode ${code.length} huruf, ${ServerPcLogin.state(code, k.value)}, rahasia salah: ${ServerPcLogin.state(code, PcSecret().value)}, sebelum disetujui: $early, sesi: ${Supa.session != null}"
        }
        probe("hot") { SourceRegistry.hot().size }
        probe("musim ini") { SourceRegistry.season(1).items.size }
        probe("donghua") { SourceRegistry.donghuaLatest().size }
        for (k in listOf("anime", "donghua", "drama", "end", "movie")) probe("rak $k") { SourceRegistry.shelf(k).size }
        for (cat in listOf(ContentCategory.ANIME, ContentCategory.DONGHUA, ContentCategory.DRAMA)) probe("cari $cat") { SourceRegistry.searchGenres(cat, "", "", "", "popular", emptyList(), 1).items.size }
        suspend fun find(q: String, type: String) = SourceRegistry.searchGenres(ContentCategory.ANIME, q, type, "", "popular", emptyList(), 1).items.groupingBy { it.sourceId }.eachCount()
        probe("cari BD") { find("", "BD") }
        // alamat yang tidak ada = NinoNime 4 tidak terjangkau; hasilnya harus tetap datang dari sumber lain
        MyNimekuSource.useBaseUrl("https://nino4.invalid")
        probe("cari BD tanpa NinoNime 4") { find("", "BD") }
        probe("buka BD tanpa NinoNime 4") {
            val a = SourceRegistry.searchGenres(ContentCategory.ANIME, "", "BD", "", "popular", emptyList(), 1).items.first { it.sourceId == "samehadaku" }
            val i = SourceRegistry.info(a.id, a.category, a.sourceId, a.sourceKey)
            "${a.title} -> ${i.title}, ${SourceRegistry.episodes(i).size} episode"
        }
        probe("cari kata + BD tanpa NinoNime 4") { find("jujutsu kaisen", "BD") }
        probe("cari kata tanpa NinoNime 4") { find("jujutsu kaisen", "") }
        MyNimekuSource.useBaseUrl("")
        probe("info") {
            val a = SourceRegistry.season(1).items.first(); val i = SourceRegistry.infoFor(a.id, a.category, a.sourceId, a.sourceKey, a.title)
            "sinopsis ${i.synopsis.length} huruf, ${SourceRegistry.episodes(i).size} episode, sampul ${NetFetch.bytes(a.cover)?.size} bita"
        }
    }
}
