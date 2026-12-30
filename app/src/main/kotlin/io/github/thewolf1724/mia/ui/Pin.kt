package io.github.thewolf1724.mia.ui

import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.thewolf1724.mia.security.AppPin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
private fun DigitsField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value, { new -> onChange(new.filter(Char::isDigit).take(16)) }, Modifier.fillMaxWidth(), label = { Text(label) },
        singleLine = true, visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
    )
}

/** Pide el PIN de MIA y frena los intentos repetidos. */
@Composable
fun PinPrompt(stored: String, button: String, onSuccess: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var wait by remember { mutableIntStateOf(AppPin.waitSeconds(context)) }
    LaunchedEffect(wait > 0) { while (wait > 0) { delay(500); wait = AppPin.waitSeconds(context) } }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        DigitsField("PIN de MIA", pin) { pin = it; wrong = false }
        val announce = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        if (wait > 0) Text("Demasiados intentos. Espera $wait s.", announce, color = MaterialTheme.colorScheme.error)
        else if (wrong) Text("PIN incorrecto", announce, color = MaterialTheme.colorScheme.error)
        Button(
            {
                busy = true
                scope.launch {
                    val ok = withContext(Dispatchers.Default) { AppPin.matches(pin.toCharArray(), stored) }
                    busy = false
                    pin = ""
                    if (ok) { AppPin.succeeded(context); onSuccess() } else { AppPin.failed(context); wrong = true; wait = AppPin.waitSeconds(context) }
                }
            },
            enabled = !busy && wait == 0 && pin.length >= AppPin.MIN_DIGITS,
        ) { Text(button) }
    }
}

@Composable
fun NewPinDialog(onDismiss: () -> Unit, onSet: (CharArray) -> Unit) {
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("PIN propio de MIA") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Al menos ${AppPin.MIN_DIGITS} cifras, distintas del PIN del móvil. Si lo olvidas no se puede recuperar: " +
                    "habría que borrar los datos de la app y restaurar una copia de seguridad. Haz una copia antes si no la tienes.")
                DigitsField("PIN nuevo", first) { first = it }
                DigitsField("Repítelo", second) { second = it }
                if (second.isNotEmpty() && first != second) Text("No coinciden", color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton({ onSet(first.toCharArray()) }, enabled = first.length >= AppPin.MIN_DIGITS && first == second) { Text("Guardar") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancelar") } },
    )
}

/** Diálogo de la reautenticación con PIN propio; vive en la raíz. */
@Composable
fun PinRequestDialog(stored: String) {
    val (title, action) = Session.pinRequest ?: return
    AlertDialog(
        onDismissRequest = { Session.pinRequest = null },
        title = { Text(title) },
        text = { PinPrompt(stored, "Continuar") { Session.pinRequest = null; action() } },
        confirmButton = {},
        dismissButton = { TextButton({ Session.pinRequest = null }) { Text("Cancelar") } },
    )
}
