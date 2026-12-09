package com.ninonime.desktop.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ninonime.desktop.theme.NinoColors
import kotlinx.coroutines.CancellationException

sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Ready<T>(val value: T) : Load<T>
    data class Failed(val message: String) : Load<Nothing>
}

fun <T> Load<T>.valueOrNull(): T? = (this as? Load.Ready<T>)?.value

/** Jalankan [block] (suspend) dan ulangi tiap [keys] berubah. */
@Composable
fun <T> rememberLoad(vararg keys: Any?, block: suspend () -> T): State<Load<T>> =
    produceState<Load<T>>(Load.Loading, *keys) {
        value = Load.Loading
        value = try {
            Load.Ready(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Load.Failed(e.message ?: "Gagal memuat")
        }
    }

/** Memuat / gagal / kosong / isi — seragam di semua layar. */
@Composable
fun <T> LoadView(
    load: Load<T>,
    emptyTitle: String,
    emptyHint: String = "",
    isEmpty: (T) -> Boolean = { (it as? Collection<*>)?.isEmpty() == true },
    content: @Composable (T) -> Unit,
) {
    when (load) {
        Load.Loading -> Centered {
            CircularProgressIndicator(color = NinoColors.Accent, strokeWidth = 3.dp)
            Text("Memuat…", color = NinoColors.TextMuted, style = MaterialTheme.typography.bodyMedium)
        }
        is Load.Failed -> Centered {
            Text("Gagal memuat", style = MaterialTheme.typography.titleMedium, color = NinoColors.TextPrimary)
            Text(load.message, color = NinoColors.TextMuted, textAlign = TextAlign.Center)
        }
        is Load.Ready -> if (isEmpty(load.value)) EmptyView(emptyTitle, emptyHint) else content(load.value)
    }
}

@Composable
fun EmptyView(title: String, hint: String = "") = Centered {
    Text(title, style = MaterialTheme.typography.titleMedium, color = NinoColors.TextPrimary)
    if (hint.isNotEmpty()) Text(hint, color = NinoColors.TextMuted, textAlign = TextAlign.Center)
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
    }
}
