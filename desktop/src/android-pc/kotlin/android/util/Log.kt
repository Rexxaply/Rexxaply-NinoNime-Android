package android.util

/** Catatan hanya keluar bila dijalankan dengan -Dninonime.log=1 (tidak pernah ditulis ke berkas). */
object Log {
    private val on = System.getProperty("ninonime.log") == "1"
    private fun out(tag: String, msg: String): Int { if (on) println("$tag: $msg"); return 0 }
    fun d(tag: String, msg: String) = out(tag, msg)
    fun i(tag: String, msg: String) = out(tag, msg)
    fun w(tag: String, msg: String, t: Throwable? = null) = out(tag, msg + (t?.let { " $it" } ?: ""))
    fun e(tag: String, msg: String, t: Throwable? = null) = out(tag, msg + (t?.let { " $it" } ?: ""))
}
