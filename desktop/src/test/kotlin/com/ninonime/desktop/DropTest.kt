package com.ninonime.desktop

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.ninonime.desktop.social.Photos
import com.ninonime.desktop.ui.chat.DotsSpot
import com.ninonime.desktop.ui.chat.dotsAt
import com.ninonime.desktop.ui.common.MenuSpot
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.UnsupportedFlavorException
import java.awt.image.BufferedImage
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Melepas foto ke chat, dan letak menu pesan. */
class DropTest {
    private class Bawaan(private val flavor: DataFlavor, private val isi: Any) : Transferable {
        override fun getTransferDataFlavors() = arrayOf(flavor)
        override fun isDataFlavorSupported(f: DataFlavor) = f == flavor
        override fun getTransferData(f: DataFlavor): Any = if (f == flavor) isi else throw UnsupportedFlavorException(f)
    }
    private fun berkas(vararg n: String) = Bawaan(DataFlavor.javaFileListFlavor, n.map(::File))

    @Test fun yangDilepas() {
        assertTrue(Photos.droppable(berkas("a.png"))); assertFalse(Photos.droppable(StringSelection("halo")))
        assertNotNull(Photos.dropped(berkas("FOTO.JPG"))); assertNotNull(Photos.dropped(berkas("catatan.txt", "b.webp")))
        assertNull(Photos.dropped(berkas("catatan.txt"))); assertNull(Photos.dropped(berkas())); assertNull(Photos.dropped(StringSelection("halo")))
        // tangkapan layar tidak punya berkas
        assertNotNull(Photos.dropped(Bawaan(DataFlavor.imageFlavor, BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB))))
    }

    @Test fun letakMenu() {
        val win = IntSize(400, 600); val menu = IntSize(164, 124)
        fun MenuSpot.at(a: IntRect) = calculatePosition(a, win, LayoutDirection.Ltr, menu)
        assertEquals(IntOffset(100, 176), MenuSpot().at(IntRect(100, 300, 132, 332)))                     // di atas tombolnya
        assertEquals(IntOffset(100, 72), MenuSpot().at(IntRect(100, 40, 132, 72)))                        // tidak muat di atas
        assertEquals(IntOffset(186, 176), MenuSpot(end = true).at(IntRect(318, 300, 350, 332)))
        assertEquals(IntOffset(8, 176), MenuSpot(end = true).at(IntRect(20, 300, 52, 332)))               // tidak keluar jendela
        assertEquals(IntOffset(60, 90), MenuSpot(point = IntOffset(50, 40)).at(IntRect(10, 50, 390, 120)))
        assertEquals(IntOffset(216, 456), MenuSpot(point = IntOffset(370, 30)).at(IntRect(10, 550, 390, 590)))   // pojok kanan bawah
    }

    @Test fun letakTombol() {
        assertEquals(DotsSpot(IntOffset(162, 44), false), dotsAt(IntRect(200, 40, 340, 80), 380, true, 32, 6))
        assertEquals(DotsSpot(IntOffset(186, 44), true), dotsAt(IntRect(40, 40, 180, 80), 380, false, 32, 6))
        // balon selebar panel: di pojok kiri bawah, tidak menutupi tulisan maupun jam
        assertEquals(DotsSpot(IntOffset(10, 108), false), dotsAt(IntRect(4, 40, 340, 140), 380, true, 32, 6))
        assertEquals(DotsSpot(IntOffset(46, 108), false), dotsAt(IntRect(40, 40, 378, 140), 380, false, 32, 6))
    }
}
