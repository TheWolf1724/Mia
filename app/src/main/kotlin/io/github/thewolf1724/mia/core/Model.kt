package io.github.thewolf1724.mia.core

import io.github.thewolf1724.mia.engine.Mode
import io.github.thewolf1724.mia.engine.Period
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/** CHIPS: opciones seleccionables con intensidad; NUMBER: un valor; COUNTER: suma (agua); TEXT: nota. */
enum class Kind { CHIPS, NUMBER, COUNTER, TEXT }

data class Category(val id: Long, val name: String, val emoji: String, val kind: Kind, val unit: String = "",
    val builtin: Boolean = false, val hidden: Boolean = false, val position: Int = 0, val key: String = "")

data class Option(val id: Long, val categoryId: Long, val name: String, val emoji: String,
    val builtin: Boolean = false, val hidden: Boolean = false, val key: String = "")

/** intensity: 0 = sin indicar, 1..3. */
data class Entry(val date: LocalDate, val categoryId: Long, val optionId: Long? = null,
    val intensity: Int = 0, val value: Double? = null, val text: String? = null)

/** Recordatorio creado por la persona usuaria. */
data class CustomReminder(val id: Long, val title: String, val hour: Int, val minute: Int,
    val daysOfWeek: Set<Int> = (1..7).toSet(), val enabled: Boolean = true)

data class Settings(
    val onboardingDone: Boolean = false,
    val mode: Mode = Mode.CYCLE,
    val typicalCycle: Int? = null,
    val typicalPeriod: Int? = null,
    val lutealLength: Int? = null,
    val birthYear: Int? = null,
    val showFertile: Boolean = true,
    val lockEnabled: Boolean = false,
    val discreetNotifications: Boolean = true,
    val periodReminders: Boolean = true,
    val periodEarlyDays: Int = 2,
    /** Horas (minutos desde medianoche) en que se insiste si no se ha registrado la regla. */
    val periodReminderTimes: List<Int> = listOf(600, 960, 1260),
    val dailyReminder: Boolean = false,
    val dailyReminderTime: Int = 1290,
    val fertileReminder: Boolean = false,
    /** Hasta esta fecha (incluida) no se insiste con la regla. */
    val periodSnoozedUntil: LocalDate? = null,
    /** Último día de la regla que se ha confirmado como terminada. */
    val periodEndedOn: LocalDate? = null,
    /** Días marcados como regla solo por anotar flujo: se desmarcan si se quita ese flujo. */
    val periodFromFlow: Set<LocalDate> = emptySet(),
    /** Inicios de ciclos largos confirmados como reales (no son un olvido de registro). */
    val confirmedLong: Set<LocalDate> = emptySet(),
    /** Fecha del test positivo por el que ya se ha preguntado. */
    val pregnancyAsked: LocalDate? = null,
    val lastBackup: LocalDate? = null,
    val updateCheck: Boolean = true,
)

/** Claves estables de categorías/opciones preconfiguradas que usa la lógica. */
object Keys {
    const val FLOW = "flow"; const val SYMPTOMS = "symptoms"; const val MOOD = "mood"
    const val TEMPERATURE = "temperature"; const val WEIGHT = "weight"; const val WATER = "water"
    const val NOTES = "notes"; const val LH_TEST = "lh_test"; const val LH_POSITIVE = "lh_positive"
    const val PREGNANCY_POSITIVE = "pregnancy_positive"
}

interface MiaRepository {
    /** Espera a que la base cifrada esté abierta; relanza el error si no se pudo abrir (p. ej. Keystore averiado). */
    suspend fun awaitOpen()
    val settings: Flow<Settings>
    /** Periodos derivados de los días marcados como regla, ordenados por inicio. */
    val periods: Flow<List<Period>>
    val periodDays: Flow<Set<LocalDate>>
    val categories: Flow<List<Category>>
    val options: Flow<List<Option>>
    val customReminders: Flow<List<CustomReminder>>
    fun entries(from: LocalDate, to: LocalDate): Flow<List<Entry>>

    suspend fun updateSettings(change: (Settings) -> Settings)
    suspend fun setPeriodDay(date: LocalDate, isPeriod: Boolean)
    /** Inserta o sustituye la entrada (date, categoryId, optionId). */
    suspend fun saveEntry(entry: Entry)
    suspend fun removeEntry(date: LocalDate, categoryId: Long, optionId: Long?)
    /** Suma [delta] al contador del día sin perder pulsaciones seguidas. */
    suspend fun addToCounter(date: LocalDate, categoryId: Long, delta: Double)
    /** id = 0 crea; devuelve el id. */
    suspend fun saveCategory(category: Category): Long
    suspend fun saveOption(option: Option): Long
    /** Solo elementos no preconfigurados (y sus registros); los preconfigurados se ocultan. */
    suspend fun deleteCategory(id: Long)
    suspend fun deleteOption(id: Long)
    suspend fun saveReminder(reminder: CustomReminder): Long
    suspend fun deleteReminder(id: Long)
    /** Copia cifrada con frase de paso. */
    suspend fun exportBackup(passphrase: CharArray): ByteArray
    /** Sustituye todos los datos. Lanza IllegalArgumentException si la frase o el archivo no valen. */
    suspend fun importBackup(data: ByteArray, passphrase: CharArray)
    /** Deja al día la copia automática (ver data/Snapshot.kt). */
    suspend fun saveSnapshot(): Boolean
    suspend fun wipeAll()
}
