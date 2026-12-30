package io.github.thewolf1724.mia.data

import io.github.thewolf1724.mia.core.Category
import io.github.thewolf1724.mia.core.CustomReminder
import io.github.thewolf1724.mia.core.Entry
import io.github.thewolf1724.mia.core.Keys
import io.github.thewolf1724.mia.core.Kind
import io.github.thewolf1724.mia.core.Option
import io.github.thewolf1724.mia.core.Settings
import io.github.thewolf1724.mia.engine.Mode
import io.github.thewolf1724.mia.engine.Period
import io.github.thewolf1724.mia.security.BackupCrypto
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Solo datos ficticios. */
class PeriodDerivationTest {
    private fun d(day: Int) = LocalDate.of(2026, 1, 1).plusDays(day.toLong())

    @Test fun empty() = assertEquals(emptyList(), derivePeriods(emptySet()))

    @Test fun consecutiveDaysFormOnePeriod() =
        assertEquals(listOf(Period(d(0), d(4))), derivePeriods((0..4).map(::d)))

    @Test fun oneDayGapDoesNotSplit() =
        assertEquals(listOf(Period(d(0), d(5))), derivePeriods(listOf(d(0), d(1), d(3), d(4), d(5))))

    @Test fun twoDayGapSplits() =
        assertEquals(listOf(Period(d(0), d(1)), Period(d(12), d(13))), derivePeriods(listOf(d(0), d(1), d(12), d(13))))

    @Test fun closeStartsAreTheSamePeriod() =
        assertEquals(listOf(Period(d(0), d(4))), derivePeriods(listOf(d(0), d(1), d(4))))

    @Test fun ongoingPeriodIsAskedTheNextDaysOnly() {
        val periods = listOf(Period(d(0), d(0)))
        assertEquals(periods[0], ongoingPeriod(periods, d(1), null))
        assertEquals(periods[0], ongoingPeriod(periods, d(2), null))
        assertEquals(null, ongoingPeriod(periods, d(0), null))
        assertEquals(null, ongoingPeriod(periods, d(3), null))
        assertEquals(null, ongoingPeriod(periods, d(1), d(0)))
    }

    @Test fun unorderedInputAndSeveralCycles() {
        val days = (28..32).map(::d) + (0..4).map(::d) + (57..60).map(::d) + listOf(d(2))
        assertEquals(listOf(Period(d(0), d(4)), Period(d(28), d(32)), Period(d(57), d(60))), derivePeriods(days.shuffled()))
    }

    @Test fun singleDay() = assertEquals(listOf(Period(d(10), d(10))), derivePeriods(listOf(d(10))))
}

class SettingsCodecTest {
    @Test fun roundTrip() {
        val s = Settings(onboardingDone = true, mode = Mode.TRYING, typicalCycle = 30, typicalPeriod = 6, lutealLength = 13,
            birthYear = 1995, showFertile = false, lockEnabled = true, periodReminderTimes = listOf(480, 1200),
            dailyReminder = true, dailyReminderTime = 600, fertileReminder = true, periodSnoozedUntil = LocalDate.of(2026, 3, 4),
            periodEndedOn = LocalDate.of(2026, 3, 1),
            confirmedLong = setOf(LocalDate.of(2026, 1, 1)), pregnancyAsked = LocalDate.of(2026, 2, 1),
            lastBackup = LocalDate.of(2026, 2, 2), updateCheck = false, periodFromFlow = setOf(LocalDate.of(2026, 3, 2), LocalDate.of(2026, 3, 3)))
        assertEquals(s, SettingsCodec.decode(SettingsCodec.encode(s)))
        assertEquals(Settings(), SettingsCodec.decode(SettingsCodec.encode(Settings())))
    }

    @Test fun invalidValuesFallBackToDefaults() {
        val s = SettingsCodec.decode(mapOf("mode" to "NOPE", "typicalCycle" to "999", "periodEarlyDays" to "x",
            "periodReminderTimes" to "60,abc,5000", "unknown" to "1", "periodSnoozedUntil" to "ayer"))
        assertEquals(Mode.CYCLE, s.mode); assertEquals(null, s.typicalCycle)
        assertEquals(Settings().periodEarlyDays, s.periodEarlyDays)
        assertEquals(listOf(60), s.periodReminderTimes); assertEquals(null, s.periodSnoozedUntil)
    }

    @Test fun emptyReminderTimesSurvive() =
        assertEquals(emptyList(), SettingsCodec.decode(SettingsCodec.encode(Settings(periodReminderTimes = emptyList()))).periodReminderTimes)
}

class CatalogTest {
    @Test fun keysAreUniqueAndRequiredOnesExist() {
        val catKeys = Catalog.categories.map { it.key }
        assertEquals(catKeys.size, catKeys.toSet().size)
        val optKeys = Catalog.categories.flatMap { c -> c.options.map { it.key } }
        assertEquals(optKeys.size, optKeys.toSet().size)
        listOf(Keys.FLOW, Keys.SYMPTOMS, Keys.MOOD, Keys.TEMPERATURE, Keys.WEIGHT, Keys.WATER, Keys.NOTES, Keys.LH_TEST)
            .forEach { assertTrue(it in catKeys, it) }
        assertTrue(Catalog.categories.first { it.key == Keys.LH_TEST }.options.any { it.key == Keys.LH_POSITIVE })
        assertEquals(Kind.COUNTER, Catalog.categories.first { it.key == Keys.WATER }.kind)
        assertEquals(Kind.NUMBER, Catalog.categories.first { it.key == Keys.TEMPERATURE }.kind)
        assertEquals(Kind.TEXT, Catalog.categories.first { it.key == Keys.NOTES }.kind)
        Catalog.categories.forEach { c -> assertEquals(c.kind == Kind.CHIPS, c.options.isNotEmpty(), c.key) }
    }
}

class BackupTest {
    private val pass = "caballo bateria grapa correcta".toCharArray()
    private val iters = BackupCrypto.MIN_ITERATIONS // rápido en tests; el formato guarda las iteraciones

    private fun sample() = BackupData(
        settings = SettingsCodec.encode(Settings(onboardingDone = true, typicalCycle = 29)),
        categories = listOf(
            Category(1, "Regla", "🩸", Kind.CHIPS, builtin = true, key = Keys.FLOW),
            Category(2, "Temperatura", "🌡️", Kind.NUMBER, "°C", builtin = true, position = 1, key = Keys.TEMPERATURE),
            Category(3, "Mi categoría", "🦄", Kind.CHIPS, position = 2),
            Category(4, "Notas", "📝", Kind.TEXT, position = 3, key = Keys.NOTES, hidden = true),
        ),
        options = listOf(Option(10, 1, "Ligera", "💧", builtin = true, key = "flow_light"), Option(11, 3, "Opción propia ñ", "✨")),
        entries = listOf(
            Entry(LocalDate.of(2026, 1, 2), 1, 10, intensity = 2),
            Entry(LocalDate.of(2026, 1, 2), 2, null, value = 36.55),
            Entry(LocalDate.of(2026, 1, 3), 3, 11),
            Entry(LocalDate.of(2026, 1, 3), 4, null, text = "Texto ficticio con emojis 🌸 y acentos áéí"),
        ),
        periodDays = setOf(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 2)),
        reminders = listOf(CustomReminder(5, "Pastilla", 21, 30, setOf(1, 3, 5), enabled = false)),
    )

    @Test fun yearsOfFlowDatesStillExport() {
        val dates = (0 until 1000).map { LocalDate.of(2020, 1, 1).plusDays(it.toLong()) }.toSet()
        val data = sample().copy(settings = SettingsCodec.encode(Settings(periodFromFlow = dates, confirmedLong = dates)))
        val restored = BackupCodec.decode(BackupCodec.encode(data))
        val kept = SettingsCodec.decode(restored.settings).periodFromFlow
        assertEquals(400, kept.size)
        assertTrue(dates.maxOf { it } in kept)
    }

    @Test fun restoringNeverRelaxesPrivacy() {
        val merged = keepPrivacy(Settings(lockEnabled = true, updateCheck = false), Settings(discreetNotifications = false))
        assertTrue(merged.lockEnabled && merged.discreetNotifications)
        assertFalse(merged.updateCheck)
    }

    @Test fun codecRoundTrip() = assertEquals(sample(), BackupCodec.decode(BackupCodec.encode(sample())))

    @Test fun encryptedRoundTrip() {
        val file = BackupCrypto.encrypt(BackupCodec.encode(sample()), pass, iters)
        assertEquals(sample(), BackupCodec.decode(BackupCrypto.decrypt(file, pass)))
        // El contenido no aparece en claro en el archivo.
        assertFalse(String(file, Charsets.ISO_8859_1).contains("Texto ficticio"))
    }

    @Test fun differentSaltAndNonceEachTime() {
        val plain = BackupCodec.encode(sample())
        assertFalse(BackupCrypto.encrypt(plain, pass, iters).contentEquals(BackupCrypto.encrypt(plain, pass, iters)))
    }

    @Test fun wrongPassphraseFails() {
        val file = BackupCrypto.encrypt(BackupCodec.encode(sample()), pass, iters)
        assertFailsWith<IllegalArgumentException> { BackupCrypto.decrypt(file, "otra frase distinta del todo".toCharArray()) }
    }

    @Test fun anyTamperingFails() {
        val file = BackupCrypto.encrypt(BackupCodec.encode(sample()), pass, iters)
        // Cabecera (autenticada como AAD) y cuerpo.
        for (pos in listOf(7, 12, 30, BackupCrypto.HEADER_SIZE + 1, file.size - 1)) {
            val bad = file.copyOf().also { it[pos] = (it[pos].toInt() xor 1).toByte() }
            assertFailsWith<IllegalArgumentException>("posición $pos") { BackupCrypto.decrypt(bad, pass) }
        }
        assertFailsWith<IllegalArgumentException> { BackupCrypto.decrypt(file.copyOf(file.size - 5), pass) }
        assertFailsWith<IllegalArgumentException> { BackupCrypto.decrypt(ByteArray(10), pass) }
        assertFailsWith<IllegalArgumentException> { BackupCrypto.decrypt("hola".toByteArray() + ByteArray(100), pass) }
    }

    @Test fun iterationsOutOfRangeRejected() {
        val file = BackupCrypto.encrypt(BackupCodec.encode(sample()), pass, iters)
        val bad = file.copyOf().also { it[8] = 0x7F } // iteraciones enormes: se rechazan antes de derivar
        assertFailsWith<IllegalArgumentException> { BackupCrypto.decrypt(bad, pass) }
    }

    @Test fun nfcNormalization() {
        val composed = "contraseña larga ñ".toCharArray()
        val decomposed = "contrasen\u0303a larga n\u0303".toCharArray()
        val file = BackupCrypto.encrypt(BackupCodec.encode(sample()), composed, iters)
        assertEquals(sample(), BackupCodec.decode(BackupCrypto.decrypt(file, decomposed)))
    }

    @Test fun passphraseRules() {
        assertFalse(BackupCrypto.isAcceptablePassphrase("corta".toCharArray()))
        assertTrue(BackupCrypto.isAcceptablePassphrase("doce-caracte".toCharArray()))
        assertTrue(BackupCrypto.isAcceptablePassphrase("a b c d e".toCharArray()))
    }

    @Test fun invalidContentRejected() {
        val s = sample()
        val cases = listOf(
            s.copy(entries = s.entries + Entry(LocalDate.of(2026, 1, 5), 99, null)),          // categoría inexistente
            s.copy(entries = s.entries + Entry(LocalDate.of(2026, 1, 5), 3, 10)),            // opción de otra categoría
            s.copy(entries = s.entries + Entry(LocalDate.of(2026, 1, 5), 1, 10, intensity = 7)),
            s.copy(entries = s.entries + Entry(LocalDate.of(2200, 1, 5), 2, null, value = 1.0)),
            s.copy(entries = s.entries + Entry(LocalDate.of(2026, 1, 5), 2, null, value = Double.NaN)),
            s.copy(entries = s.entries + s.entries.first()),                                    // duplicado
            s.copy(options = s.options + Option(12, 2, "Opción en NUMBER", "")),
            s.copy(categories = s.categories + Category(1, "Repetida", "", Kind.TEXT)),
            s.copy(categories = s.categories + Category(9, "", "", Kind.TEXT)),
            s.copy(reminders = listOf(CustomReminder(1, "x", 25, 0))),
        )
        cases.forEachIndexed { i, c -> assertFailsWith<IllegalArgumentException>("caso $i") { BackupCodec.validate(c) } }
    }

    @Test fun malformedPayloadRejected() {
        val good = BackupCodec.encode(sample())
        assertFailsWith<IllegalArgumentException> { BackupCodec.decode(good.copyOf(good.size - 3)) }    // truncado
        assertFailsWith<IllegalArgumentException> { BackupCodec.decode(good + byteArrayOf(0)) }          // sobrante
        assertFailsWith<IllegalArgumentException> { BackupCodec.decode(ByteArray(0)) }
        val hugeCount = good.copyOf().also { it[8] = 0x7F }                                               // nº de ajustes absurdo
        assertFailsWith<IllegalArgumentException> { BackupCodec.decode(hugeCount) }
        // Ruido aleatorio nunca debe provocar otra excepción ni colgar.
        val rnd = java.util.Random(1)
        repeat(300) {
            val noisy = good.copyOf().also { b -> repeat(3) { b[rnd.nextInt(b.size)] = rnd.nextInt(256).toByte() } }
            runCatching { BackupCodec.decode(noisy) }.exceptionOrNull()?.let { assertTrue(it is IllegalArgumentException, it.toString()) }
        }
    }

    @Test fun reminderDaysCodec() {
        assertEquals("1,3,7", encodeDays(setOf(7, 3, 1, 9)))
        assertEquals(setOf(1, 3, 7), decodeDays("1, 3,7,x,0"))
        assertContentEquals(listOf<Int>(), decodeDays("").toList())
    }
}
