package io.github.thewolf1724.mia.data

import io.github.thewolf1724.mia.core.PAUSED_MODES
import io.github.thewolf1724.mia.core.trackPause
import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import io.github.thewolf1724.mia.BuildConfig
import io.github.thewolf1724.mia.reminders.Reminders
import io.github.thewolf1724.mia.core.Category
import io.github.thewolf1724.mia.core.CustomReminder
import io.github.thewolf1724.mia.core.Entry
import io.github.thewolf1724.mia.core.Keys
import io.github.thewolf1724.mia.core.Kind
import io.github.thewolf1724.mia.core.MiaRepository
import io.github.thewolf1724.mia.core.Option
import io.github.thewolf1724.mia.core.Settings
import io.github.thewolf1724.mia.engine.Period
import io.github.thewolf1724.mia.security.BackupCrypto
import io.github.thewolf1724.mia.security.DbKey
import io.github.thewolf1724.mia.security.KeyLoss
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.io.File
import java.time.LocalDate

/** Punto de entrada del módulo de datos. */
fun createRepository(context: Context): MiaRepository = RoomMiaRepository(context.applicationContext)

@OptIn(ExperimentalCoroutinesApi::class)
internal class RoomMiaRepository(private val app: Context) : MiaRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private val ready = CompletableDeferred<Unit>()
    /** null mientras se abre o se borra todo; los flujos se pausan y se reanudan con la base nueva. */
    private val dbState = MutableStateFlow<MiaDatabase?>(null)

    init {
        // La apertura (Keystore + SQLCipher) nunca bloquea el hilo principal.
        scope.launch {
            try {
                val mustCopy = lock.withLock {
                    val db = openOrRebuild()
                    // Antes de que nadie escriba: comprobar que la actualización no se ha dejado nada.
                    guard(db).also { dbState.value = db }
                }
                ready.complete(Unit)
                // Con la app ya disponible: un receptor de alarma no debe esperar a la copia.
                if (mustCopy) saveSnapshot()
            } catch (e: Throwable) {
                ready.completeExceptionally(e)
            }
        }
    }

    private suspend fun openOrRebuild(): MiaDatabase = try {
        open()
    } catch (e: Exception) {
        // Solo ante una base dañada o una migración fallida; un fallo pasajero del Keystore se propaga.
        val cause = generateSequence<Throwable>(e) { it.cause }.joinToString(" ") { "${it.javaClass.simpleName} ${it.message}" }
        val broken = listOf("migration", "Migration", "Corrupt", "NotADatabase", "not a database", "malformed").any { it in cause }
        if (!broken || SnapshotStore.read(app) !is Stored.Valid) throw e
        opening?.close()
        // Se apartan sin borrar: con otro nombre, fuera del aviso de clave perdida.
        DbKey.dbFiles(app).filter { it.exists() }.forEach { it.renameTo(File(it.parentFile, "${it.name}.failed")) }
        open()
    }

    private var opening: MiaDatabase? = null

    private suspend fun open(): MiaDatabase {
        System.loadLibrary("sqlcipher")
        val raw = DbKey.obtain(app)
        val passphrase = DbKey.sqlcipherPassphrase(raw)
        raw.fill(0)
        val db = Room.databaseBuilder(app, MiaDatabase::class.java, DbKey.DB_NAME)
            .openHelperFactory(SupportOpenHelperFactory(passphrase))
            .build()
        opening = db
        seed(db)
        return db
    }

    /** Añade lo preconfigurado que falte (por clave); no toca lo renombrado, ocultado ni lo creado por la persona. */
    private suspend fun seed(db: MiaDatabase) = db.withTransaction {
        val dao = db.dao()
        // Quien ya estaba en un modo sin ciclos antes de que se anotara desde cuándo.
        val current = SettingsCodec.decode(dao.settings().associate { it.key to it.value })
        if (current.mode in PAUSED_MODES && current.pausedSince == null) {
            val last = derivePeriods(dao.periodDays().map(LocalDate::ofEpochDay)).lastOrNull()?.start ?: LocalDate.now()
            dao.putSettings(listOf(SettingRow("pausedSince", last.toString())))
        }
        val byKey = dao.categories().filter { it.key.isNotEmpty() }.associateBy { it.key }
        val optionKeys = dao.options().filter { it.key.isNotEmpty() }.groupBy({ it.categoryId }, { it.key })
        Catalog.categories.forEachIndexed { index, sc ->
            val catId = byKey[sc.key]?.id ?: dao.putCategory(
                CategoryRow(0, sc.name, sc.emoji, sc.kind.name, sc.unit, builtin = true, hidden = false, position = index, key = sc.key),
            )
            val have = optionKeys[catId].orEmpty().toSet()
            val missing = sc.options.filter { it.key !in have }
                .map { OptionRow(0, catId, it.name, it.emoji, builtin = true, hidden = false, key = it.key) }
            if (missing.isNotEmpty()) dao.putOptions(missing)
        }
    }

    override suspend fun awaitOpen() = ready.await()

    /** Ejecuta escrituras en exclusiva, fuera del hilo principal y con la base ya abierta. */
    private suspend fun <T> withDb(writes: Boolean = true, block: suspend (MiaDatabase) -> T): T = withContext(Dispatchers.IO) {
        ready.await()
        lock.withLock {
            val db = dbState.value ?: throw IllegalStateException("Base de datos no disponible")
            if (writes) SnapshotStore.markStale(app)
            block(db)
        }.also { if (writes) scheduleSnapshot() }
    }

    // ---- Copia automática ----

    /** Si la comprobación falla no se vuelve a escribir la copia: la buena se conserva para el siguiente arranque. */
    @Volatile private var snapshotAllowed = false
    private var snapshotJob: Job? = null

    /** Restaura si hace falta. Devuelve si hay que escribir la copia. */
    private suspend fun guard(db: MiaDatabase): Boolean {
        try {
            // Arranque normal: ya comprobado, sin cambios pendientes y con la base en uso. No hay nada que leer.
            if (SnapshotStore.checkedVersion(app) == BuildConfig.VERSION_NAME && !SnapshotStore.isStale(app) &&
                SnapshotStore.exists(app) && SettingsCodec.decode(db.dao().settings().associate { it.key to it.value }).onboardingDone
            ) {
                snapshotAllowed = true
                return false
            }
            var now = readAll(db)
            when (val stored = SnapshotStore.read(app)) {
                is Stored.Valid -> {
                    val saved = upgradeSnapshot(stored.snapshot)
                    if (needsRestore(saved, now, BuildConfig.VERSION_NAME, SnapshotStore.checkedVersion(app), SnapshotStore.isStale(app))) {
                        replaceAll(db, mergeSnapshot(saved.data, now), automatic = true)
                        now = readAll(db)
                        KeyLoss.dismiss(app) // recuperados: no hay nada que contar
                    }
                }
                // Con la base vacía no se toca: quizá en el siguiente arranque sí se pueda leer.
                Stored.Unreadable -> if (now.isBlank()) return false else SnapshotStore.setAside(app)
                Stored.Absent -> Unit
            }
            // Antes de escribir: aunque falle la escritura, esta versión no vuelve a comparar.
            SnapshotStore.setChecked(app, BuildConfig.VERSION_NAME)
            snapshotAllowed = true
            return !now.isBlank()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            return false // nunca impide abrir la app
        }
    }

    private fun scheduleSnapshot() {
        snapshotJob?.cancel()
        snapshotJob = scope.launch { delay(1_500); saveSnapshot() }
    }

    override suspend fun saveSnapshot(): Boolean = withContext(Dispatchers.IO) {
        ready.await()
        lock.withLock {
            val db = dbState.value
            db != null && snapshotAllowed && runCatching {
                val data = readAll(db)
                if (!data.isBlank()) SnapshotStore.write(app, BuildConfig.VERSION_NAME, data)
            }.isSuccess
        }
    }

    private suspend fun readAll(db: MiaDatabase): BackupData = db.withTransaction {
        val dao = db.dao()
        BackupData(
            settings = dao.settings().associate { it.key to it.value },
            categories = dao.categories().map { it.toModel() },
            options = dao.options().map { it.toModel() },
            entries = dao.allEntries().map { it.toModel() },
            periodDays = dao.periodDays().mapTo(LinkedHashSet()) { LocalDate.ofEpochDay(it) },
            reminders = dao.reminders().map { it.toModel() },
        )
    }

    /** [automatic]: restauración de la propia copia de este móvil; el PIN que guardaba vuelve con ella. */
    private suspend fun replaceAll(db: MiaDatabase, data: BackupData, automatic: Boolean = false) {
        db.withTransaction {
            val dao = db.dao()
            val current = SettingsCodec.decode(dao.settings().associate { it.key to it.value })
            dao.clearEntries(); dao.clearOptions(); dao.clearCategories()
            dao.clearPeriodDays(); dao.clearReminders(); dao.clearSettings()
            val restored = SettingsCodec.decode(data.settings)
            var next = keepPrivacy(current, restored)
            if (automatic && next.pin == null) next = next.copy(pin = restored.pin)
            dao.putSettings(SettingsCodec.encode(next).map { SettingRow(it.key, it.value) })
            dao.putCategories(data.categories.map { it.toRow() })
            data.options.chunked(500).forEach { dao.putOptions(it.map { o -> o.toRow() }) }
            data.entries.chunked(500).forEach { dao.putEntries(it.map { e -> e.toRow() }) }
            data.periodDays.chunked(500).forEach { dao.addPeriodDays(it.map { d -> PeriodDayRow(d.toEpochDay()) }) }
            dao.putReminders(data.reminders.map { it.toRow() })
            seed(db) // copias de versiones anteriores: completar el catálogo
        }
    }

    private fun <T> live(query: (MiaDao) -> Flow<T>): Flow<T> =
        dbState.flatMapLatest { db -> if (db == null) emptyFlow() else query(db.dao()) }

    // ---- Lectura ----

    override val settings: Flow<Settings> =
        live { it.settingsFlow() }.map { rows -> SettingsCodec.decode(rows.associate { it.key to it.value }) }.distinctUntilChanged()

    override val periodDays: Flow<Set<LocalDate>> =
        live { it.periodDaysFlow() }.map { days -> days.mapTo(LinkedHashSet()) { LocalDate.ofEpochDay(it) } as Set<LocalDate> }
            .distinctUntilChanged()

    override val periods: Flow<List<Period>> = periodDays.map { derivePeriods(it) }.distinctUntilChanged()

    override val categories: Flow<List<Category>> = live { it.categoriesFlow() }.map { rows -> rows.map { it.toModel() } }

    override val options: Flow<List<Option>> = live { it.optionsFlow() }.map { rows -> rows.map { it.toModel() } }

    override val customReminders: Flow<List<CustomReminder>> = live { it.remindersFlow() }.map { rows -> rows.map { it.toModel() } }

    override fun entries(from: LocalDate, to: LocalDate): Flow<List<Entry>> =
        live { it.entriesFlow(from.toEpochDay(), to.toEpochDay()) }.map { rows -> rows.map { it.toModel() } }.distinctUntilChanged()

    // ---- Escritura ----

    override suspend fun updateSettings(change: (Settings) -> Settings): Unit = withDb { db ->
        db.withTransaction { writeSettings(db.dao(), change) }
    }

    private suspend fun writeSettings(dao: MiaDao, change: (Settings) -> Settings) {
        val current = SettingsCodec.decode(dao.settings().associate { it.key to it.value })
        val next = SettingsCodec.encode(trackPause(current, change(current), LocalDate.now()))
        dao.clearSettings()
        dao.putSettings(next.map { SettingRow(it.key, it.value) })
    }

    /** Ids de las opciones de flujo que cuentan como regla (el manchado no). */
    private suspend fun periodFlowOptions(dao: MiaDao): Pair<Long, Set<Long>>? {
        val flow = dao.categories().firstOrNull { it.key == Keys.FLOW } ?: return null
        return flow.id to dao.options().filter { it.categoryId == flow.id && it.key in Catalog.PERIOD_FLOW_KEYS }.map { it.id }.toSet()
    }

    /** Quita la marca de regla que puso el flujo si ya no queda ningún flujo de regla ese día. */
    private suspend fun dropFlowMark(dao: MiaDao, date: LocalDate) {
        val (flowId, periodOptions) = periodFlowOptions(dao) ?: return
        val marked = SettingsCodec.decode(dao.settings().associate { it.key to it.value }).periodFromFlow
        val day = date.toEpochDay()
        if (date !in marked || dao.allEntries().any { it.date == day && it.categoryId == flowId && it.optionId in periodOptions }) return
        dao.removePeriodDay(day)
        writeSettings(dao) { it.copy(periodFromFlow = it.periodFromFlow - date) }
    }

    override suspend fun setPeriodDay(date: LocalDate, isPeriod: Boolean): Unit = withDb { db ->
        checkDate(date)
        val dao = db.dao()
        db.withTransaction {
            if (isPeriod) dao.addPeriodDays(listOf(PeriodDayRow(date.toEpochDay())))
            else {
                dao.removePeriodDay(date.toEpochDay())
                periodFlowOptions(dao)?.let { (flowId, options) -> options.forEach { dao.deleteEntry(date.toEpochDay(), flowId, it) } }
            }
            // A partir de aquí la marca es una decisión expresa, no una consecuencia del flujo.
            writeSettings(dao) { it.copy(periodFromFlow = it.periodFromFlow - date) }
        }
    }

    override suspend fun saveEntry(entry: Entry): Unit = withDb { db ->
        checkDate(entry.date)
        val dao = db.dao()
        val category = requireNotNull(dao.category(entry.categoryId)) { "Categoría inexistente" }
        val option = entry.optionId?.let { id -> dao.option(id).also { require(it?.categoryId == entry.categoryId) { "Opción inexistente" } } }
        require(entry.value == null || (entry.value.isFinite() && kotlin.math.abs(entry.value) <= 1_000_000)) { "Valor inválido" }
        require(entry.text == null || entry.text.length <= BackupCodec.MAX_TEXT) { "Texto demasiado largo" }
        db.withTransaction {
            dao.putEntry(entry.toRow())
            // Registrar un flujo de regla (no el manchado) marca el día como regla: una sola fuente para el motor.
            if (category.key == Keys.FLOW && option?.key in Catalog.PERIOD_FLOW_KEYS) {
                if (entry.date.toEpochDay() !in dao.periodDays()) {
                    dao.addPeriodDays(listOf(PeriodDayRow(entry.date.toEpochDay())))
                    writeSettings(dao) { it.copy(periodFromFlow = it.periodFromFlow + entry.date) }
                }
            } else if (category.key == Keys.FLOW) dropFlowMark(dao, entry.date)
        }
    }

    override suspend fun addToCounter(date: LocalDate, categoryId: Long, delta: Double): Unit = withDb { db ->
        checkDate(date)
        require(delta.isFinite())
        db.withTransaction {
            val dao = db.dao()
            val day = date.toEpochDay()
            val current = dao.allEntries().firstOrNull { it.date == day && it.categoryId == categoryId }?.value ?: 0.0
            val next = Math.round((current + delta) * 100.0) / 100.0
            require(kotlin.math.abs(next) <= 1_000_000) { "Valor inválido" }
            if (next <= 0) dao.deleteEntry(day, categoryId, 0L) else dao.putEntry(Entry(date, categoryId, value = next).toRow())
        }
    }

    override suspend fun removeEntry(date: LocalDate, categoryId: Long, optionId: Long?): Unit = withDb { db ->
        db.withTransaction {
            val dao = db.dao()
            dao.deleteEntry(date.toEpochDay(), categoryId, optionId ?: 0L)
            if (dao.category(categoryId)?.key == Keys.FLOW) dropFlowMark(dao, date)
        }
    }

    override suspend fun saveCategory(category: Category): Long = withDb { db ->
        val name = category.name.trim()
        require(name.isNotEmpty() && name.length <= BackupCodec.MAX_NAME) { "Nombre inválido" }
        require(category.emoji.length <= 32 && category.unit.length <= 32) { "Datos inválidos" }
        val dao = db.dao()
        if (category.id == 0L) {
            val position = if (category.position > 0) category.position else dao.maxPosition() + 1
            dao.putCategory(CategoryRow(0, name, category.emoji, category.kind.name, category.unit.trim(),
                builtin = false, hidden = category.hidden, position = position, key = ""))
        } else {
            val old = requireNotNull(dao.category(category.id)) { "Categoría inexistente" }
            // Tipo, clave y origen no cambian: protegen los registros existentes y la lógica que usa las claves.
            dao.putCategory(old.copy(name = name, emoji = category.emoji, unit = category.unit.trim(),
                hidden = category.hidden, position = category.position))
            old.id
        }
    }

    override suspend fun saveOption(option: Option): Long = withDb { db ->
        val name = option.name.trim()
        require(name.isNotEmpty() && name.length <= BackupCodec.MAX_NAME && option.emoji.length <= 32) { "Nombre inválido" }
        val dao = db.dao()
        if (option.id == 0L) {
            val cat = requireNotNull(dao.category(option.categoryId)) { "Categoría inexistente" }
            require(cat.kind == Kind.CHIPS.name) { "Esta categoría no admite opciones" }
            dao.putOption(OptionRow(0, cat.id, name, option.emoji, builtin = false, hidden = option.hidden, key = ""))
        } else {
            val old = requireNotNull(dao.option(option.id)) { "Opción inexistente" }
            dao.putOption(old.copy(name = name, emoji = option.emoji, hidden = option.hidden))
            old.id
        }
    }

    override suspend fun deleteCategory(id: Long): Unit = withDb { db ->
        val dao = db.dao()
        val row = dao.category(id) ?: return@withDb
        if (row.builtin) dao.putCategory(row.copy(hidden = true))
        else db.withTransaction {
            dao.deleteEntriesOfCategory(id); dao.deleteOptionsOf(id); dao.deleteCategory(id)
        }
    }

    override suspend fun deleteOption(id: Long): Unit = withDb { db ->
        val dao = db.dao()
        val row = dao.option(id) ?: return@withDb
        if (row.builtin) dao.putOption(row.copy(hidden = true))
        else db.withTransaction { dao.deleteEntriesOfOption(id); dao.deleteOption(id) }
    }

    override suspend fun saveReminder(reminder: CustomReminder): Long = withDb { db ->
        require(reminder.hour in 0..23 && reminder.minute in 0..59) { "Hora inválida" }
        require(reminder.title.length <= BackupCodec.MAX_NAME) { "Título demasiado largo" }
        val row = reminder.toRow()
        val id = db.dao().putReminder(row)
        if (reminder.id == 0L) id else reminder.id
    }

    override suspend fun deleteReminder(id: Long): Unit = withDb { db -> db.dao().deleteReminder(id) }

    // ---- Copias y borrado ----

    override suspend fun exportBackup(passphrase: CharArray): ByteArray {
        require(BackupCrypto.isAcceptablePassphrase(passphrase)) {
            "La frase de paso debe tener al menos ${BackupCrypto.MIN_PASSPHRASE_CHARS} caracteres o ${BackupCrypto.MIN_PASSPHRASE_WORDS} palabras"
        }
        // El PIN no sale del móvil.
        val plain = withDb(writes = false) { db -> readAll(db).let { BackupCodec.encode(it.copy(settings = it.settings - "pin")) } }
        return try {
            withContext(Dispatchers.Default) { BackupCrypto.encrypt(plain, passphrase) }
        } finally { plain.fill(0) }
    }

    override suspend fun importBackup(data: ByteArray, passphrase: CharArray) {
        // Descifrado y validación completos ANTES de tocar la base: un archivo malo no cambia nada.
        val backup = withContext(Dispatchers.Default) {
            val plain = BackupCrypto.decrypt(data, passphrase)
            try { BackupCodec.decode(plain) } finally { plain.fill(0) }
        }
        withDb { db ->
            // Por si era la copia equivocada. Con la base vacía no hay nada que guardar, y un reintento sin haber
            // apuntado nada entretanto no debe pisar los datos originales.
            val before = readAll(db)
            if (before.isBlank()) SnapshotStore.discardUndo(app)
            else if (!SnapshotStore.canUndo(app) || !SnapshotStore.isLastImport(app, before))
                SnapshotStore.write(app, BuildConfig.VERSION_NAME, before, SnapshotStore.UNDO)
            replaceAll(db, backup)
            SnapshotStore.rememberImport(app, readAll(db))
        }
        KeyLoss.dismiss(app) // restaurada la copia, los restos ilegibles ya no sirven
    }

    override suspend fun canUndoImport(): Boolean = withContext(Dispatchers.IO) { SnapshotStore.canUndo(app) }

    override suspend fun undoImport() {
        withDb { db ->
            val saved = checkNotNull(SnapshotStore.read(app, SnapshotStore.UNDO) as? Stored.Valid) { "No se puede leer" }
            replaceAll(db, saved.snapshot.data)
            SnapshotStore.discardUndo(app)
        }
    }

    override suspend fun wipeAll(): Unit = withContext(Dispatchers.IO) {
        ready.await()
        lock.withLock {
            val old = dbState.value
            val updateCheck = old?.let { runCatching { SettingsCodec.decode(it.dao().settings().associate { r -> r.key to r.value }).updateCheck }.getOrNull() }
            dbState.value = null // antes de cerrar: que ninguna consulta nueva use la base cerrada
            old?.close()
            // «Borrar todo» incluye la copia automática y su clave.
            snapshotJob?.cancel()
            SnapshotStore.delete(app)
            app.deleteDatabase(DbKey.DB_NAME)
            DbKey.dbFiles(app).forEach { it.delete() }
            DbKey.destroy(app) // borrado criptográfico (SEC-STO-08)
            KeyLoss.dismiss(app)
            Reminders.forget(app)
            val db = open() // base nueva y vacía, con el catálogo preconfigurado
            if (updateCheck == false) db.withTransaction { writeSettings(db.dao()) { it.copy(updateCheck = false) } }
            dbState.value = db
        }
    }

    private fun checkDate(d: LocalDate) =
        require(d in BackupCodec.MIN_DATE..BackupCodec.MAX_DATE) { "Fecha fuera de rango" }
}

// ---- Conversión fila <-> modelo ----

private fun CategoryRow.toModel() = Category(id, name, emoji, Kind.entries.firstOrNull { it.name == kind } ?: Kind.CHIPS,
    unit, builtin, hidden, position, key)
private fun Category.toRow() = CategoryRow(id, name, emoji, kind.name, unit, builtin, hidden, position, key)
private fun OptionRow.toModel() = Option(id, categoryId, name, emoji, builtin, hidden, key)
private fun Option.toRow() = OptionRow(id, categoryId, name, emoji, builtin, hidden, key)
private fun EntryRow.toModel() = Entry(LocalDate.ofEpochDay(date), categoryId, optionId.takeIf { it != 0L }, intensity, value, text)
private fun Entry.toRow() = EntryRow(date.toEpochDay(), categoryId, optionId ?: 0L, intensity.coerceIn(0, 3), value, text)
private fun ReminderRow.toModel() = CustomReminder(id, title, hour, minute, decodeDays(days), enabled)
private fun CustomReminder.toRow() = ReminderRow(id, title.trim(), hour, minute, encodeDays(daysOfWeek), enabled)
