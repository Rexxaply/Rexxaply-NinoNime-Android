package com.ninonime.desktop.ui.link

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.ninonime.desktop.link.Link
import com.ninonime.desktop.link.LinkPhone
import com.ninonime.desktop.platform.Startup
import com.ninonime.desktop.shell.Background
import kotlinx.coroutines.delay

/** Semua yang tampil di halaman Hubungkan HP. */
class PhoneView(
    val name: String, val state: Link.State, val code: String, val leftSec: Int, val phones: List<LinkPhone>, val active: Boolean,
    val full: Boolean, val quiet: Boolean, val startup: Boolean, val canStartup: Boolean,
)

interface PhoneEvents {
    fun enable(on: Boolean)
    fun full(on: Boolean)
    fun quiet(on: Boolean)
    fun startup(on: Boolean)
    fun forget(p: LinkPhone)
}

@Composable
fun PhoneScreen() {
    DisposableEffect(Link.enabled) { Link.showCode(Link.enabled); onDispose { Link.showCode(false) } }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(500); now = System.currentTimeMillis() } }
    var quiet by remember { mutableStateOf(Background.on) }
    var startup by remember { mutableStateOf(Startup.on) }
    PhoneContent(
        PhoneView(Link.name, Link.state, Link.code, ((Link.codeEnd - now) / 1000).toInt().coerceAtLeast(0), Link.known, Link.active(now), Link.full, quiet, startup, Startup.available),
        object : PhoneEvents {
            override fun enable(on: Boolean) = Link.enable(on)
            override fun full(on: Boolean) = Link.chooseFull(on)
            override fun quiet(on: Boolean) { Background.on = on; quiet = Background.on }
            override fun startup(on: Boolean) { Startup.set(on); startup = Startup.on; if (on) { Background.on = true; quiet = Background.on } }
            override fun forget(p: LinkPhone) = Link.forget(p)
        },
    )
}
