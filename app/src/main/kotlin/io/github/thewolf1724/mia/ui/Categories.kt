package io.github.thewolf1724.mia.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.thewolf1724.mia.core.*

private val Kind.label get() = when (this) {
    Kind.CHIPS -> "Opciones para marcar"
    Kind.NUMBER -> "Un número"
    Kind.COUNTER -> "Contador"
    Kind.TEXT -> "Texto libre"
}

@Composable
fun CategoriesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val repo = rememberRepo()
    val categories by repo.categories.collectAsStateWithLifecycle(emptyList())
    val options by repo.options.collectAsStateWithLifecycle(emptyList())
    var open by rememberSaveable { mutableStateOf<Long?>(null) }
    var editCategory by remember { mutableStateOf<Category?>(null) }
    var editOption by remember { mutableStateOf<Option?>(null) }
    var deleteCategory by remember { mutableStateOf<Category?>(null) }
    var deleteOption by remember { mutableStateOf<Option?>(null) }

    Page("Personalizar", onBack) {
        Text("Oculta lo que no uses o crea lo tuyo. Lo que viene preconfigurado se puede ocultar, no borrar.")
        Button({ editCategory = Category(0, "", "⭐", Kind.CHIPS, position = (categories.maxOfOrNull { it.position } ?: 0) + 1) }) {
            Text("➕ Nueva categoría")
        }
        categories.sortedBy { it.position }.forEach { category ->
            Section {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${category.emoji} ${category.name}", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    IconButton({ editCategory = category }) { Icon(Icons.Filled.Edit, "Editar ${category.name}") }
                    if (!category.builtin) IconButton({ deleteCategory = category }) { Icon(Icons.Filled.Delete, "Borrar ${category.name}") }
                }
                SwitchRow("Mostrar en el registro", !category.hidden) { show -> context.write { saveCategory(category.copy(hidden = !show)) } }
                if (category.kind == Kind.CHIPS) {
                    TextButton({ open = if (open == category.id) null else category.id }) {
                        Text(if (open == category.id) "Cerrar opciones" else "Ver opciones")
                    }
                    if (open == category.id) {
                        options.filter { it.categoryId == category.id }.forEach { option ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${option.emoji} ${option.name}" + if (option.hidden) " (oculta)" else "", Modifier.weight(1f))
                                IconButton({ context.write { saveOption(option.copy(hidden = !option.hidden)) } }) {
                                    Icon(
                                        if (option.hidden) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                        if (option.hidden) "Mostrar ${option.name}" else "Ocultar ${option.name}",
                                    )
                                }
                                IconButton({ editOption = option }) { Icon(Icons.Filled.Edit, "Editar ${option.name}") }
                                if (!option.builtin) IconButton({ deleteOption = option }) { Icon(Icons.Filled.Delete, "Borrar ${option.name}") }
                            }
                        }
                        OutlinedButton({ editOption = Option(0, category.id, "", "🔹") }) { Text("➕ Nueva opción") }
                    }
                }
            }
        }
    }

    editCategory?.let { c ->
        EditDialog(
            if (c.id == 0L) "Nueva categoría" else "Editar categoría", c.name, c.emoji,
            kind = c.kind, unit = c.unit, chooseKind = c.id == 0L, onDismiss = { editCategory = null },
        ) { name, emoji, kind, unit ->
            context.write { saveCategory(c.copy(name = name, emoji = emoji, kind = kind, unit = unit)) }
        }
    }
    editOption?.let { o ->
        EditDialog(if (o.id == 0L) "Nueva opción" else "Editar opción", o.name, o.emoji, onDismiss = { editOption = null }) { name, emoji, _, _ ->
            context.write { saveOption(o.copy(name = name, emoji = emoji)) }
        }
    }
    deleteCategory?.let { c ->
        ConfirmDialog("¿Borrar «${c.name}»?", "Se borrarán también todos sus registros.", "Borrar", { deleteCategory = null }) {
            context.write { deleteCategory(c.id) }
        }
    }
    deleteOption?.let { o ->
        ConfirmDialog("¿Borrar «${o.name}»?", "Se borrarán también sus registros.", "Borrar", { deleteOption = null }) {
            context.write { deleteOption(o.id) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditDialog(
    title: String, name: String, emoji: String, kind: Kind? = null, unit: String = "", chooseKind: Boolean = false,
    onDismiss: () -> Unit, onSave: (String, String, Kind, String) -> Unit,
) {
    var n by remember { mutableStateOf(name) }
    var e by remember { mutableStateOf(emoji) }
    var k by remember { mutableStateOf(kind ?: Kind.CHIPS) }
    var u by remember { mutableStateOf(unit) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(n, { n = it.take(40) }, label = { Text("Nombre") }, singleLine = true)
                OutlinedTextField(e, { e = it.take(8) }, label = { Text("Emoji") }, singleLine = true)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("⭐", "💊", "🤕", "😴", "🏃", "☕", "💇", "🩹").forEach { s ->
                        FilterChip(e == s, { e = s }, { Text(s) })
                    }
                }
                if (chooseKind) {
                    Text("Tipo")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Kind.entries.forEach { option -> FilterChip(k == option, { k = option }, { Text(option.label) }) }
                    }
                }
                if (kind != null && (k == Kind.NUMBER || k == Kind.COUNTER)) {
                    OutlinedTextField(u, { u = it.take(10) }, label = { Text("Unidad (opcional)") }, singleLine = true)
                }
            }
        },
        confirmButton = {
            TextButton({ onSave(n.trim(), e.trim(), k, u.trim()); onDismiss() }, enabled = n.isNotBlank()) { Text("Guardar") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancelar") } },
    )
}
