package io.github.thewolf1724.mia.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.thewolf1724.mia.ui.icons.MiaIcons
import io.github.thewolf1724.mia.ui.icons.IconRefs
import io.github.thewolf1724.mia.core.*

@Composable
fun CategoriesScreen(onBack: () -> Unit) {
    val reauth = rememberReauth()
    val context = LocalContext.current
    val repo = rememberRepo()
    val categories by repo.categories.collectAsStateWithLifecycle(emptyList())
    val options by repo.options.collectAsStateWithLifecycle(emptyList())
    var open by rememberSaveable { mutableStateOf<Long?>(null) }
    var editCategory by remember { mutableStateOf<Category?>(null) }
    var editOption by remember { mutableStateOf<Option?>(null) }
    var deleteCategory by remember { mutableStateOf<Category?>(null) }
    var deleteOption by remember { mutableStateOf<Option?>(null) }

    Page("Categorías y opciones", onBack) {
        Text(
            "Oculta lo que no uses o crea lo tuyo. Lo que viene preconfigurado se puede ocultar, no borrar.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        BigButton("Nueva categoría", icon = Icons.Rounded.Add) {
            editCategory = Category(0, "", IconRefs.encode("x_tag"), Kind.CHIPS, position = (categories.maxOfOrNull { it.position } ?: 0) + 1)
        }
        categories.sortedBy { it.position }.forEach { category ->
            val own = options.filter { it.categoryId == category.id }
            val isOpen = open == category.id
            Surface(Modifier.fillMaxWidth().animateContentSize(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Column {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 68.dp)
                            .then(if (category.kind == Kind.CHIPS) Modifier.clickable(onClickLabel = if (isOpen) "Cerrar opciones" else "Ver opciones") {
                                open = if (isOpen) null else category.id
                            } else Modifier)
                            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CategoryBadge(category, dimmed = category.hidden)
                        Column(Modifier.weight(1f)) {
                            Text(category.name, style = MaterialTheme.typography.titleMedium,
                                color = if (category.hidden) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                            Text(
                                (if (category.kind == Kind.CHIPS) "${own.count { !it.hidden }} opciones" else category.kind.label) +
                                    if (category.hidden) " · oculta" else "",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(!category.hidden, { show -> context.write { saveCategory(category.copy(hidden = !show)) } },
                            Modifier.semantics { contentDescription = "Mostrar ${category.name} en el registro" })
                        if (category.kind == Kind.CHIPS) Icon(if (isOpen) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
                    }
                    if (isOpen || category.kind != Kind.CHIPS) Row(Modifier.padding(start = 12.dp, bottom = 4.dp)) {
                        TextButton({ editCategory = category }) {
                            Icon(Icons.Rounded.Edit, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Editar")
                        }
                        if (!category.builtin) TextButton({ deleteCategory = category },
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                            Icon(Icons.Rounded.Delete, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Borrar")
                        }
                    }
                    if (isOpen) Column(Modifier.padding(bottom = 12.dp)) {
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                        own.forEach { option ->
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 20.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(option.icon, null, Modifier.padding(end = 12.dp).size(24.dp),
                                    if (option.hidden) MaterialTheme.colorScheme.outline else category.tint().second)
                                Text(
                                    option.name, Modifier.weight(1f),
                                    color = if (option.hidden) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                    textDecoration = if (option.hidden) TextDecoration.LineThrough else null,
                                )
                                IconButton({ context.write { saveOption(option.copy(hidden = !option.hidden)) } }) {
                                    Icon(
                                        if (option.hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        if (option.hidden) "Mostrar ${option.name}" else "Ocultar ${option.name}",
                                    )
                                }
                                IconButton({ editOption = option }) { Icon(Icons.Rounded.Edit, "Editar ${option.name}") }
                                if (!option.builtin) IconButton({ deleteOption = option }) {
                                    Icon(Icons.Rounded.Delete, "Borrar ${option.name}", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                        TextButton({ editOption = Option(0, category.id, "", IconRefs.encode("x_star")) }, Modifier.padding(start = 8.dp)) {
                            Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Nueva opción")
                        }
                    }
                }
            }
        }
    }

    editCategory?.let { c ->
        EditItemDialog(
            if (c.id == 0L) "Nueva categoría" else "Editar categoría", c.name, IconRefs.forCategory(c),
            kind = c.kind, unit = c.unit, chooseKind = c.id == 0L, onDismiss = { editCategory = null },
        ) { name, emoji, kind, unit ->
            context.write { saveCategory(c.copy(name = name, emoji = emoji, kind = kind, unit = unit)) }
        }
    }
    editOption?.let { o ->
        EditItemDialog(if (o.id == 0L) "Nueva opción" else "Editar opción", o.name, IconRefs.forOption(o), onDismiss = { editOption = null }) { name, emoji, _, _ ->
            context.write { saveOption(o.copy(name = name, emoji = emoji)) }
        }
    }
    deleteCategory?.let { c ->
        ConfirmDialog("¿Borrar «${c.name}»?", "Se borrarán también todos sus registros.", "Borrar", { deleteCategory = null }) {
            reauth("Borrar «${c.name}» y sus registros") { context.write { deleteCategory(c.id) } }
        }
    }
    deleteOption?.let { o ->
        ConfirmDialog("¿Borrar «${o.name}»?", "Se borrarán también sus registros.", "Borrar", { deleteOption = null }) {
            reauth("Borrar «${o.name}» y sus registros") { context.write { deleteOption(o.id) } }
        }
    }
}
