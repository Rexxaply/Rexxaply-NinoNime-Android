package com.ninonime.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.source.MetadataCache
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/** Sumber item demo kategori [ContentCategory.MATURE]. */
const val SRC_DEMO_MATURE = "demo-mature"

/**
 * Mode Konten Dewasa (18+).
 * - [show]: sakelar "Tampilkan Konten 18+" di Akun, disimpan di HP (bawaan mati).
 * - [confirmed]: konfirmasi usia untuk sesi berjalan; hanya di memori, jadi kembali false saat aplikasi ditutup atau sakelar dimatikan.
 * Selama [show] mati, tidak ada satu pun item MATURE yang ditampilkan di layar mana pun.
 */
object MatureMode {
    private const val KEY = "mature_show"
    var show by mutableStateOf(false)
        private set
    var confirmed by mutableStateOf(false)
        private set
    /**
     * Izin 18+ dari developer (nn_my_mature_access). Tanpa izin, sakelar terkunci dan [show] dipaksa false.
     * Nilai terakhir disimpan per akun di HP supaya tidak berkedip saat offline; server tetap sumber kebenaran.
     */
    var unlocked by mutableStateOf(false)
        private set
    private fun okKey() = "mature_ok:${Supa.session?.userId ?: "-"}"

    /** Terapkan izin: dicabut / keluar akun → sakelar dimatikan seketika dan metadata 18+ dibuang dari RAM. */
    private fun applyAccess(ok: Boolean) {
        unlocked = ok
        if (!ok && (show || confirmed || pending != null)) set(false)
    }

    /** Muat izin tersimpan akun yang sedang masuk (tanpa jaringan). */
    private fun loadAccessCached() {
        val ok = Supa.session != null && Supa.prefs().getBoolean(okKey(), false)
        applyAccess(ok)
    }

    /** Tanya server; gagal jaringan → izin tersimpan dipertahankan. Belum masuk → terkunci. */
    suspend fun syncAccess() {
        if (Supa.session == null) { applyAccess(false); return }
        val r = runCatching { Supa.rpc("nn_my_mature_access") as? JsonObject }.getOrNull() ?: run { loadAccessCached(); return }
        val ok = (r["mature_unlocked"] as? JsonPrimitive)?.contentOrNull == "true"
        Supa.prefs().edit().putBoolean(okKey(), ok).apply()
        applyAccess(ok)
    }

    /** Kode sekali pakai (MV-XXXXXXXXXX, berlaku 15 menit) untuk aktivasi 18+ lewat Rexxa Bot.
     *  Menggantikan ID Account TU- yang permanen (siapa pun yang tahu TU- bisa mengaktifkan akun orang lain). */
    suspend fun botCode(): Result<String> = runCatching {
        val r = Supa.rpc("nn_request_mature_code") as? JsonObject ?: error("Kode belum bisa dibuat. Coba lagi.")
        if ((r["ok"] as? JsonPrimitive)?.contentOrNull != "true") {
            error((r["error"] as? JsonPrimitive)?.contentOrNull ?: "Kode belum bisa dibuat. Coba lagi.")
        }
        (r["code"] as? JsonPrimitive)?.contentOrNull ?: error("Kode belum bisa dibuat. Coba lagi.")
    }

    /** Aksi yang menunggu konfirmasi usia; dialog tampil selama ini tidak null (lihat MatureGate di UI). */
    var pending by mutableStateOf<(() -> Unit)?>(null)
        private set

    /** Hanya membaca pilihan terakhir pengguna; sakelar tidak pernah berubah sendiri (tutup aplikasi, keluar akun, dll.). Yang direset tiap sesi hanya [confirmed]. */
    fun load() {
        show = Supa.prefs().getBoolean(KEY, false); confirmed = false; pending = null
        loadAccessCached()                                    // tanpa izin → show dipaksa false
        if (!show) { MetadataCache.clearMature(); com.ninonime.app.data.komik.DoujindesuSource.clearMemoryCache(); com.ninonime.app.ui.komik.DoujinSessionState.reset(); com.ninonime.app.ui.screens.MatureSession.reset() }                // metadata 18+ tidak tersisa di RAM saat sakelar mati
    }

    fun set(on: Boolean) {
        if (on && !unlocked) return                           // terkunci: hanya developer yang bisa membuka
        show = on
        if (!on) { confirmed = false; pending = null; MetadataCache.clearMature(); com.ninonime.app.data.komik.DoujindesuSource.clearMemoryCache(); com.ninonime.app.ui.komik.DoujinSessionState.reset(); com.ninonime.app.ui.screens.MatureSession.reset() }
        Supa.prefs().edit().putBoolean(KEY, on).commit()      // tulis seketika, supaya tidak hilang bila aplikasi dimatikan paksa
    }

    /** Jalankan [action] bila sudah dikonfirmasi; bila belum, minta konfirmasi usia dulu. */
    fun gate(action: () -> Unit) { if (confirmed) action() else pending = action }

    fun accept() { confirmed = true; val a = pending; pending = null; a?.invoke() }
    fun cancel() { pending = null }

    /** Daftar 18+ terakhir yang dimuat; dipakai sebagai nilai awal agar kartu tidak hilang sesaat saat kembali dari halaman lain. */
    var lastLatest: List<Anime> = emptyList()

    /** Item MATURE hanya boleh muncul bila sakelar menyala. */
    fun visible(a: Anime) = a.category != ContentCategory.MATURE || show

    // ---------------------------------------------------------------------------------------------
    // Item demo (aman: judul & sinopsis rekaan, tanpa gambar). Dipakai untuk menguji sakelar, blur, dialog, filter, dan folder 18+.
    // ---------------------------------------------------------------------------------------------
    private val TITLES = listOf(
        "Malam Panjang di Kota Neon", "Rahasia Penginapan Bulan Merah", "Hubungan Terlarang Istana Timur",
        "Godaan Sang Penyihir Malam", "Kontrak Iblis Tengah Malam", "Kisah Dewasa Kafe Senja",
    )
    private val GENRES = listOf(listOf("Romance", "Drama"), listOf("Mystery", "Romance"), listOf("Drama", "Fantasy"), listOf("Fantasy", "Supernatural"))

    val DEMO: List<Anime> by lazy {
        val now = java.time.ZonedDateTime.now(java.time.ZoneId.of("Asia/Tokyo")).withMinute(0).withSecond(0).withNano(0)
        TITLES.mapIndexed { i, title ->
            val airing = i != 4
            val total = listOf(12, 8, 12, 10, 6, 12)[i]
            val first = if (airing) now.minusHours((i * 31L) % 150).minusWeeks((i * 2L) % (total - 1))
            else now.minusWeeks(total + 10L)
            Anime(
                id = 920001 + i, title = title, cover = "",
                score = Math.round((7.0 + ((i * 29) % 18) / 10.0) * 100) / 100.0, eps = total,
                status = if (airing) "Currently Airing" else "Finished Airing", airing = airing, type = if (i == 5) "OVA" else "TV",
                year = first.year, season = "", members = 90000L - i * 6100L, rating = "R+ - Mild Nudity",
                duration = "24 min per ep", studios = listOf("Studio Malam"), genres = GENRES[i % GENRES.size],
                synopsis = "Sinopsis contoh untuk \"$title\". Item demo kategori 18+ ini hanya untuk menguji mode konten dewasa NinoNime.",
                bc = Broadcast(JP_DAYS[first.dayOfWeek.value % 7], "%02d:00".format(first.hour)), from = first.toLocalDate().toString(),
                category = ContentCategory.MATURE, sourceId = SRC_DEMO_MATURE,
            )
        }
    }

    fun has(id: Int) = DEMO.any { it.id == id }
    fun byId(id: Int) = DEMO.firstOrNull { it.id == id }

    /** Rilis terbaru (sedang tayang) untuk New Update & folder 18+; kosong bila sakelar mati. */
    fun latest(): List<Anime> = if (show) DEMO.filter { it.airing } else emptyList()

    fun search(q: String): List<Anime> = if (!show) emptyList()
    else DEMO.filter { q.isBlank() || it.title.contains(q.trim(), true) }.sortedByDescending { it.from }
}

/**
 * Favorit & Riwayat khusus 18+, hanya di HP (terpisah dari Favorit server nn_saved dan [WatchHistory]); tidak ikut Cadangkan .json.
 * Disimpan per akun: { "f": [id…], "h": [{ id, at }…] }.
 */
object MatureLib {
    private fun key() = "mature_lib_${Supa.session?.userId ?: "anon"}"
    var favs by mutableStateOf<List<Int>>(emptyList())
        private set
    /** Riwayat: pasangan id → waktu dibuka (ms), terbaru dulu. */
    var history by mutableStateOf<List<Pair<Int, Long>>>(emptyList())
        private set
    private var loadedFor: String? = null

    fun ensure() {
        val k = key()
        if (loadedFor == k) return
        loadedFor = k
        val o = runCatching { Json.parseToJsonElement(Supa.prefs().getString(k, null).orEmpty()) as? JsonObject }.getOrNull()
        favs = (o?.get("f") as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.longOrNull?.toInt() }
        history = (o?.get("h") as? JsonArray).orEmpty().mapNotNull { e ->
            val m = e as? JsonObject ?: return@mapNotNull null
            val id = (m["id"] as? JsonPrimitive)?.longOrNull?.toInt() ?: return@mapNotNull null
            id to ((m["at"] as? JsonPrimitive)?.longOrNull ?: 0L)
        }
    }

    private fun save() {
        val o = buildJsonObject {
            put("f", buildJsonArray { favs.forEach { add(JsonPrimitive(it)) } })
            put("h", buildJsonArray { history.forEach { (id, at) -> add(buildJsonObject { put("id", id); put("at", at) }) } })
        }
        Supa.prefs().edit().putString(key(), o.toString()).apply()
    }

    fun isFav(id: Int): Boolean { ensure(); return id in favs }
    fun toggleFav(id: Int): Boolean { ensure(); favs = if (id in favs) favs - id else listOf(id) + favs; save(); return id in favs }
    fun open(id: Int) { ensure(); history = (listOf(id to System.currentTimeMillis()) + history.filter { it.first != id }).take(100); save() }
    fun clearHistory() { ensure(); history = emptyList(); save() }
}
