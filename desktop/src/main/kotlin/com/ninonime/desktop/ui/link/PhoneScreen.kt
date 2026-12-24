package com.ninonime.desktop.ui.link

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.ninonime.app.data.Account
import com.ninonime.desktop.link.Link
import com.ninonime.desktop.link.LinkPhone
import com.ninonime.desktop.platform.Startup
import com.ninonime.desktop.shell.Background
import kotlinx.coroutines.delay

/** Semua yang tampil di halaman Hubungkan HP. */
class PhoneView(
    val name: String, val state: Link.State, val code: String, val leftSec: Int, val phones: List<LinkPhone>, val active: Boolean,
    val full: Boolean, val quiet: Boolean, val startup: Boolean, val canStartup: Boolean,
    /** Nama akun di PC ini, kapan HP terakhir memakainya (0 = belum pernah), dan apakah kode untuk HP lain sedang dibuka. */
    val who: String = "", val seenAt: Long = 0, val adding: Boolean = false,
)

interface PhoneEvents {
    fun enable(on: Boolean)
    fun full(on: Boolean)
    fun quiet(on: Boolean)
    fun startup(on: Boolean)
    fun forget(p: LinkPhone)
    fun add(open: Boolean) {}
}

@Composable
fun PhoneScreen() {
    var adding by remember { mutableStateOf(false) }
    // kode hanya dibuat selagi memang ditampilkan: sudah ada HP yang tersambung = tidak ada kode yang bisa dipakai orang lain
    val need = Link.enabled && (adding || Link.known.isEmpty())
    DisposableEffect(need) { Link.showCode(need); onDispose { Link.showCode(false) } }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(500); now = System.currentTimeMillis() } }
    var quiet by remember { mutableStateOf(Background.on) }
    var startup by remember { mutableStateOf(Startup.on) }
    PhoneContent(
        PhoneView(Link.name, Link.state, Link.code, ((Link.codeEnd - now) / 1000).toInt().coerceAtLeast(0), Link.known, Link.active(now), Link.full, quiet, startup, Startup.available, Account.displayName, Link.lastSeen, adding),
        object : PhoneEvents {
            override fun enable(on: Boolean) = Link.enable(on)
            override fun full(on: Boolean) = Link.chooseFull(on)
            override fun quiet(on: Boolean) { Background.on = on; quiet = Background.on }
            override fun startup(on: Boolean) { Startup.set(on); startup = Startup.on; if (on) { Background.on = true; quiet = Background.on } }
            override fun forget(p: LinkPhone) = Link.forget(p)
            override fun add(open: Boolean) { adding = open }
        },
    )
}
