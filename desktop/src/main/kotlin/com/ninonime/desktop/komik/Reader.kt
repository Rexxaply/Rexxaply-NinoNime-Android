package com.ninonime.desktop.komik

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.Account
import com.ninonime.app.data.Supa
import com.ninonime.app.data.komik.KomikChapter
import com.ninonime.app.data.komik.KomikError
import com.ninonime.app.data.komik.KomikReadMarks
import com.ninonime.app.data.komik.KomikReader
import com.ninonime.desktop.platform.WindowControl
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ReadMode(val label: String) { SCROLL("Gulir"), PAGE("Halaman"), SPREAD("Dua halaman") }

/** Chapter yang sedang dibaca. Posisi, riwayat, dan EXP dicatat dengan aturan yang sama seperti di HP. */
object Reader {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private fun prefs() = Supa.prefs()

    var info by mutableStateOf<Comics.Info?>(null); internal set
    var chapterId by mutableStateOf(""); internal set
    var pages by mutableStateOf<List<String>?>(null); internal set
    var error by mutableStateOf<String?>(null); private set
    /** Halaman yang sedang dibaca, mulai dari 1. */
    var page by mutableIntStateOf(1); private set
    /** Naik tiap halamannya diminta melompat (penggeser, papan ketik), supaya tampilannya ikut bergulir. */
    var jump by mutableIntStateOf(0); private set
    /** Pindah sejauh ini dalam bagian tinggi layar (spasi, panah) pada mode gulir. */
    var nudge by mutableStateOf(0 to 0f); private set

    var mode by mutableStateOf(ReadMode.SCROLL); internal set
    /** Halaman dibaca dari kanan ke kiri, seperti manga cetak. */
    var rtl by mutableStateOf(false); private set
    /** Lebar halaman pada mode gulir, bagian dari lebar jendela. */
    var width by mutableFloatStateOf(.5f); private set
    /** Bilahnya hilang sendiri sesaat setelah chapter terbuka. */
    var autoHide by mutableStateOf(true); private set
    /** Detik sebelum chapter berikutnya terbuka sendiri; 0 = tidak. */
    var autoNext by mutableIntStateOf(0); private set
    /** Penutup chapter sedang terlihat (mode gulir). */
    var atEnd by mutableStateOf(false)
    var bars by mutableStateOf(true)
    var chapters by mutableStateOf(false)

    val open get() = info != null
    /** Terbaru di atas, seperti kiriman sumbernya. */
    private val all: List<KomikChapter> get() = info?.detail?.chapters.orEmpty()
    val chapter: KomikChapter? by derivedStateOf { all.firstOrNull { it.id == chapterId } }
    val next: KomikChapter? by derivedStateOf { all.getOrNull(all.indexOfFirst { it.id == chapterId } - 1) }
    val previous: KomikChapter? by derivedStateOf { all.indexOfFirst { it.id == chapterId }.takeIf { it >= 0 }?.let { all.getOrNull(it + 1) } }
    /** Seperti yang ditulis ke riwayat akun. */
    private val number: String get() = chapter?.ch.orEmpty()
    val label: String get() = chapter?.ch?.ifEmpty { chapter?.title }.orEmpty()

    private var job: Job? = null
    private var openedAt = 0L
    private var awarded = false

    fun loadPrefs() {
        val p = prefs()
        // "slide" di HP = per halaman; satu atau dua halaman sekaligus hanya pilihan PC
        mode = if (p.getString("nk_set_mode", "scroll") != "slide") ReadMode.SCROLL else if (p.getBoolean("pc_spread", false)) ReadMode.SPREAD else ReadMode.PAGE
        autoHide = p.getBoolean("nk_set_autohide", true); autoNext = p.getString("nk_set_autonext", "off")?.toIntOrNull() ?: 0
        rtl = p.getString("nk_read_dir", "ltr") == "rtl"; width = p.getFloat("pc_read_width", .5f).coerceIn(.25f, 1f)
    }

    /** [chapter] null = lanjut dari yang terakhir dibaca, atau mulai dari chapter pertama. */
    fun read(i: Comics.Info, chapter: String? = null, at: Int? = null) {
        loadPrefs()
        info = i; bars = true; chapters = false; i.load()
        if (ReadWindow.on) ReadWindow.show()      // jendela bacanya sedang terbuka: komik yang baru dibuka di sana
        go(chapter, at)
    }

    fun go(chapter: String?, at: Int? = null) {
        val i = info ?: return
        KomikReader.flush(); job?.cancel()
        pages = null; error = null; page = 1; awarded = false; atEnd = false; chapterId = chapter.orEmpty()
        job = scope.launch {
            try {
                for (n in 0 until 150) { if (i.detail != null || i.error != null) break; delay(200) }
                val id = chapter ?: target(i)?.id ?: run { error = i.error ?: "Belum ada chapter yang bisa dibaca."; return@launch }
                chapterId = id
                val set = withContext(Dispatchers.IO) { KomikReader.pages(i.src, id) }
                set.images.forEach { ComicFetch.note(it, set.ref) }
                i.detail?.chapters?.firstOrNull { it.id == id }?.let { KomikReader.adopt(i.src, i.id, it) }      // mungkin diteruskan di HP
                page = (at ?: KomikReader.readPos(i.src, i.id, id)).coerceIn(1, maxOf(1, set.images.size))
                pages = set.images; jump++; openedAt = System.currentTimeMillis()
                KomikReadMarks.mark(i.src, i.id, id); KomikReader.setLastChapterId(i.src, i.id, id)
                note()
            } catch (e: CancellationException) { throw e } catch (e: KomikError) { error = e.message } catch (e: Exception) { error = "Chapternya belum bisa dimuat. Cek internetmu." }
        }
    }

    /** Chapter untuk tombol Lanjut baca: yang terakhir dibuka di sini atau di HP, selain itu yang paling awal. */
    fun target(i: Comics.Info): KomikChapter? {
        val l = i.detail?.chapters.orEmpty()
        return resume(i) ?: start(i) ?: l.lastOrNull()
    }
    /** Dibuka lewat "Lanjut ke Manga": chapter lanjutan animenya. */
    fun start(i: Comics.Info): KomikChapter? = com.ninonime.app.data.MangaStart.of(i.src, i.id, i.detail?.chapters.orEmpty())
    fun resume(i: Comics.Info): KomikChapter? = KomikReader.last(i.src, i.id, i.detail?.chapters.orEmpty())

    /** Info komiknya ikut dimuat lagi bila tadi gagal; tanpa itu daftar chapternya tidak pernah ada. */
    fun retry() { info?.load(); go(chapterId.ifEmpty { null }) }

    /** Dilaporkan tampilannya saat halaman lain yang terlihat. */
    fun at(p: Int) { val n = pages?.size ?: return; val v = p.coerceIn(1, n); if (v != page) { page = v; note() }; if (v >= n) finish() }
    fun turnTo(p: Int) { at(p); jump++ }

    /** Maju atau mundur satu layar; di ujung chapter pindah ke chapter sebelahnya. */
    fun turn(forward: Boolean) {
        val n = pages?.size ?: return
        if (mode == ReadMode.SCROLL) { nudge = nudge.first + 1 to if (forward) .86f else -.86f; return }
        val by = if (mode == ReadMode.SPREAD) 2 else 1
        when {
            forward && page + by > n -> { finish(); next?.let { go(it.id, 1) } }
            !forward && page == 1 -> previous?.let { go(it.id) }
            else -> turnTo(page + if (forward) by else -by)
        }
    }

    private fun note() {
        val i = info ?: return; val n = pages?.size ?: return
        KomikReader.savePos(i.src, i.id, chapterId, page, n)
        KomikReader.saveTotal(i.src, i.id, number, n)
        KomikReader.noteRead(i.src, i.id, i.title, i.cover, number, page)
    }

    /** Akhir chapter terlihat dan sudah terbuka 15 detik: EXP baca, sekali per chapter (dihitung server). */
    fun finish() {
        if (awarded) return
        awarded = true
        val i = info ?: return; val id = chapterId; val ch = number
        scope.launch {
            delay((15_500 - (System.currentTimeMillis() - openedAt)).coerceAtLeast(0))
            if (chapterId != id) return@launch
            withContext(Dispatchers.IO) { KomikReader.award(i.src, i.id, ch); runCatching { Account.refreshProfile() } }
        }
    }

    fun chooseMode(m: ReadMode) {
        mode = m; jump++
        val e = prefs().edit().putString("nk_set_mode", if (m == ReadMode.SCROLL) "scroll" else "slide")
        if (m != ReadMode.SCROLL) e.putBoolean("pc_spread", m == ReadMode.SPREAD)
        e.apply()
    }
    fun chooseAutoHide(on: Boolean) { autoHide = on; prefs().edit().putBoolean("nk_set_autohide", on).apply() }
    fun chooseAutoNext(sec: Int) { autoNext = sec; prefs().edit().putString("nk_set_autonext", if (sec == 0) "off" else "$sec").apply() }
    fun chooseRtl(on: Boolean) { rtl = on; prefs().edit().putString("nk_read_dir", if (on) "rtl" else "ltr").apply() }
    fun chooseWidth(w: Float) { width = w.coerceIn(.25f, 1f); prefs().edit().putFloat("pc_read_width", width).apply() }

    fun toggleFull() { if (ReadWindow.on) ReadWindow.full = !ReadWindow.full else WindowControl.full = !WindowControl.full }

    fun close() {
        if (!open) return
        KomikReader.flush(); job?.cancel()
        info = null; pages = null; chapterId = ""; if (ReadWindow.on) ReadWindow.hide() else WindowControl.full = false; PageStore.clear()
    }

    /** Esc: daftar chapter dulu, lalu layar penuh, baru menutup pembaca. */
    fun back() { if (ReadWindow.on) ReadWindow.escape() else if (chapters) chapters = false else if (WindowControl.full) WindowControl.full = false else close() }
}
