package io.github.thewolf1724.mia.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Text
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.thewolf1724.mia.core.Category
import io.github.thewolf1724.mia.core.Keys
import io.github.thewolf1724.mia.core.Kind
import io.github.thewolf1724.mia.engine.Mode

/*
 * Iconografía: Material Symbols «Rounded» (Apache 2.0, incluidos en material-icons-extended) para toda la
 * navegación, acciones y categorías. Los emojis se quedan solo dentro de las opciones, porque la persona
 * usuaria puede crear las suyas con el emoji que quiera.
 */

/** Icono vectorial de cada categoría preconfigurada; las propias usan uno según su tipo. */
val Category.icon: ImageVector
    get() = when (key) {
        Keys.FLOW -> Icons.Rounded.WaterDrop
        "period_products" -> Icons.Rounded.Inventory2
        Keys.SYMPTOMS -> Icons.Rounded.Healing
        Keys.MOOD -> Icons.Rounded.SentimentSatisfied
        "discharge" -> Icons.Rounded.Opacity
        "sex" -> Icons.Rounded.Favorite
        "digestion" -> Icons.Rounded.Restaurant
        Keys.LH_TEST -> Icons.Rounded.Science
        "pregnancy_test" -> Icons.Rounded.PregnantWoman
        "activity" -> Icons.AutoMirrored.Rounded.DirectionsRun
        "medication" -> Icons.Rounded.Medication
        "sleep" -> Icons.Rounded.Bedtime
        "sleep_hours" -> Icons.Rounded.Hotel
        "energy" -> Icons.Rounded.Bolt
        "skin" -> Icons.Rounded.Face
        "other" -> Icons.Rounded.PushPin
        Keys.WATER -> Icons.Rounded.LocalDrink
        Keys.WEIGHT -> Icons.Rounded.MonitorWeight
        Keys.TEMPERATURE -> Icons.Rounded.Thermostat
        Keys.NOTES -> Icons.Rounded.EditNote
        else -> when (kind) {
            Kind.CHIPS -> Icons.Rounded.Sell
            Kind.NUMBER -> Icons.Rounded.Numbers
            Kind.COUNTER -> Icons.Rounded.AddCircleOutline
            Kind.TEXT -> Icons.AutoMirrored.Rounded.Notes
        }
    }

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

/** Distintivo de categoría: icono vectorial en las preconfiguradas; en las propias, el emoji elegido. */
@Composable
fun CategoryBadge(category: Category, dimmed: Boolean = false) {
    val (container, content) = if (dimmed) MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurfaceVariant
    else category.tint()
    if (category.key.isNotEmpty() || category.emoji.isBlank()) IconBadge(category.icon, container, content)
    else androidx.compose.foundation.layout.Box(
        androidx.compose.ui.Modifier.size(40.dp).clip(CircleShape).background(container), androidx.compose.ui.Alignment.Center,
    ) { Text(category.emoji, fontSize = 20.sp, maxLines = 1) }
}
