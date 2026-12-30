package io.github.thewolf1724.mia.update

import java.time.LocalDateTime
import java.time.LocalTime

/** Cambio de versión mayor o menor (no de parche): conviene hacer copia antes. */
fun isBigUpdate(current: String, new: String): Boolean =
    current.split('.').take(2) != new.split('.').take(2)

/** Hora de la búsqueda diaria de actualizaciones. */
val UPDATE_TIME: LocalTime = LocalTime.of(15, 0)

/** Última hora de búsqueda ya pasada: si no se ha comprobado desde entonces, toca hacerlo. */
fun lastUpdateSlot(now: LocalDateTime): LocalDateTime =
    now.toLocalDate().atTime(UPDATE_TIME).let { if (it.isAfter(now)) it.minusDays(1) else it }

fun nextUpdateSlot(now: LocalDateTime): LocalDateTime = lastUpdateSlot(now).plusDays(1)
