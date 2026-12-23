package com.ninonime.desktop.player.mpv

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.io.Closeable
import java.io.IOException
import kotlin.concurrent.thread

/**
 * Berbicara dengan mpv lewat dua sambungan: satu untuk perintah dan jawabannya, satu hanya mendengarkan kejadian.
 * [onEvent] dipanggil dari utas pendengar dan boleh mengirim perintah.
 */
internal class MpvLink(path: String, observe: List<String>, alive: () -> Boolean, private val onEvent: (JsonObject) -> Unit, private val onGone: () -> Unit) : Closeable {
    private val ask = Wires.open(path, alive)
    private val hear = Wires.open(path, alive)
    private var seq = 0

    init {
        cmd("disable_event", "all")
        observe.forEachIndexed { i, name -> hear.write(command(0, "observe_property", i + 1, name)) }
        hear.write(command(0, "request_log_messages", "warn"))
        thread(isDaemon = true, name = "mpv") {
            while (true) {
                val o = try { Json.parseToJsonElement(hear.read() ?: break) as? JsonObject } catch (e: IllegalArgumentException) { null } ?: continue
                if ("event" in o) onEvent(o)
            }
            onGone()
        }
    }

    /** Mengirim satu perintah dan menunggu jawabannya. */
    fun cmd(vararg a: Any?): JsonElement = send { command(it, *a) }

    /** Perintah dengan argumen bernama. */
    fun named(a: Map<String, Any?>): JsonElement = send { JsonObject(mapOf("command" to json(a), "request_id" to JsonPrimitive(it))).toString() }

    @Synchronized
    private fun send(line: (Int) -> String): JsonElement {
        val id = ++seq
        ask.write(line(id))
        while (true) {
            val o = Json.parseToJsonElement(ask.read() ?: throw IOException("mpv sudah tertutup")) as? JsonObject ?: continue
            if (o["request_id"]?.jsonPrimitive?.intOrNull != id) continue
            val err = o["error"]?.jsonPrimitive?.contentOrNull
            if (err != "success") throw MpvError(err ?: "?")
            return o["data"] ?: JsonNull
        }
    }

    override fun close() { runCatching { ask.close() }; runCatching { hear.close() } }

    private fun command(id: Int, vararg a: Any?) = JsonObject(mapOf("command" to json(a.toList()), "request_id" to JsonPrimitive(id))).toString()

    companion object {
        fun json(v: Any?): JsonElement = when (v) {
            null -> JsonNull
            is JsonElement -> v
            is Boolean -> JsonPrimitive(v)
            is Number -> JsonPrimitive(v)
            is Map<*, *> -> JsonObject(v.entries.associate { it.key.toString() to json(it.value) })
            is Iterable<*> -> JsonArray(v.map(::json))
            else -> JsonPrimitive(v.toString())
        }
    }
}

class MpvError(message: String) : IOException(message)
