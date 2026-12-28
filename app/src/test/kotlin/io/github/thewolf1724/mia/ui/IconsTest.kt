package io.github.thewolf1724.mia.ui

import io.github.thewolf1724.mia.core.Category
import io.github.thewolf1724.mia.core.Kind
import io.github.thewolf1724.mia.core.Option
import io.github.thewolf1724.mia.data.Catalog
import io.github.thewolf1724.mia.ui.icons.IconRefs
import io.github.thewolf1724.mia.ui.icons.MiaIconData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Iconos propios: cobertura del catálogo y compatibilidad con los datos guardados por versiones anteriores. */
class IconsTest {
    private val catalogKeys = Catalog.categories.flatMap { c -> listOf(c.key) + c.options.map { it.key } }

    @Test fun everyCatalogKeyHasItsOwnIcon() {
        val missing = catalogKeys.filter { it !in MiaIconData.labels || MiaIconData.parts[it].isNullOrEmpty() }
        assertTrue(missing.isEmpty(), "Claves sin icono: $missing")
    }

    @Test fun iconsAreValidPaths() = MiaIconData.parts.forEach { (id, parts) ->
        parts.forEach { p ->
            assertTrue(p.d.startsWith("M") && p.d.all { it in "MLCZ0123456789.- " }, "Trazado no normalizado en $id")
            assertTrue((p.fill || p.stroke) && p.alpha in 0.05f..1f && p.width in 1f..2.5f, "Estilo raro en $id")
        }
    }

    @Test fun seedStoresOwnIconIdNotEmoji() = Catalog.categories.forEach { c ->
        assertEquals("mia:${c.key}", c.emoji)
        c.options.forEach { assertEquals("mia:${it.key}", it.emoji) }
    }

    @Test fun builtinRowsFromOldVersionsResolveByKey() {
        // 0.2.0 guardaba el emoji en la fila; la clave manda.
        assertEquals("flow_heavy", IconRefs.forOption(Option(1, 1, "Abundante", "🌊", builtin = true, key = "flow_heavy")))
        assertEquals("mood", IconRefs.forCategory(Category(1, "Ánimo", "🙂", Kind.CHIPS, builtin = true, key = "mood")))
    }

    @Test fun chosenIconWinsOverKey() =
        assertEquals("x_star", IconRefs.forOption(Option(1, 1, "Abundante", "mia:x_star", builtin = true, key = "flow_heavy")))

    @Test fun oldUserEmojisMapToSimilarIcons() {
        assertEquals("x_star", IconRefs.forOption(Option(1, 1, "Propia", "⭐")))
        assertEquals("x_sun", IconRefs.forOption(Option(1, 1, "Propia", "☀️")))
        assertEquals("discharge_unusual", IconRefs.forOption(Option(1, 1, "Propia", "⚠️")))
        assertEquals("desire_high", IconRefs.forOption(Option(1, 1, "Propia", "❤️‍🔥")))
    }

    @Test fun unknownEmojiOrIdFallsBackToGeneric() {
        assertEquals("x_dot", IconRefs.forOption(Option(1, 1, "Propia", "🦄")))
        assertEquals("x_dot", IconRefs.forOption(Option(1, 1, "Propia", "mia:no_existe")))
        assertEquals("x_number", IconRefs.forCategory(Category(1, "Propia", "🦄", Kind.NUMBER)))
        assertEquals("notes", IconRefs.forCategory(Category(1, "Propia", "", Kind.TEXT)))
    }

    @Test fun legacyMapAndGalleryPointToExistingIcons() {
        val bad = IconRefs.LEGACY_EMOJI.values.filter { !IconRefs.exists(it) } +
            IconRefs.gallery.flatMap { it.second }.filter { !IconRefs.exists(it) }
        assertTrue(bad.isEmpty(), "Iconos inexistentes: $bad")
        val inGallery = IconRefs.gallery.flatMap { it.second }.toSet()
        assertEquals(MiaIconData.labels.keys, inGallery, "La galería debe ofrecer todos los iconos")
    }

    @Test fun storedValueFitsDatabaseLimits() =
        MiaIconData.labels.keys.forEach { assertTrue(IconRefs.encode(it).length <= 32, it) }
}
