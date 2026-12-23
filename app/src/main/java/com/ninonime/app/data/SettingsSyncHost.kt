package com.ninonime.app.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Menyamakan pengaturan dengan akun (tabel `settings`, satu baris per akun, hanya bisa dibuka pemiliknya). Diambil saat aplikasi dibuka atau kembali dipakai,
 * dikirim beberapa detik setelah ada yang diubah. Hemat egress: satu permintaan kecil, tanpa polling.
 */
object SettingsSync {
    private const val GAP_MS = 20_000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private var at = 0L
    private var user: String? = null
    /** Dipanggil di thread utama setelah nilai dari akun ditulis, supaya yang sudah terbuka ikut berganti. */
    @Volatile var onApplied: (Set<String>) -> Unit = {}

    private fun baseKey(uid: String) = "set_sama:$uid"
    private fun base(uid: String) = Supa.prefs().getString(baseKey(uid), null)?.let { raw -> runCatching { SettingsRules.parse(Supa.json.parseToJsonElement(raw)) }.getOrNull() }

    /** Yang belum pernah diatur tidak disebut, jadi bawaan perangkat ini tidak menimpa pilihan di akun. */
    private fun local(): Map<String, String> {
        val all = Supa.prefs().all
        return SettingsRules.KEYS.keys.mapNotNull { k -> all[k]?.let { k to SettingsRules.text(k, it) } }.toMap()
    }
    private fun write(m: Map<String, String>) {
        val e = Supa.prefs().edit()
        for ((k, v) in m) when (SettingsRules.KEYS.getValue(k).kind) {
            SettingsRules.Kind.TEXT -> e.putString(k, v)
            SettingsRules.Kind.FLAG -> e.putBoolean(k, v == "true")
            SettingsRules.Kind.NUMBER -> e.putFloat(k, v.toFloat())
        }
        e.apply()
    }

    /** Aplikasi dibuka atau kembali dipakai. */
    fun onForeground(force: Boolean = false) { scope.launch { sync(force) } }
    /** Aplikasi ke latar belakang: kirim bila ada yang berubah. */
    fun flushNow() { scope.launch { flush() } }
    suspend fun flush() { if (dirty()) sync(true) }

    private fun dirty(): Boolean { val uid = Supa.session?.userId ?: return false; return SettingsRules.changed(local(), base(uid)) }

    /** Selama aplikasi terlihat: perubahan dikirim setelah beberapa detik. Pemeriksaannya hanya di ingatan perangkat, bukan ke server. */
    suspend fun watch() { while (true) { delay(5_000); if (dirty()) sync(true) } }

    suspend fun sync(force: Boolean = false) = lock.withLock {
        val uid = Supa.session?.userId ?: return@withLock
        val now = System.currentTimeMillis()
        if (!force && uid == user && now - at < GAP_MS) return@withLock
        user = uid; at = now
        try {
            val rows = Supa.rest("settings?select=data&user_id=eq.$uid&limit=1") as? JsonArray ?: return@withLock
            val data = SettingsRules.dataOf(rows)
            val remote = SettingsRules.parse(data[SettingsRules.PART])
            val mine = local()
            val m = SettingsRules.merge(mine, base(uid), remote)
            if (m.push.isNotEmpty()) Supa.upsert("settings", buildJsonObject {
                put("user_id", uid); put("data", JsonObject(data + (SettingsRules.PART to SettingsRules.json(remote + m.push)))); put("updated_at", java.time.Instant.now().toString())
            }, "user_id")
            write(m.apply)
            Supa.prefs().edit().putString(baseKey(uid), SettingsRules.json(mine + m.apply).toString()).apply()
            if (m.apply.isNotEmpty()) withContext(Dispatchers.Main) { onApplied(m.apply.keys) }
        } catch (e: CancellationException) { throw e } catch (_: Exception) { /* dicoba lagi saat aplikasi kembali dipakai */ }
    }
}
