package com.ninonime.app.ui.komik

import com.ninonime.app.data.komik.KomikLibrary
import com.ninonime.desktop.komik.Comics

/** Dipanggil saat keluar atau berganti akun: simpanan Ninokuu milik akun sebelumnya dibuang. */
object KomikCache { fun clear() { KomikLibrary.clear(); Comics.clear() } }
