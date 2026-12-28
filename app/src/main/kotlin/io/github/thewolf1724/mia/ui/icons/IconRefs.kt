package io.github.thewolf1724.mia.ui.icons

import io.github.thewolf1724.mia.core.Category
import io.github.thewolf1724.mia.core.Kind
import io.github.thewolf1724.mia.core.Option
import io.github.thewolf1724.mia.data.Catalog

/*
 * Qué icono propio lleva cada categoría u opción. Sin Compose, para poder probarlo en la JVM.
 *
 * La base guarda en el campo `emoji` (sin migraciones): "mia:<id>" para lo nuevo; las filas antiguas conservan su
 * emoji. Orden de resolución:
 *   1. "mia:<id>" elegido por la persona (o sembrado así en instalaciones nuevas), si el icono existe;
 *   2. la clave estable del catálogo (lo preconfigurado de versiones anteriores, que aún guarda un emoji);
 *   3. el emoji antiguo de algo creado por la persona, traducido al icono más parecido;
 *   4. un icono genérico según el tipo.
 * Nunca se muestra el emoji: solo se usa para elegir icono.
 */
object IconRefs {
    const val PREFIX = Catalog.ICON_PREFIX

    fun encode(id: String) = PREFIX + id

    fun exists(id: String) = id in MiaIconData.labels

    fun resolve(key: String, stored: String, fallback: String): String {
        if (stored.startsWith(PREFIX)) stored.removePrefix(PREFIX).takeIf(::exists)?.let { return it }
        if (key.isNotEmpty() && exists(key)) return key
        LEGACY_EMOJI[normalize(stored)]?.let { return it }
        return fallback
    }

    fun forCategory(c: Category) = resolve(c.key, c.emoji, genericFor(c.kind))

    fun forOption(o: Option) = resolve(o.key, o.emoji, "x_dot")

    fun genericFor(kind: Kind) = when (kind) {
        Kind.CHIPS -> "x_tag"
        Kind.NUMBER -> "x_number"
        Kind.COUNTER -> "x_counter"
        Kind.TEXT -> "notes"
    }

    /** Galería para elegir icono: los generales y después los de cada categoría del catálogo. */
    val gallery: List<Pair<String, List<String>>> by lazy {
        listOf("Generales" to MiaIconData.labels.keys.filter { it.startsWith("x_") }) +
            Catalog.categories.map { c -> c.name to (listOf(c.key) + c.options.map { it.key }).filter(::exists) }
    }

    /** Sin selectores de variación: «⚠️» y «⚠» son el mismo emoji. */
    fun normalize(s: String) = s.trim().replace("\uFE0F", "")

    /** Emojis antiguos (catálogo de 0.1–0.2 y sugerencias del selector) -> icono propio. */
    val LEGACY_EMOJI: Map<String, String> = listOf(
        // sugerencias del selector de 0.1–0.2
        "⭐" to "x_star", "💊" to "med_painkiller", "🤕" to "symptoms_headache", "😴" to "sleep", "🏃" to "activity_run",
        "☕" to "other_caffeine", "💇" to "skin", "🩹" to "symptoms", "🌸" to "x_flower", "🍓" to "other_diet",
        "🥑" to "other_diet", "🧘" to "activity_yoga", "📚" to "x_book", "🎧" to "x_music", "🌧" to "x_rain",
        "☀" to "x_sun", "💤" to "sleep_nap", "🥰" to "mood_affectionate", "😤" to "mood_irritable",
        "🤧" to "med_antihistamine", "🍷" to "other_alcohol", "🚴" to "activity_bike", "🧴" to "x_lotion", "🩺" to "other_doctor",
        // catálogo antiguo
        "🩸" to "flow", "🔸" to "flow_spotting", "💧" to "water", "🌊" to "flow_heavy", "🚨" to "flow_very_heavy",
        "🔴" to "flow_clots", "🧺" to "period_products", "🧷" to "product_tampon", "🥛" to "product_cup",
        "💿" to "product_disc", "🩲" to "product_underwear", "🪶" to "product_liner", "🤒" to "symptoms",
        "👌" to "symptoms_none", "😣" to "symptoms_cramps", "🌀" to "symptoms_migraine", "🔙" to "symptoms_back",
        "📍" to "symptoms_pelvic", "📌" to "other", "⚡" to "energy", "🍒" to "symptoms_breasts", "🦴" to "symptoms_joints",
        "🥱" to "symptoms_fatigue", "💫" to "symptoms_dizziness", "🔥" to "symptoms_hot_flashes", "🥶" to "symptoms_chills",
        "🍫" to "symptoms_cravings", "🫧" to "symptoms_itch", "🚽" to "symptoms_urination", "🙂" to "mood",
        "😌" to "mood_calm", "😊" to "mood_happy", "💪" to "mood_motivated", "🥹" to "mood_sensitive", "🎢" to "mood_swings",
        "😠" to "mood_irritable", "😢" to "mood_sad", "😰" to "mood_anxious", "🤯" to "mood_stressed", "😶" to "mood_apathy",
        "🫥" to "mood_low_self", "🤗" to "mood_affectionate", "💦" to "discharge", "⚪" to "discharge_none",
        "🍯" to "discharge_sticky", "🥚" to "discharge_eggwhite", "🟤" to "discharge_spotting", "⚠" to "discharge_unusual",
        "❤" to "x_heart", "🚫" to "sex_none", "🛡" to "sex_protected", "❤\u200D🔥" to "desire_high", "✋" to "sex_solo",
        "✨" to "sex_orgasm", "😖" to "sex_pain", "🧊" to "desire_low", "🍽" to "digestion", "👍" to "digestion_ok",
        "🎈" to "digestion_bloating", "🤢" to "digestion_nausea", "🧱" to "digestion_constipation", "💨" to "digestion_diarrhea",
        "🌬" to "digestion_gas", "🍕" to "appetite_high", "🥄" to "appetite_low", "🧪" to "lh_test", "➖" to "lh_negative",
        "➕" to "lh_positive", "❔" to "lh_unclear", "🤰" to "pregnancy_test", "🛋" to "activity_none", "🚶" to "activity_walk",
        "🏋" to "activity_strength", "🏊" to "activity_swim", "💃" to "activity_dance", "⚽" to "activity_team",
        "📅" to "x_calendar", "⏱" to "med_emergency", "🧲" to "med_iron", "🌿" to "med_folic", "🍊" to "med_supplements",
        "🦠" to "med_antibiotic", "📦" to "med_other", "🌙" to "sleep_good", "😵" to "sleep_bad", "🦉" to "sleep_insomnia",
        "⏰" to "sleep_wakeups", "🌌" to "sleep_dreams", "🛏" to "sleep_nap", "🛌" to "sleep_hours", "🪫" to "energy_very_low",
        "🔋" to "energy_low", "🚀" to "energy_very_high", "🏜" to "skin_dry", "🌡" to "temperature", "🍂" to "hair_loss",
        "✈" to "other_travel", "🚬" to "other_tobacco", "🎉" to "other_party",
        "🔄" to "other_routine", "🥗" to "other_diet", "⚖" to "weight", "📝" to "notes",
    ).toMap()
}
