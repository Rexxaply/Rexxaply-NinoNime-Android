package com.ninonime.desktop

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Setiap objek tunggal yang punya state tampilan harus terdaftar di States, supaya dibuat sebelum jendelanya. */
class StatesTest {
    private val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "desktop/bersama.txt").isFile }
    private val start = Regex("""^(?:internal |private )?(?:data )?object (\w+)""")
    private val state = Regex("""\b(mutable\w*State\w*Of|derivedStateOf)\b""")

    private fun sources(): List<File> {
        val shared = File(root, "desktop/bersama.txt").readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        return File(root, "desktop/src/main/kotlin").walk().filter { it.extension == "kt" }.toList() + shared.map { File(root, "app/src/main/java/com/ninonime/app/$it") }.filter { it.isFile }
    }

    private fun found(): Set<String> {
        val out = sortedSetOf<String>()
        for (f in sources()) {
            var name: String? = null
            for (l in f.readLines()) {
                start.find(l)?.let { name = it.groupValues[1] }
                val own = start.containsMatchIn(l) || Regex("""^ {4}(?:private |internal |override )*va[lr] """).containsMatchIn(l)
                if (name != null && own && state.containsMatchIn(l)) out += name!!
                if (l.startsWith("}") || start.containsMatchIn(l) && l.trimEnd().endsWith("}")) name = null
            }
        }
        return out
    }

    @Test fun `semua objek berstate dibuat sebelum jendela`() {
        val list = Regex("""listOf\(([\s\S]*?)\n {8}\)""").find(File(root, "desktop/src/main/kotlin/com/ninonime/desktop/boot/States.kt").readText())!!.groupValues[1]
        val listed = list.lines().filterNot { it.trim().startsWith("//") }.joinToString(" ").split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSortedSet()
        val found = found()
        assertTrue(found.size > 30, "pemindainya tidak menemukan apa-apa")
        assertEquals<Set<String>>(emptySet(), found - listed, "belum terdaftar di States")
    }
}
