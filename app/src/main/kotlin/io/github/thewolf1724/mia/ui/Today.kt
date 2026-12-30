package io.github.thewolf1724.mia.ui

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.key
import io.github.thewolf1724.mia.core.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.foundation.lazy.rememberLazyListState

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.thewolf1724.mia.ui.icons.MiaIcons
import io.github.thewolf1724.mia.ui.icons.IconRefs
import io.github.thewolf1724.mia.core.*
import io.github.thewolf1724.mia.data.derivePeriods
import io.github.thewolf1724.mia.data.ongoingPeriod
import io.github.thewolf1724.mia.engine.Period
import io.github.thewolf1724.mia.engine.Forecast
import io.github.thewolf1724.mia.engine.Forgotten
import io.github.thewolf1724.mia.engine.Mode
import java.time.LocalDate
import java.time.temporal.ChronoUnit

@Composable
fun TodayScreen(today: LocalDate, onLog: () -> Unit, onReminders: () -> Unit, onBackup: () -> Unit) {
    val repo = rememberRepo()
    val outlookFlow = remember(today) { repo.outlook(today) }
    val outlook by outlookFlow.collectAsStateWithLifecycle(null)
    val settings by repo.settings.collectAsStateWithLifecycle(Settings())
    val periodDays by repo.periodDays.collectAsStateWithLifecycle(emptySet())
    val periods by repo.periods.collectAsStateWithLifecycle(emptyList())

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
        PageHeader("Hoy", subtitle = today.weekday(), actions = {
            IconButton(onReminders) { Icon(Icons.Rounded.NotificationsNone, "Recordatorios") }
        })
        val o = outlook
        if (o == null) {
            Box(Modifier.fillMaxWidth().height(320.dp), Alignment.Center) { CircularProgressIndicator() }
            return@Column
        }
        val f = o.forecast
        val inPeriod = today in periodDays
        val paused = settings.mode in listOf(Mode.PREGNANCY, Mode.POSTPARTUM, Mode.HORMONAL_CONTRACEPTION)
        val ring = if (paused) null else ringModel(f, periods, today, settings.showFertile)
        Column(Modifier.padding(horizontal = Gutter), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            UpdateCard()
            Hero(o, ring, today, inPeriod, periodDays, settings, onLog)
            PregnancyCard(today, settings)
            f.forgotten?.let { ForgottenCard(it) }
            Forecasts(f, o, today, settings)
            ongoingPeriod(periods, today, settings.periodEndedOn)?.let { if (!inPeriod) OngoingCard(it, today) }
            if (f.daysLate > 0 && !o.withinMargin) LateCard(settings, today)
            QuickLog(today, onLog)
            BackupReminder(today, settings, periods.size, onBackup)
            AboutEstimate(f)
        }
    }
}

@Composable
private fun Hero(
    o: Outlook, ring: RingModel?, today: LocalDate, inPeriod: Boolean, periodDays: Set<LocalDate>, settings: Settings, onLog: () -> Unit,
) {
    val context = LocalContext.current
    val f = o.forecast
    val next = f.upcoming.firstOrNull()
    val until = next?.let { ChronoUnit.DAYS.between(today, it.periodStart) }
    // Texto central: una cifra grande y una línea que la explica.
    val (top, big, bottom) = when {
        inPeriod -> Triple("Regla", "Día ${periodStartOf(today, periodDays)}", "de regla")
        settings.mode == Mode.PREGNANCY -> derivePeriods(periodDays.filter { !it.isAfter(today) }).lastOrNull()?.start
            ?.let { ChronoUnit.DAYS.between(it, today) / 7 }?.takeIf { it <= 42 }
            ?.let { Triple("Embarazo", "Semana $it", "desde tu última regla") }
            ?: Triple("Embarazo", "En pausa", "sin previsión de regla")
        settings.mode == Mode.POSTPARTUM || settings.mode == Mode.HORMONAL_CONTRACEPTION ->
            Triple(settings.mode.label, "En pausa", "sin previsión de regla")
        o.daysLate > 60 -> Triple("Hace tiempo", "Hola", "marca tu última regla")
        o.withinMargin -> Triple("Regla", "Pronto", "aún dentro de tu margen")
        f.daysLate > 0 -> Triple("Retraso", "${f.daysLate}", if (f.daysLate == 1) "día de retraso" else "días de retraso")
        until == null && ring == null -> Triple("", "Hola", "marca tu regla para empezar")
        until == null -> Triple(settings.mode.label, "Día ${f.cycleDay ?: ring?.today}", "del ciclo")
        until > 1 -> Triple("Regla en", "$until", "días (estimación)")
        until == 1L -> Triple("Regla", "Mañana", "estimación")
        until == 0L -> Triple("Regla prevista", "Hoy", "estimación")
        else -> Triple("", "—", "")
    }
    val ringLabel = listOf(top, big, bottom).filter { it.isNotBlank() }.joinToString(" ") +
        (ring?.let { ". Día ${it.today} de un ciclo de unos ${it.length} días; fase: ${it.todayPhase.label}" } ?: "")
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        CycleRing(ring, Modifier.widthIn(max = 425.dp).fillMaxWidth(0.8f).clearAndSetSemantics { contentDescription = ringLabel }) {
            // Con letra muy grande el centro del anillo se recortaba; el texto completo lo lee el lector de pantalla.
            LimitedFontScale { Column(Modifier.fillMaxWidth(0.66f), horizontalAlignment = Alignment.CenterHorizontally) {
                if (top.isNotBlank()) Text(top, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center, maxLines = 2)
                Text(
                    big, style = if (big.length <= 3) MaterialTheme.typography.displayLarge.copy(fontSize = 64.sp, lineHeight = 68.sp)
                    else MaterialTheme.typography.displaySmall,
                    color = if (inPeriod) LocalCycleColors.current.period else MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center, maxLines = 1, softWrap = false,
                )
                if (bottom.isNotBlank()) Text(bottom, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center, maxLines = 2)
                if (ring != null && !(until == null && !inPeriod && f.daysLate == 0)) {
                    Spacer(Modifier.height(8.dp))
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                        Text("Día ${ring.today} del ciclo", Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                }
            } }
        }
        if (ring != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(ring.todayPhase.color()))
            Text(ring.todayPhase.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (ring != null) RingLegend(ring)
        // Acciones principales: la regla de hoy y el registro completo.
        val cycle = LocalCycleColors.current
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (inPeriod) OutlinedButton(
                { context.write { setPeriodDay(today, false) } },
                Modifier.weight(1f).heightIn(min = 56.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
            ) {
                Icon(Icons.Rounded.Check, null, Modifier.size(18.dp), cycle.period)
                Spacer(Modifier.width(6.dp))
                Text("Quitar regla de hoy", maxLines = 2, textAlign = TextAlign.Center)
            } else Button(
                { context.write { setPeriodDay(today, true) } }, Modifier.weight(1f).heightIn(min = 56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = cycle.period, contentColor = cycle.onPeriod),
                contentPadding = PaddingValues(horizontal = 12.dp),
            ) {
                Icon(MiaIcons.vector("flow"), null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Me ha venido", maxLines = 2, textAlign = TextAlign.Center)
            }
            FilledTonalButton(onLog, Modifier.weight(1f).heightIn(min = 56.dp), contentPadding = PaddingValues(horizontal = 12.dp)) {
                Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Registrar día", maxLines = 2, textAlign = TextAlign.Center)
            }
        }
    }
}

private fun periodStartOf(today: LocalDate, periodDays: Set<LocalDate>): Long =
    derivePeriods(periodDays.filter { !it.isAfter(today) }).lastOrNull()
        ?.let { ChronoUnit.DAYS.between(it.start, today) + 1 } ?: 1

/** Los datos solo están en este móvil: cada tres meses se recuerda guardar una copia. */
@Composable
private fun BackupReminder(today: LocalDate, settings: Settings, periods: Int, onBackup: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("hints", android.content.Context.MODE_PRIVATE) }
    var later by remember { mutableStateOf(prefs.getLong("backupLater", 0)) }
    val last = settings.lastBackup
    if (periods < 3 || today.toEpochDay() < later || (last != null && last.isAfter(today.minusDays(90)))) return
    Section("Guarda una copia", Icons.Rounded.Backup) {
        Text(if (last == null) "Tus registros solo están en este móvil." else "La última copia es del ${last.short()}.")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onBackup, Modifier.heightIn(min = 48.dp)) { Text("Hacer copia") }
            TextButton({
                later = today.plusDays(30).toEpochDay()
                prefs.edit().putLong("backupLater", later).apply()
            }, Modifier.heightIn(min = 48.dp)) { Text("Más tarde") }
        }
    }
}

/** El día siguiente a marcar la regla: se pregunta si continúa, para aprender cuánto dura de verdad. */
@Composable
private fun OngoingCard(period: Period, today: LocalDate) {
    val context = LocalContext.current
    Section(container = LocalCycleColors.current.periodSoft) {
        Text("¿Sigues con la regla?", style = MaterialTheme.typography.titleMedium, color = LocalCycleColors.current.onPeriodSoft,
            modifier = Modifier.semantics { heading() })
        Text("Hoy sería el día ${ChronoUnit.DAYS.between(period.start, today) + 1}.", style = MaterialTheme.typography.bodyMedium,
            color = LocalCycleColors.current.onPeriodSoft)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button({ context.write { setPeriodDay(today, true) } }, Modifier.heightIn(min = 48.dp)) { Text("Sí, sigo") }
            TextButton({ context.write { updateSettings { it.copy(periodEndedOn = period.end) } } }, Modifier.heightIn(min = 48.dp)) {
                Text("Ya terminó")
            }
        }
    }
}

/** Ciclo muy largo: puede que falte una regla por apuntar, o puede que haya sido así. */
@Composable
private fun ForgottenCard(forgotten: Forgotten) {
    val context = LocalContext.current
    Section("¿Te faltó apuntar una regla?", Icons.Rounded.EventRepeat, MaterialTheme.colorScheme.secondaryContainer) {
        Text("El ciclo que empezó el ${forgotten.start.short()} duró ${forgotten.length} días. ¿Hubo una regla hacia el ${forgotten.proposed.short()}?",
            color = MaterialTheme.colorScheme.onSecondaryContainer)
        Button({
            context.write {
                    updateSettings { it.copy(forgottenAdded = it.forgottenAdded + 1) }
                    repeat(forgotten.periodDays) { setPeriodDay(forgotten.proposed.plusDays(it.toLong()), true) } }
        }, Modifier.heightIn(min = 48.dp)) { Text("Sí, apuntarla") }
        TextButton({ context.write { updateSettings { it.copy(confirmedLong = it.confirmedLong + forgotten.start) } } },
            Modifier.heightIn(min = 48.dp)) { Text("No, el ciclo fue así de largo") }
        Text("Si la apuntas, puedes ajustar los días en el calendario.", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer)
    }
}

/** Tras un test positivo se ofrece, sin dar nada por hecho, pasar al modo Embarazo. */
@Composable
private fun PregnancyCard(today: LocalDate, settings: Settings) {
    val context = LocalContext.current
    val repo = rememberRepo()
    val options by repo.options.collectAsStateWithLifecycle(emptyList())
    val recentFlow = remember(today) { repo.entries(today.minusDays(14), today) }
    val recent by recentFlow.collectAsStateWithLifecycle(emptyList())
    if (settings.mode == Mode.PREGNANCY) return
    val positive = options.firstOrNull { it.key == Keys.PREGNANCY_POSITIVE }?.id ?: return
    val date = recent.filter { it.optionId == positive }.maxOfOrNull { it.date } ?: return
    if (settings.pregnancyAsked?.let { !date.isAfter(it) } == true) return
    Section("Has apuntado un test positivo", Icons.Rounded.Info, MaterialTheme.colorScheme.secondaryContainer) {
        Text("Si quieres, MIA puede pausar las previsiones de regla. Un profesional sanitario puede confirmarlo y orientarte.",
            color = MaterialTheme.colorScheme.onSecondaryContainer)
        Button({ context.write { updateSettings { it.copy(mode = Mode.PREGNANCY, pregnancyAsked = date) } } },
            Modifier.heightIn(min = 48.dp)) { Text("Cambiar a modo Embarazo") }
        TextButton({ context.write { updateSettings { it.copy(pregnancyAsked = date) } } }, Modifier.heightIn(min = 48.dp)) {
            Text("Seguir como ahora")
        }
    }
}

/** Dos tarjetas: próxima regla y ventana fértil, con el aviso de estimación debajo. */
@Composable
private fun Forecasts(f: Forecast, o: Outlook, today: LocalDate, settings: Settings) {
    val next = f.upcoming.firstOrNull()
    val window = if (!settings.showFertile) null else f.currentFertile?.takeIf { !it.to.isBefore(today) }
        ?: f.upcoming.firstNotNullOfOrNull { c -> c.fertile?.takeIf { !it.to.isBefore(today) } }
    val ovulation = window?.let { w -> f.currentOvulation?.takeIf { it in w } ?: f.upcoming.mapNotNull { it.ovulation }.firstOrNull { it in w } }
    if (next == null && o.expectedPeriod == null && window == null) return
    val cycle = LocalCycleColors.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (o.daysLate > 0 && o.expectedPeriod != null) {
                InfoTile(Modifier.weight(1f), MiaIcons.vector("flow"), "Fecha prevista", o.expectedPeriod.tiny(),
                    "sigue sin llegar", cycle.periodSoft, cycle.onPeriodSoft)
            } else if (next != null) {
                InfoTile(Modifier.weight(1f), MiaIcons.vector("flow"), "Próxima regla", next.periodStart.tiny(),
                    "probable del ${next.range80.from.tiny()} al ${next.range80.to.tiny()}", cycle.periodSoft, cycle.onPeriodSoft)
            }
            if (window != null) {
                val inside = today in window
                InfoTile(Modifier.weight(1f), Icons.Rounded.Spa, "Ventana fértil",
                    if (inside) "Ahora" else if (window.from.month == window.to.month) "${window.from.dayOfMonth}–${window.to.tiny()}" else "${window.from.tiny()} – ${window.to.tiny()}",
                    (if (inside) "hasta el ${window.to.tiny()}" else "") +
                        (ovulation?.let { (if (inside) " · " else "") + "ovulación ~${it.tiny()}" } ?: ""),
                    cycle.fertile, cycle.onFertile)
            }
        }
        if (window != null) Disclaimer(FERTILE_WARNING, Modifier.padding(horizontal = 4.dp))
    }
}

@Composable
private fun InfoTile(modifier: Modifier, icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, value: String, detail: String,
    container: Color, content: Color) {
    Surface(modifier.fillMaxHeight(), shape = MaterialTheme.shapes.large, color = container, contentColor = content) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Icon(icon, null, Modifier.size(20.dp))
            Text(label, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelLarge, maxLines = 2)
            Text(value, style = MaterialTheme.typography.headlineSmall, maxLines = 2)
            if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun LateCard(settings: Settings, today: LocalDate) {
    val context = LocalContext.current
    Section(container = MaterialTheme.colorScheme.secondaryContainer) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Rounded.Schedule, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
            Text(
                "Un retraso puede tener muchas causas (estrés, viajes, cambios de rutina…). Si te preocupa, haz un test o consulta a un profesional.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
        val snoozed = settings.periodSnoozedUntil?.let { !it.isBefore(today) } == true
        if (settings.periodReminders) TextButton(
            { context.write { updateSettings { it.copy(periodSnoozedUntil = if (snoozed) null else today.plusDays(2)) } } },
        ) { Text(if (snoozed) "Volver a avisarme" else "No insistir en 3 días") }
    }
}

/** Registro rápido: lo que más usas (o lo básico al principio) con un toque. */
@Composable
private fun QuickLog(today: LocalDate, onLog: () -> Unit) {
    val context = LocalContext.current
    val repo = rememberRepo()
    val categories by repo.categories.collectAsStateWithLifecycle(emptyList())
    val options by repo.options.collectAsStateWithLifecycle(emptyList())
    val historyFlow = remember(today) { repo.entries(today.minusDays(90), today) }
    val history by historyFlow.collectAsStateWithLifecycle(emptyList())
    val todays = history.filter { it.date == today }
    val quick = quickOptions(history, categories, options, 10)
    Section {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("¿Cómo estás hoy?", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                Text(
                    if (todays.isEmpty()) "Toca para apuntarlo" else "${todays.size} ${if (todays.size == 1) "cosa registrada" else "cosas registradas"} hoy",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onLog) {
                Text("Todo")
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(18.dp))
            }
        }
        byCategory(quick).forEach { (category, options) ->
            key(category.id) {
                Text(category.name, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.semantics { heading() })
                // Al llegar el historial, lo frecuente se antepone; LazyRow conservaría la posición del primer elemento
                // anterior (por su clave) y lo frecuente quedaría oculto a la izquierda: se vuelve al principio.
                val rowState = rememberLazyListState()
                val leading = options.first().id
                LaunchedEffect(leading) { rowState.scrollToItem(0) }
                LazyRow(state = rowState, horizontalArrangement = Arrangement.spacedBy(4.dp), contentPadding = PaddingValues(end = 8.dp)) {
                    items(options, key = { it.id }) { option ->
                        val selected = todays.any { it.categoryId == category.id && it.optionId == option.id }
                        OptionBubble(option.icon, option.name, selected, category.tint(), width = 72.dp) {
                            context.write {
                                if (selected) removeEntry(today, category.id, option.id) else saveEntry(Entry(today, category.id, option.id))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Opción redonda con su icono y nombre; seleccionada se rellena y lleva una marca. */
@Composable
fun OptionBubble(
    icon: androidx.compose.ui.graphics.vector.ImageVector, name: String, selected: Boolean, tint: Pair<Color, Color>, width: androidx.compose.ui.unit.Dp,
    level: Int = 0, onClick: () -> Unit,
) {
    val (container, content) = tint
    Column(
        Modifier.width(width).clip(MaterialTheme.shapes.medium)
            .toggleable(selected, role = Role.Checkbox) { onClick() }
            .semantics { contentDescription = name + if (level > 0) ", intensidad $level de 3" else "" }
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(56.dp), Alignment.Center) {
            Box(
                Modifier.size(52.dp).clip(CircleShape)
                    .background(if (selected) container else MaterialTheme.colorScheme.surfaceContainerHighest)
                    .then(if (selected) Modifier.border(2.dp, content, CircleShape) else Modifier),
                Alignment.Center,
            ) { Icon(icon, null, Modifier.size(28.dp), if (selected) content else MaterialTheme.colorScheme.onSurfaceVariant) }
            if (selected) Box(
                Modifier.align(Alignment.TopEnd).size(20.dp).clip(CircleShape).background(content), Alignment.Center,
            ) { Icon(Icons.Rounded.Check, null, Modifier.size(14.dp), container) }
        }
        if (level > 0) Row(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            repeat(3) { i -> Box(Modifier.size(6.dp).clip(CircleShape).background(if (i < level) content else MaterialTheme.colorScheme.outlineVariant)) }
        }
        Text(
            name, Modifier.padding(top = 4.dp, start = 2.dp, end = 2.dp), style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Plegable y discreto: avisos del motor y cómo se ha calculado. */
@Composable
private fun AboutEstimate(f: Forecast) {
    var open by rememberSaveable { mutableStateOf(false) }
    Surface(Modifier.fillMaxWidth().animateContentSize(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { open = !open }.padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Rounded.Insights, null, tint = MaterialTheme.colorScheme.primary)
                Text("Sobre esta estimación", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                if (f.notices.isNotEmpty()) Badge(containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer) { Text("${f.notices.size}") }
                Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, if (open) "Plegar" else "Desplegar")
            }
            if (open) Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                f.notices.forEach { notice ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.Info, null, Modifier.size(18.dp), MaterialTheme.colorScheme.secondary)
                        Text(notice, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (f.notices.isNotEmpty()) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(f.explanation, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val facts = listOfNotNull(
                    "Ciclos usados: ${f.cyclesUsed}",
                    f.averageCycle?.let { "Ciclo estimado: ${it.clean()} días" },
                    f.variability?.let { "Variabilidad estimada: ±${it.clean()} días" },
                    f.upcoming.firstOrNull()?.let { "Margen del 95 %: ${it.range95.from.short()} – ${it.range95.to.short()}" },
                )
                facts.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }
}

/** Qué color es cada fase del anillo. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RingLegend(ring: RingModel) {
    FlowRow(Modifier.fillMaxWidth().clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally)) {
        ring.phases.distinct().filter { it != RingPhase.UNKNOWN }.forEach { phase ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(phase.color()))
                Text(phase.short, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
