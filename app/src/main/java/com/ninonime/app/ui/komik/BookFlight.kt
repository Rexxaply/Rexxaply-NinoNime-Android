package com.ninonime.app.ui.komik

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.komik.BookBox
import com.ninonime.app.data.komik.BookDesk
import com.ninonime.app.data.komik.BookMotion
import com.ninonime.app.data.komik.ComicEnter
import kotlin.math.roundToInt

/* Membuka komik dari rak Manga di Beranda Ninokuu seperti membuka buku, dan menutupnya kembali saat pulang. Hitungannya di data/komik/BookMotion.kt.
   Berkas ini juga dipakai PC (bersama.txt), jadi tanpa pustaka Android.
   Kemajuannya menumpang transisi halaman (NavHost di HP, AnimatedContent di PC), bukan pengatur waktu sendiri: Kembali di tengah jalan membalik animasinya dari posisi itu juga. */

/** Hanya disediakan Beranda Ninokuu; di layar lain [bookCover] tidak berbuat apa-apa. */
val LocalBooks = staticCompositionLocalOf<BookShelf?> { null }

private val PAPER = Color(0xFF0B1018)
private val INSIDE = Color(0xFF1C2533)
private val BookEase = CubicBezierEasing(.32f, .14f, .3f, 1f)

internal class BookSpot {
    var key = ""
    var radius = 0.dp
    var art: @Composable (Modifier) -> Unit = {}
    var at: LayoutCoordinates? = null

    /** Letak sampul di layar, utuh walau sebagiannya tertutup tepi; null = tidak terlihat. */
    fun box(): BookBox? {
        val c = at?.takeIf { it.isAttached } ?: return null
        val a = c.localToWindow(Offset.Zero); val b = c.localToWindow(Offset(c.size.width.toFloat(), c.size.height.toFloat()))
        val screen = c.findRootCoordinates().size
        return BookBox(a.x, a.y, b.x - a.x, b.y - a.y).takeIf { it.meets(screen.width.toFloat(), screen.height.toFloat()) }
    }
}

/** Satu buku yang dibuka, beserta kartu asalnya. */
class BookFlight internal constructor(internal val key: String, from: BookBox, internal val radius: Dp, internal val art: @Composable (Modifier) -> Unit) {
    internal var card by mutableStateOf(from)
    internal var screen: IntSize? = null
    internal var opened = false
    /** Kartu asalnya sudah tidak ada: halamannya memudar saja. */
    internal var lost by mutableStateOf(false)
}

/** [still] = animasi dimatikan di setelan perangkatnya. */
class BookShelf(val still: () -> Boolean = { false }) {
    private val spots = mutableListOf<BookSpot>()
    internal var touch = Offset.Zero
    private val desk = BookDesk<BookFlight>()
    /** Ketukan ini datang dari rak Manga. Rak lain memakai transisi memudar. */
    internal var asBook by desk::asBook

    /** Pindah ke Info lewat [go], yang mengembalikan id halaman barunya. */
    fun open(src: String, id: String, go: () -> String?) = desk.open({ if (still()) null else find("$src|$id") }, go)

    private fun find(key: String): BookFlight? {
        val near = spots.filter { it.key == key }.mapNotNull { s -> s.box()?.let { s to it } }
        val (spot, box) = near[BookMotion.pick(near.map { it.second }, touch.x, touch.y) ?: return null]
        return BookFlight(key, box, spot.radius, spot.art)
    }

    fun of(entry: String): BookFlight? = desk.of(entry)
    fun enter(entry: String, fromHome: Boolean): ComicEnter = desk.enter(entry, still(), fromHome)

    internal fun land(f: BookFlight, sameScreen: Boolean) {
        val to = BookMotion.landing(f.card, sameScreen, spots.filter { it.key == f.key }.mapNotNull { it.box() }, spots.any { it.box() != null })
        if (to == null) f.lost = true else f.card = to
    }

    internal fun put(s: BookSpot) { spots += s }
    internal fun drop(s: BookSpot) { spots -= s }
}

/** Membungkus Beranda Ninokuu: mencatat letak jari, supaya sampul yang diketuk yang membuka. */
@Composable
fun BookShelfHost(books: BookShelf, content: @Composable () -> Unit) {
    val me = remember { arrayOfNulls<LayoutCoordinates>(1) }
    Box(
        Modifier.fillMaxSize().onPlaced { me[0] = it }.pointerInput(books) {
            awaitPointerEventScope {
                while (true) {
                    val down = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.changedToDownIgnoreConsumed() } ?: continue
                    me[0]?.takeIf { it.isAttached }?.let { books.touch = it.localToWindow(down.position) }
                }
            }
        },
    ) { CompositionLocalProvider(LocalBooks provides books, content = content) }
}

/** Pasang di bingkai sampul: menandainya sebagai sampul buku yang bisa dibuka. [art] menggambar sampulnya memenuhi tempat yang diberi. */
@Composable
internal fun Modifier.bookCover(src: String, id: String, radius: Dp, art: @Composable (Modifier) -> Unit): Modifier {
    val books = LocalBooks.current ?: return this
    val spot = remember(books) { BookSpot() }
    spot.key = "$src|$id"; spot.radius = radius; spot.art = art
    DisposableEffect(books, spot) { books.put(spot); onDispose { books.drop(spot) } }
    return onPlaced { spot.at = it }
}

private data class BookClip(val w: Float, val h: Float, val r: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = Outline.Rounded(RoundRect(0f, 0f, w, h, CornerRadius(r)))
}

private val SPINE = Brush.horizontalGradient(0f to Color(0x59000000), .03f to Color(0x1FFFFFFF), .06f to Color(0x33000000), .1f to Color.Transparent)

/** Isi halaman Info komik. [flight] null = dibuka dari tempat lain, tampil biasa. [toHome] = halaman ini sedang pulang ke Beranda. */
@OptIn(ExperimentalAnimationApi::class)
@Composable
fun AnimatedVisibilityScope.BookPage(books: BookShelf, flight: BookFlight?, toHome: () -> Boolean, content: @Composable () -> Unit) {
    if (flight == null) { content(); return }
    val closing = transition.targetState == EnterExitState.PostExit && toHome()
    // pergi ke pembaca lalu kembali tidak memutar animasinya lagi: di luar buka dan tutup nilainya tetap 1
    val v = transition.animateFloat({ tween(if (targetState == EnterExitState.PostExit) BookMotion.CLOSE_MS else BookMotion.OPEN_MS, easing = BookEase) }, label = "buku") {
        when (it) {
            EnterExitState.PreEnter -> if (flight.opened) 1f else 0f
            EnterExitState.Visible -> 1f
            EnterExitState.PostExit -> if (closing) 0f else 1f
        }
    }
    val moving = transition.currentState != transition.targetState && (closing || !flight.opened)
    var origin by remember { mutableStateOf(Offset.Zero) }
    var full by remember { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(transition.currentState) { if (transition.currentState == EnterExitState.Visible) flight.opened = true }
    LaunchedEffect(closing) {
        if (!closing) return@LaunchedEffect
        withFrameNanos { }          // Beranda di bawahnya sudah tertata lagi
        books.land(flight, flight.screen == full)
    }
    // layar berputar selagi Info terbuka: letak kartunya sudah tidak berlaku
    val soft = { flight.lost || (flight.screen != null && flight.screen != full) }
    fun box(w: Float, h: Float) = BookMotion.box(flight.card.let { it.copy(left = it.left - origin.x, top = it.top - origin.y) }, w, h, v.value)

    Box(
        Modifier.fillMaxSize().onPlaced {
            origin = it.positionInWindow(); full = it.size
            if (flight.screen == null) flight.screen = it.size
        }.drawBehind {
            val k = v.value
            if (k >= 1f || soft()) return@drawBehind
            drawRect(PAPER.copy(alpha = .7f * k))
            val b = box(size.width, size.height)
            drawRoundRect(PAPER.copy(alpha = BookMotion.paperAlpha(k)), Offset(b.left, b.top), Size(b.width, b.height), CornerRadius(flight.radius.toPx() * (1f - k)))
        },
    ) {
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                val k = v.value
                if (k >= 1f) return@graphicsLayer
                if (soft()) { alpha = k; scaleX = .94f + .06f * k; scaleY = scaleX; return@graphicsLayer }
                val b = box(size.width, size.height)
                val s = BookMotion.pageScale(b, size.width, size.height).coerceAtLeast(.01f)
                transformOrigin = TransformOrigin(0f, 0f)
                translationX = b.left; translationY = b.top; scaleX = s; scaleY = s
                alpha = BookMotion.pageAlpha(k)
                shape = BookClip(b.width / s, b.height / s, flight.radius.toPx() * (1f - k) / s); clip = true
            }.background(PAPER).drawWithContent {          // halaman PC tidak punya latar sendiri
                drawContent()
                if (v.value < 1f && !soft()) drawRect(Color.Black.copy(alpha = .4f * (1f - v.value)))          // bayangan sampul di atas halamannya
            },
        ) { content() }
        // tetap terpasang selama Info terbuka supaya gambarnya sudah siap saat menutup; tidak digambar selagi terbuka penuh
        Box(
            Modifier.layout { m, c ->
                val b = box(c.maxWidth.toFloat(), c.maxHeight.toFloat())
                val p = m.measure(Constraints.fixed(b.width.roundToInt().coerceAtLeast(1), b.height.roundToInt().coerceAtLeast(1)))
                layout(c.maxWidth, c.maxHeight) { val at = box(c.maxWidth.toFloat(), c.maxHeight.toFloat()); p.place(at.left.roundToInt(), at.top.roundToInt()) }
            }.graphicsLayer {
                val k = v.value
                alpha = if (k >= 1f || soft()) 0f else BookMotion.coverAlpha(k)
                transformOrigin = TransformOrigin(0f, .5f)
                rotationY = BookMotion.angle(k)
                cameraDistance = BookMotion.camera(size.width)
                shape = BookClip(size.width, size.height, flight.radius.toPx() * (1f - k)); clip = true
            }.drawWithContent {
                val k = v.value
                if (BookMotion.facing(k)) { drawContent(); drawRect(SPINE); drawRect(Color.Black.copy(alpha = .45f * (BookMotion.angle(k) / -90f).coerceIn(0f, 1f))) }
                else drawRect(INSIDE)          // bagian dalam sampul
            }.background(INSIDE),
        ) { flight.art(Modifier.fillMaxSize()) }
        // selama bukunya bergerak, ketukan tidak menembus ke Beranda atau ke tombol yang masih mengecil
        if (moving) Box(Modifier.fillMaxSize().pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } })
    }
}
