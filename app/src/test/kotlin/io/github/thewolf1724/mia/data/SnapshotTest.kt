package io.github.thewolf1724.mia.data

import io.github.thewolf1724.mia.security.BackupCrypto
import io.github.thewolf1724.mia.security.AppPin
import io.github.thewolf1724.mia.engine.Mode
import io.github.thewolf1724.mia.core.trackPause
import io.github.thewolf1724.mia.core.Category
import io.github.thewolf1724.mia.core.Entry
import io.github.thewolf1724.mia.core.Kind
import io.github.thewolf1724.mia.core.Settings
import java.time.LocalDate
import javax.crypto.KeyGenerator
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Solo datos ficticios. */
class SnapshotTest {
    private fun key() = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private fun d(n: Int) = LocalDate.of(2026, 1, 1).plusDays(n.toLong())
    private val category = Category(1, "Prueba", "x", Kind.CHIPS)
    private val data = BackupData(
        SettingsCodec.encode(Settings(onboardingDone = true, lockEnabled = true)),
        listOf(category), emptyList(), listOf(Entry(d(1), 1)), setOf(d(1), d(2)), emptyList(),
    )
    private val blank = BackupData(SettingsCodec.encode(Settings()), listOf(category), emptyList(), emptyList(), emptySet(), emptyList())

    @Test fun roundTrip() {
        val key = key()
        val opened = openSnapshot(sealSnapshot("0.4.0", data, key), key)!!
        assertEquals("0.4.0", opened.version)
        assertEquals(data, opened.data)
    }

    @Test fun anyTamperingOrForeignKeyIsRejected() {
        val key = key()
        val sealed = sealSnapshot("0.4.0", data, key)
        for (i in sealed.indices) {
            val bad = sealed.copyOf().also { it[i] = (it[i] + 1).toByte() }
            assertNull(openSnapshot(bad, key), "byte $i")
        }
        assertNull(openSnapshot(sealed.copyOf(sealed.size - 1), key))
        assertNull(openSnapshot(sealed, key()))
        assertNull(openSnapshot(ByteArray(0), key))
    }

    @Test fun restoresOnlyWhenNeeded() {
        val saved = Snapshot("0.4.0", data)
        val less = data.copy(periodDays = setOf(d(1)))
        fun needs(now: BackupData, version: String, checked: String? = null, stale: Boolean = false) =
            needsRestore(saved, now, version, checked, stale)
        assertTrue(needs(less, "0.5.0"))
        assertFalse(needs(less, "0.4.1"), "un parche o un borrado normal no restaura")
        assertFalse(needs(less, "0.5.0", checked = "0.5.0"), "cada versión se comprueba una sola vez")
        assertFalse(needs(less, "0.5.0", stale = true), "hubo cambios sin copiar")
        assertFalse(needs(data, "0.5.0"))
        assertFalse(needs(data.copy(periodDays = data.periodDays + d(9)), "0.5.0"))
        assertTrue(needs(blank, "0.4.0", checked = "0.4.0", stale = true), "base vacía")
        assertFalse(needsRestore(Snapshot("0.4.0", blank), blank, "0.5.0", null, false))
    }

    @Test fun privacySettingsAndOwnItemsAreCompared() {
        val discreetOff = data.copy(settings = SettingsCodec.encode(Settings(onboardingDone = true, lockEnabled = true, discreetNotifications = false)))
        assertTrue(lostSomething(data, discreetOff))
        assertTrue(lostSomething(data, data.copy(categories = listOf(category.copy(unit = "ml")))))
        val transient = data.copy(settings = SettingsCodec.encode(Settings(onboardingDone = true, lockEnabled = true, lastBackup = d(3))))
        assertFalse(lostSomething(data, transient))
    }

    @Test fun incoherentMergeFallsBackToTheCopy() {
        val clash = data.copy(categories = listOf(category.copy(id = 7, key = "flow"), category.copy(id = 8, key = "flow")),
            periodDays = setOf(d(9)))
        assertEquals(data, mergeSnapshot(data, clash))
    }

    @Test fun appPinAndPassphraseRules() {
        val stored = AppPin.create("483920".toCharArray())
        assertTrue(AppPin.matches("483920".toCharArray(), stored))
        assertFalse(AppPin.matches("483921".toCharArray(), stored))
        assertEquals(0, AppPin.delaySeconds(4))
        assertEquals(30, AppPin.delaySeconds(5))
        assertEquals(3600, AppPin.delaySeconds(100))
        assertFalse(BackupCrypto.isAcceptablePassphrase("121212121212".toCharArray()))
        assertFalse(BackupCrypto.isAcceptablePassphrase("123456789012".toCharArray()))
        assertNull(keepPrivacy(Settings(), Settings(pin = "a:b")).pin, "un PIN ajeno no se impone")
    }

    @Test fun automaticMergeKeepsTheAppPin() {
        val before = data.copy(settings = SettingsCodec.encode(Settings(onboardingDone = true, lockEnabled = true, pin = "a:b")))
        val now = data.copy(periodDays = setOf(d(9)), settings = SettingsCodec.encode(Settings(onboardingDone = true)))
        assertEquals("a:b", SettingsCodec.decode(mergeSnapshot(before, now).settings).pin)
    }

    @Test fun pausedModesAreRemembered() {
        val start = trackPause(Settings(), Settings(mode = Mode.PREGNANCY), d(0))
        assertEquals(listOf(d(0) to d(200)), trackPause(start, start.copy(mode = Mode.CYCLE), d(200)).pauses)
    }

    @Test fun looseBleedingDoesNotStretchThePeriod() {
        assertEquals(d(2), derivePeriods(listOf(d(0), d(1), d(2), d(8))).single().end)
    }

    @Test fun hugeIdentifiersAreRejected() {
        val bad = data.copy(categories = listOf(category.copy(id = Long.MAX_VALUE)), entries = emptyList())
        assertTrue(runCatching { BackupCodec.validate(bad) }.isFailure)
    }

    @Test fun mergeKeepsWhatWasAddedLater() {
        val now = data.copy(entries = listOf(Entry(d(5), 1)), periodDays = setOf(d(9)),
            settings = SettingsCodec.encode(Settings(onboardingDone = true)))
        val merged = mergeSnapshot(data, now)
        assertEquals(setOf(d(1), d(2), d(9)), merged.periodDays)
        assertEquals(listOf(Entry(d(1), 1), Entry(d(5), 1)), merged.entries)
        assertTrue(SettingsCodec.decode(merged.settings).lockEnabled)
        assertFalse(lostSomething(data, merged))
    }
}
