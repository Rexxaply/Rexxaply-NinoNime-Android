package android.content

import com.ninonime.desktop.platform.Secret
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Preferensi dalam satu berkas (terkunci ke akun Windows lewat [Secret], karena berisi sesi login). Ditulis di belakang layar, digabung per 150 md. */
internal class FilePreferences(private val file: File) : SharedPreferences {
    private val lock = Any()
    private val map = HashMap<String, Any>().apply { putAll(read()) }
    private var dirty = false

    override val all: Map<String, *> get() = synchronized(lock) { HashMap(map) }
    override fun contains(key: String) = synchronized(lock) { key in map }
    override fun getString(key: String, defValue: String?) = synchronized(lock) { map[key] as? String } ?: defValue
    override fun getBoolean(key: String, defValue: Boolean) = synchronized(lock) { map[key] as? Boolean } ?: defValue
    override fun getInt(key: String, defValue: Int) = synchronized(lock) { map[key] as? Number }?.toInt() ?: defValue
    override fun getLong(key: String, defValue: Long) = synchronized(lock) { map[key] as? Number }?.toLong() ?: defValue
    override fun getFloat(key: String, defValue: Float) = synchronized(lock) { map[key] as? Number }?.toFloat() ?: defValue
    override fun edit(): SharedPreferences.Editor = Edit()

    private inner class Edit : SharedPreferences.Editor {
        private val ops = ArrayList<(HashMap<String, Any>) -> Unit>()
        private fun op(f: (HashMap<String, Any>) -> Unit) = apply { ops += f }
        override fun putString(key: String, value: String?) = op { if (value == null) it.remove(key) else it[key] = value }
        override fun putBoolean(key: String, value: Boolean) = op { it[key] = value }
        override fun putInt(key: String, value: Int) = op { it[key] = value.toLong() }
        override fun putLong(key: String, value: Long) = op { it[key] = value }
        override fun putFloat(key: String, value: Float) = op { it[key] = value.toDouble() }
        override fun remove(key: String) = op { it.remove(key) }
        override fun clear() = op { it.clear() }
        private fun put() = synchronized(lock) { ops.forEach { it(map) }; ops.clear(); dirty = true }
        override fun apply() { put(); writer.schedule({ flush() }, 150, TimeUnit.MILLISECONDS) }
        override fun commit(): Boolean { put(); return flush() }
    }

    fun flush(): Boolean = synchronized(file.absolutePath.intern()) {
        val text = synchronized(lock) { if (!dirty) return true; dirty = false; JsonObject(map.mapValues { encode(it.value) }).toString() }
        runCatching {
            file.parentFile.mkdirs()
            val tmp = File(file.path + ".tmp")
            tmp.writeBytes(Secret.protect(text.toByteArray()))
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }.onFailure { synchronized(lock) { dirty = true } }.isSuccess
    }

    private fun read(): Map<String, Any> = runCatching {
        if (!file.isFile) return emptyMap()
        (Json.parseToJsonElement(String(Secret.open(file.readBytes()))) as JsonObject).mapNotNull { (k, v) -> decode(v as? JsonPrimitive)?.let { k to it } }.toMap()
    }.getOrDefault(emptyMap())

    private fun encode(v: Any): JsonPrimitive = when (v) { is Boolean -> JsonPrimitive(v); is Number -> JsonPrimitive(v); else -> JsonPrimitive(v.toString()) }
    private fun decode(p: JsonPrimitive?): Any? {
        val s = p?.contentOrNull ?: return null
        return if (p.isString) s else s.toBooleanStrictOrNull() ?: s.toLongOrNull() ?: s.toDoubleOrNull()
    }

    companion object {
        private val writer = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "prefs").apply { isDaemon = true } }
    }
}
