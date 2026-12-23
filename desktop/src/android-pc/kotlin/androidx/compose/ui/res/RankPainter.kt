package androidx.compose.ui.res

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.painter.Painter
import com.ninonime.app.R

/** Gambar vektor rank milik HP (lihat tugas rankIds di build.gradle.kts). */
@Suppress("DEPRECATION")
@Composable
fun painterResource(id: Int): Painter = painterResource("rank/${R.names[id]}.xml")
