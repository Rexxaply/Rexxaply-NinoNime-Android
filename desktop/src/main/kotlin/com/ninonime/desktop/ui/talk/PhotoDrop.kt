package com.ninonime.desktop.ui.talk

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.awtTransferable
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.desktop.social.Photos
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.common.Toasts
import java.awt.dnd.DnDConstants
import java.awt.dnd.DropTargetDropEvent

/** Foto bisa diseret dari Explorer lalu dilepas di sini. [onOver] = sedang ada yang diseret tepat di atasnya. */
@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
internal fun Modifier.photoDrop(intake: PhotoIntake, onOver: (Boolean) -> Unit): Modifier {
    val over by rememberUpdatedState(onOver)
    val target = remember(intake) {
        object : DragAndDropTarget {
            override fun onEntered(event: DragAndDropEvent) = over(true)
            override fun onExited(event: DragAndDropEvent) = over(false)
            override fun onEnded(event: DragAndDropEvent) = over(false)
            override fun onDrop(event: DragAndDropEvent): Boolean {
                over(false)
                // dijawab "disalin": bawaan Compose bisa menjawab "dipindahkan", dan Explorer boleh menghapus berkas aslinya
                runCatching { (event.nativeEvent as DropTargetDropEvent).acceptDrop(DnDConstants.ACTION_COPY) }
                val work = Photos.dropped(event.awtTransferable)
                if (work == null) Toasts.show("Itu bukan foto. Pakai JPG, PNG, WebP, GIF, atau BMP.") else intake.take(work)
                return work != null
            }
        }
    }
    return dragAndDropTarget({ Photos.droppable(it.awtTransferable) }, target)
}

/** Penanda di atas tempat melepas foto. */
@Composable
internal fun BoxScope.DropHint(show: Boolean) = AnimatedVisibility(show, Modifier.matchParentSize(), enter = fadeIn(), exit = fadeOut()) {
    Column(
        Modifier.fillMaxSize().background(Nn.Bg.copy(alpha = .9f)).padding(14.dp).drawBehind {
            drawRoundRect(Nn.Gold, cornerRadius = CornerRadius(20.dp.toPx()), style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 8.dp.toPx()))))
        }.padding(20.dp),
        Arrangement.spacedBy(8.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
    ) {
        Ic("image", size = 38.dp, tint = Nn.Gold)
        Text("Lepas foto di sini", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text("Satu foto tiap pesan, paling besar 30 MB", fontSize = 13.5.sp, color = Nn.Soft, textAlign = TextAlign.Center)
    }
}
