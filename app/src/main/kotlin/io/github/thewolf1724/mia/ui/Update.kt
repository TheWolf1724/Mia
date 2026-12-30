package io.github.thewolf1724.mia.ui

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.thewolf1724.mia.update.Updater

/** Aviso de versión nueva; no ocupa sitio si no hay nada que contar. */
@Composable
fun UpdateCard() {
    val context = LocalContext.current
    val info = Updater.available ?: return
    Section("MIA ${info.versionName} disponible", Icons.Rounded.SystemUpdate, MaterialTheme.colorScheme.secondaryContainer) {
        if (info.notes.isNotBlank()) Text(info.notes, color = MaterialTheme.colorScheme.onSecondaryContainer)
        Updater.message?.let { Text(it, color = MaterialTheme.colorScheme.onSecondaryContainer) }
        if (Updater.busy) LinearProgressIndicator()
        Button({ Updater.install(context) }, Modifier.heightIn(min = 48.dp), enabled = !Updater.busy) { Text("Actualizar") }
    }
}
