package io.github.thewolf1724.mia.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.thewolf1724.mia.core.Category
import io.github.thewolf1724.mia.core.Keys
import io.github.thewolf1724.mia.core.Option
import io.github.thewolf1724.mia.ui.icons.IconRefs
import io.github.thewolf1724.mia.ui.icons.MiaIcons
import io.github.thewolf1724.mia.engine.Mode

/*
 * Iconografía: Material Symbols «Rounded» (Apache 2.0) para navegación y acciones; iconos propios de MIA
 * (design/iconos/, ui/icons/) para todo lo que se registra: categorías y opciones, preconfiguradas o creadas.
 * No se muestran emojis en ningún sitio.
 */

/** Icono propio de la categoría (por clave, por la elección de la persona o genérico según su tipo). */
val Category.icon: ImageVector get() = MiaIcons.vector(IconRefs.forCategory(this))

/** Icono propio de la opción. */
val Option.icon: ImageVector get() = MiaIcons.vector(IconRefs.forOption(this))

val Mode.icon: ImageVector
    get() = when (this) {
        Mode.CYCLE -> Icons.Rounded.Autorenew
        Mode.TRYING -> Icons.Rounded.Spa
        Mode.PREGNANCY -> Icons.Rounded.PregnantWoman
        Mode.POSTPARTUM -> Icons.Rounded.ChildCare
        Mode.PERIMENOPAUSE -> Icons.Rounded.WbTwilight
        Mode.HORMONAL_CONTRACEPTION -> Icons.Rounded.Medication
    }

val Mode.hint: String
    get() = when (this) {
        Mode.CYCLE -> "Previsión de la regla y de tus fases"
        Mode.TRYING -> "Como seguir el ciclo, con la ventana fértil estimada a la vista"
        Mode.PREGNANCY -> "Previsiones en pausa y semanas de embarazo"
        Mode.POSTPARTUM -> "Sin previsión de regla mientras el ciclo se reajusta"
        Mode.PERIMENOPAUSE -> "Ciclos más variables, márgenes amplios"
        Mode.HORMONAL_CONTRACEPTION -> "Sin cálculo de ovulación ni de ventana fértil"
    }

/** Pareja de colores (fondo, contenido) para el distintivo de cada categoría: variedad sin perder la paleta. */
@Composable
@ReadOnlyComposable
fun Category.tint(): Pair<Color, Color> {
    val c: ColorScheme = MaterialTheme.colorScheme
    val cycle = LocalCycleColors.current
    return when (key) {
        Keys.FLOW, "period_products" -> cycle.periodSoft to cycle.onPeriodSoft
        Keys.SYMPTOMS, "digestion", "medication" -> c.secondaryContainer to c.onSecondaryContainer
        Keys.MOOD, "sex", "skin", "energy" -> c.primaryContainer to c.onPrimaryContainer
        "discharge", Keys.LH_TEST, "pregnancy_test", "activity", Keys.WATER -> cycle.fertile to cycle.onFertile
        else -> cycle.luteal to cycle.onLuteal
    }
}

/** Distintivo de categoría: círculo de color de la paleta con su icono propio. */
@Composable
fun CategoryBadge(category: Category, dimmed: Boolean = false) {
    val (container, content) = if (dimmed) MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurfaceVariant
    else category.tint()
    IconBadge(category.icon, container, content)
}
