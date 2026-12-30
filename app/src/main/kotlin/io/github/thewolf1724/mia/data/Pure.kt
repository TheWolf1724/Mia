package io.github.thewolf1724.mia.data

import io.github.thewolf1724.mia.core.Settings
import io.github.thewolf1724.mia.engine.Mode
import io.github.thewolf1724.mia.engine.Period
import java.time.LocalDate

/* Lógica pura (sin Android), cubierta por tests JVM. */

/** Hueco máximo de días sin marcar que no parte un periodo (1 día suelto sin marcar se considera olvido). */
const val MAX_GAP_INSIDE_PERIOD = 1

/** Dos inicios a menos de estos días son la misma regla (igual que el motor). */
const val MIN_DAYS_BETWEEN_PERIODS = 10

/** Agrupa los días marcados como regla en periodos ordenados por inicio. */
fun derivePeriods(days: Collection<LocalDate>): List<Period> {
    if (days.isEmpty()) return emptyList()
    val sorted = days.toSortedSet().toList()
    val out = ArrayList<Period>()
    var start = sorted[0]
    var end = sorted[0]
    for (d in sorted.drop(1)) {
        val gap = d.toEpochDay() - end.toEpochDay()
        val sameCycle = d.toEpochDay() - start.toEpochDay() < MIN_DAYS_BETWEEN_PERIODS
        when {
            gap <= MAX_GAP_INSIDE_PERIOD + 1 || (sameCycle && gap <= MAX_GAP_INSIDE_PERIOD + 2) -> end = d
            sameCycle -> {} // un sangrado suelto días después no alarga la regla
            else -> { out += Period(start, end); start = d; end = d }
        }
    }
    out += Period(start, end)
    return out
}

/**
 * Regla en curso sin marcar hoy: la última acabó ayer o anteayer, no se ha confirmado su fin y aún cabe
 * dentro de una duración normal. Devuelve ese periodo, o null si no hay nada que preguntar.
 */
fun ongoingPeriod(periods: List<Period>, today: LocalDate, endedOn: LocalDate?): Period? =
    periods.lastOrNull { !it.start.isAfter(today) }?.takeIf {
        val sinceEnd = today.toEpochDay() - it.end.toEpochDay()
        sinceEnd in 1..MAX_GAP_INSIDE_PERIOD + 1L && today.toEpochDay() - it.start.toEpochDay() < MIN_DAYS_BETWEEN_PERIODS &&
            (endedOn == null || endedOn.isBefore(it.end))
    }

/** Unos 4 años de reglas; caben de sobra en un ajuste de copia (BackupCodec.MAX_TEXT). */
private const val MAX_DATES = 400
private fun recent(dates: Set<LocalDate>) = dates.sorted().takeLast(MAX_DATES).joinToString(",")

/** Restaurar una copia nunca relaja la privacidad que ya esté puesta en este móvil. */
fun keepPrivacy(current: Settings, restored: Settings) = restored.copy(
    lockEnabled = current.lockEnabled || restored.lockEnabled,
    discreetNotifications = current.discreetNotifications || restored.discreetNotifications,
    updateCheck = current.updateCheck && restored.updateCheck,
    pin = current.pin, // nunca se impone el PIN de otra copia: podría dejar fuera a la persona
)

/** Ajustes <-> pares clave/valor. Las claves desconocidas se ignoran y los valores inválidos caen al valor por defecto. */
object SettingsCodec {
    fun encode(s: Settings): Map<String, String> = buildMap {
        put("onboardingDone", s.onboardingDone.toString())
        put("mode", s.mode.name)
        s.typicalCycle?.let { put("typicalCycle", it.toString()) }
        s.typicalPeriod?.let { put("typicalPeriod", it.toString()) }
        s.lutealLength?.let { put("lutealLength", it.toString()) }
        s.birthYear?.let { put("birthYear", it.toString()) }
        put("showFertile", s.showFertile.toString())
        put("lockEnabled", s.lockEnabled.toString())
        put("discreetNotifications", s.discreetNotifications.toString())
        put("periodReminders", s.periodReminders.toString())
        put("periodEarlyDays", s.periodEarlyDays.toString())
        put("periodReminderTimes", s.periodReminderTimes.joinToString(","))
        put("dailyReminder", s.dailyReminder.toString())
        put("dailyReminderTime", s.dailyReminderTime.toString())
        put("fertileReminder", s.fertileReminder.toString())
        s.periodSnoozedUntil?.let { put("periodSnoozedUntil", it.toString()) }
        s.periodEndedOn?.let { put("periodEndedOn", it.toString()) }
        s.pregnancyAsked?.let { put("pregnancyAsked", it.toString()) }
        s.lastBackup?.let { put("lastBackup", it.toString()) }
        if (s.confirmedLong.isNotEmpty()) put("confirmedLong", recent(s.confirmedLong))
        put("updateCheck", s.updateCheck.toString())
        if (s.forgottenAdded > 0) put("forgottenAdded", s.forgottenAdded.toString())
        s.pausedSince?.let { put("pausedSince", it.toString()) }
        if (s.pauses.isNotEmpty()) put("pauses", s.pauses.joinToString(",") { "${it.first}/${it.second}" })
        s.pin?.let { put("pin", it) }
        if (s.periodFromFlow.isNotEmpty()) put("periodFromFlow", recent(s.periodFromFlow))
    }

    fun decode(m: Map<String, String>): Settings {
        val d = Settings()
        fun bool(k: String, def: Boolean) = m[k]?.toBooleanStrictOrNull() ?: def
        fun int(k: String, range: IntRange) = m[k]?.toIntOrNull()?.takeIf { it in range }
        fun date(k: String) = m[k]?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        fun dates(k: String) = m[k].orEmpty().split(",").mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.toSet()
        return Settings(
            confirmedLong = dates("confirmedLong"),
            forgottenAdded = int("forgottenAdded", 0..10_000) ?: 0,
            pausedSince = date("pausedSince"),
            pauses = m["pauses"].orEmpty().split(",").mapNotNull { range ->
                runCatching { range.split("/").map(LocalDate::parse).let { it[0] to it[1] } }.getOrNull()
            }.take(50),
            pin = m["pin"]?.takeIf { it.length <= 200 },
            pregnancyAsked = date("pregnancyAsked"),
            lastBackup = date("lastBackup"),
            updateCheck = bool("updateCheck", d.updateCheck),
            onboardingDone = bool("onboardingDone", d.onboardingDone),
            mode = m["mode"]?.let { v -> Mode.entries.firstOrNull { it.name == v } } ?: d.mode,
            typicalCycle = int("typicalCycle", 15..120),
            typicalPeriod = int("typicalPeriod", 1..20),
            lutealLength = int("lutealLength", 5..25),
            birthYear = int("birthYear", 1900..2100),
            showFertile = bool("showFertile", d.showFertile),
            lockEnabled = bool("lockEnabled", d.lockEnabled),
            discreetNotifications = bool("discreetNotifications", d.discreetNotifications),
            periodReminders = bool("periodReminders", d.periodReminders),
            periodEarlyDays = int("periodEarlyDays", 0..14) ?: d.periodEarlyDays,
            periodReminderTimes = m["periodReminderTimes"]?.let { v ->
                if (v.isBlank()) emptyList()
                else v.split(",").mapNotNull { it.trim().toIntOrNull()?.takeIf { t -> t in 0 until 1440 } }.distinct().sorted().take(12)
            } ?: d.periodReminderTimes,
            dailyReminder = bool("dailyReminder", d.dailyReminder),
            dailyReminderTime = int("dailyReminderTime", 0 until 1440) ?: d.dailyReminderTime,
            fertileReminder = bool("fertileReminder", d.fertileReminder),
            periodSnoozedUntil = m["periodSnoozedUntil"]?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            periodEndedOn = m["periodEndedOn"]?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            periodFromFlow = m["periodFromFlow"].orEmpty().split(",")
                .mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.toSet(),
        )
    }
}

/** Días de la semana de un recordatorio (1 = lunes … 7 = domingo) <-> texto "1,2,3". */
fun encodeDays(days: Set<Int>): String = days.filter { it in 1..7 }.sorted().joinToString(",")
fun decodeDays(s: String): Set<Int> = s.split(",").mapNotNull { it.trim().toIntOrNull()?.takeIf { d -> d in 1..7 } }.toSet()
