package io.github.thewolf1724.mia.data

import io.github.thewolf1724.mia.core.Category
import io.github.thewolf1724.mia.core.CustomReminder
import io.github.thewolf1724.mia.core.Entry
import io.github.thewolf1724.mia.core.Kind
import io.github.thewolf1724.mia.core.Option
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.time.LocalDate

/** Contenido completo de una copia (en claro; solo existe en memoria antes de cifrarse). */
data class BackupData(
    val settings: Map<String, String>,
    val categories: List<Category>,
    val options: List<Option>,
    val entries: List<Entry>,
    val periodDays: Set<LocalDate>,
    val reminders: List<CustomReminder>,
)

/**
 * Serialización binaria propia y versionada del contenido de una copia (sin librerías de JSON).
 * La lectura valida todo (SEC-COD-05): tamaños, rangos, fechas, enumerados y referencias entre tablas.
 * Cualquier problema lanza IllegalArgumentException, nunca deja datos a medias.
 */
object BackupCodec {
    private const val MAGIC = 0x4D494144 // "MIAD"
    const val VERSION = 1

    const val MAX_SETTINGS = 200
    const val MAX_CATEGORIES = 1_000
    const val MAX_OPTIONS = 10_000
    const val MAX_ENTRIES = 500_000
    const val MAX_PERIOD_DAYS = 50_000
    const val MAX_REMINDERS = 500
    const val MAX_NAME = 200
    const val MAX_TEXT = 20_000
    val MIN_DATE: LocalDate = LocalDate.of(1900, 1, 1)
    val MAX_DATE: LocalDate = LocalDate.of(2100, 12, 31)

    fun encode(d: BackupData): ByteArray {
        validate(d)
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { o ->
            o.writeInt(MAGIC); o.writeInt(VERSION)
            o.writeInt(d.settings.size)
            d.settings.toSortedMap().forEach { (k, v) -> o.str(k); o.str(v) }
            o.writeInt(d.categories.size)
            d.categories.forEach { c ->
                o.writeLong(c.id); o.str(c.name); o.str(c.emoji); o.str(c.kind.name); o.str(c.unit)
                o.writeBoolean(c.builtin); o.writeBoolean(c.hidden); o.writeInt(c.position); o.str(c.key)
            }
            o.writeInt(d.options.size)
            d.options.forEach { p ->
                o.writeLong(p.id); o.writeLong(p.categoryId); o.str(p.name); o.str(p.emoji)
                o.writeBoolean(p.builtin); o.writeBoolean(p.hidden); o.str(p.key)
            }
            o.writeInt(d.entries.size)
            d.entries.forEach { e ->
                o.writeLong(e.date.toEpochDay()); o.writeLong(e.categoryId); o.writeLong(e.optionId ?: 0L)
                o.writeByte(e.intensity)
                o.writeBoolean(e.value != null); e.value?.let { o.writeDouble(it) }
                o.writeBoolean(e.text != null); e.text?.let { o.str(it) }
            }
            o.writeInt(d.periodDays.size)
            d.periodDays.sorted().forEach { o.writeLong(it.toEpochDay()) }
            o.writeInt(d.reminders.size)
            d.reminders.forEach { r ->
                o.writeLong(r.id); o.str(r.title); o.writeByte(r.hour); o.writeByte(r.minute)
                o.str(encodeDays(r.daysOfWeek)); o.writeBoolean(r.enabled)
            }
        }
        return bytes.toByteArray()
    }

    fun decode(data: ByteArray): BackupData {
        val i = DataInputStream(ByteArrayInputStream(data))
        try {
            require(i.readInt() == MAGIC) { "No es una copia de MIA" }
            val version = i.readInt()
            require(version in 1..VERSION) { "Versión de copia no compatible ($version)" }
            val settings = LinkedHashMap<String, String>()
            repeat(i.count(MAX_SETTINGS)) { settings[i.str(MAX_NAME)] = i.str(MAX_TEXT) }
            val categories = List(i.count(MAX_CATEGORIES)) {
                Category(
                    id = i.readLong(), name = i.str(MAX_NAME), emoji = i.str(MAX_NAME),
                    kind = i.str(MAX_NAME).let { k -> Kind.entries.firstOrNull { it.name == k } ?: throw IllegalArgumentException("Tipo desconocido") },
                    unit = i.str(MAX_NAME), builtin = i.readBoolean(), hidden = i.readBoolean(),
                    position = i.readInt(), key = i.str(MAX_NAME),
                )
            }
            val options = List(i.count(MAX_OPTIONS)) {
                Option(id = i.readLong(), categoryId = i.readLong(), name = i.str(MAX_NAME), emoji = i.str(MAX_NAME),
                    builtin = i.readBoolean(), hidden = i.readBoolean(), key = i.str(MAX_NAME))
            }
            val entries = List(i.count(MAX_ENTRIES)) {
                val date = i.date()
                val categoryId = i.readLong()
                val optionId = i.readLong().takeIf { it != 0L }
                val intensity = i.readByte().toInt()
                val value = if (i.readBoolean()) i.readDouble() else null
                val text = if (i.readBoolean()) i.str(MAX_TEXT) else null
                Entry(date, categoryId, optionId, intensity, value, text)
            }
            val periodDays = List(i.count(MAX_PERIOD_DAYS)) { i.date() }.toSet()
            val reminders = List(i.count(MAX_REMINDERS)) {
                CustomReminder(id = i.readLong(), title = i.str(MAX_NAME), hour = i.readByte().toInt(),
                    minute = i.readByte().toInt(), daysOfWeek = decodeDays(i.str(32)), enabled = i.readBoolean())
            }
            require(i.read() == -1) { "Datos sobrantes al final de la copia" }
            return BackupData(settings, categories, options, entries, periodDays, reminders).also(::validate)
        } catch (e: EOFException) {
            throw IllegalArgumentException("Copia incompleta", e)
        }
    }

    /** Un identificador enorme agotaría la numeración de la base e impediría volver a escribir. */
    private const val MAX_ID = 1_000_000_000L

    /** Comprobaciones semánticas; también se aplican al exportar para no generar copias inválidas. */
    fun validate(d: BackupData) {
        require(d.settings.size <= MAX_SETTINGS && d.categories.size <= MAX_CATEGORIES && d.options.size <= MAX_OPTIONS &&
            d.entries.size <= MAX_ENTRIES && d.periodDays.size <= MAX_PERIOD_DAYS && d.reminders.size <= MAX_REMINDERS) { "Copia demasiado grande" }
        d.settings.forEach { (k, v) -> require(k.length <= MAX_NAME && v.length <= MAX_TEXT) { "Ajuste inválido" } }
        val cats = HashMap<Long, Category>()
        for (c in d.categories) {
            require(c.id in 1..MAX_ID && cats.put(c.id, c) == null) { "Identificador de categoría inválido" }
            require(c.name.isNotBlank() && c.name.length <= MAX_NAME && c.emoji.length <= MAX_NAME &&
                c.unit.length <= MAX_NAME && c.key.length <= MAX_NAME) { "Categoría inválida" }
        }
        require(d.categories.filter { it.key.isNotEmpty() }.let { k -> k.size == k.distinctBy { it.key }.size }) { "Categorías duplicadas" }
        val opts = HashMap<Long, Option>()
        for (o in d.options) {
            require(o.id in 1..MAX_ID && opts.put(o.id, o) == null) { "Identificador de opción inválido" }
            require(cats[o.categoryId]?.kind == Kind.CHIPS) { "Opción sin categoría válida" }
            require(o.name.isNotBlank() && o.name.length <= MAX_NAME && o.emoji.length <= MAX_NAME && o.key.length <= MAX_NAME) { "Opción inválida" }
        }
        val seen = HashSet<Triple<LocalDate, Long, Long>>()
        for (e in d.entries) {
            require(e.date in MIN_DATE..MAX_DATE) { "Fecha fuera de rango" }
            require(e.categoryId in cats) { "Registro sin categoría" }
            if (e.optionId != null) require(opts[e.optionId]?.categoryId == e.categoryId) { "Registro con opción inválida" }
            require(e.intensity in 0..3) { "Intensidad inválida" }
            require(e.value == null || (e.value.isFinite() && kotlin.math.abs(e.value) <= 1_000_000)) { "Valor inválido" }
            require(e.text == null || e.text.length <= MAX_TEXT) { "Texto demasiado largo" }
            require(seen.add(Triple(e.date, e.categoryId, e.optionId ?: 0L))) { "Registro duplicado" }
        }
        d.periodDays.forEach { require(it in MIN_DATE..MAX_DATE) { "Fecha fuera de rango" } }
        val reminderIds = HashSet<Long>()
        for (r in d.reminders) {
            require(r.id in 0..MAX_ID) { "Identificador de recordatorio inválido" }
            require(r.id > 0 && reminderIds.add(r.id)) { "Identificador de recordatorio inválido" }
            require(r.title.length <= MAX_NAME && r.hour in 0..23 && r.minute in 0..59 && r.daysOfWeek.all { it in 1..7 }) { "Recordatorio inválido" }
        }
    }

    private fun DataOutputStream.str(s: String) { val b = s.toByteArray(Charsets.UTF_8); writeInt(b.size); write(b) }

    /** maxChars en caracteres UTF-16; como mucho 4 bytes por carácter en UTF-8. */
    private fun DataInputStream.str(maxChars: Int): String {
        val n = readInt()
        require(n in 0..maxChars * 4) { "Texto de longitud inválida" }
        val b = ByteArray(n); readFully(b)
        val decoder = Charsets.UTF_8.newDecoder() // estricto: rechaza UTF-8 mal formado
        val s = try { decoder.decode(java.nio.ByteBuffer.wrap(b)).toString() }
        catch (e: java.nio.charset.CharacterCodingException) { throw IllegalArgumentException("Texto mal codificado", e) }
        require(s.length <= maxChars) { "Texto demasiado largo" }
        return s
    }

    private fun DataInputStream.count(max: Int): Int = readInt().also { require(it in 0..max) { "Copia demasiado grande" } }

    private fun DataInputStream.date(): LocalDate {
        val d = readLong()
        require(d in MIN_DATE.toEpochDay()..MAX_DATE.toEpochDay()) { "Fecha fuera de rango" }
        return LocalDate.ofEpochDay(d)
    }
}
