package io.github.thewolf1724.mia.data

import io.github.thewolf1724.mia.core.Keys
import io.github.thewolf1724.mia.core.Kind

/*
 * Catálogo preconfigurado (redacción propia, nombres genéricos).
 * Las claves son estables: la siembra es idempotente y solo añade lo que falta, así que una versión
 * nueva puede ampliar el catálogo sin tocar lo que la persona haya renombrado, ocultado o creado.
 * Nunca se cambia ni se reutiliza una clave existente.
 */

data class SeedOption(val key: String, val name: String, val emoji: String)
data class SeedCategory(val key: String, val name: String, val emoji: String, val kind: Kind,
    val unit: String = "", val options: List<SeedOption> = emptyList())

private fun o(key: String, name: String, emoji: String) = SeedOption(key, name, emoji)

object Catalog {
    const val PREGNANCY_TEST = "pregnancy_test"
    const val PREGNANCY_POSITIVE = "pregnancy_positive"

    /** Opciones de flujo que significan «tengo la regla» (el manchado no cuenta: no inicia ni alarga un periodo). */
    val PERIOD_FLOW_KEYS = setOf("flow_light", "flow_medium", "flow_heavy", "flow_very_heavy", "flow_clots")

    val categories: List<SeedCategory> = listOf(
        SeedCategory(Keys.FLOW, "Regla", "🩸", Kind.CHIPS, options = listOf(
            o("flow_spotting", "Manchado", "🔸"),
            o("flow_light", "Ligera", "💧"),
            o("flow_medium", "Moderada", "🩸"),
            o("flow_heavy", "Abundante", "🌊"),
            o("flow_very_heavy", "Muy abundante", "🚨"),
            o("flow_clots", "Coágulos", "🔴"),
        )),
        SeedCategory("period_products", "Productos de regla", "🧺", Kind.CHIPS, options = listOf(
            o("product_pad", "Compresa", "🩹"),
            o("product_tampon", "Tampón", "🧷"),
            o("product_cup", "Copa", "🥛"),
            o("product_disc", "Disco", "💿"),
            o("product_underwear", "Ropa interior absorbente", "🩲"),
            o("product_liner", "Salvaslip", "🪶"),
        )),
        SeedCategory(Keys.SYMPTOMS, "Síntomas", "🤒", Kind.CHIPS, options = listOf(
            o("symptoms_none", "Todo bien", "👌"),
            o("symptoms_cramps", "Dolor de regla", "😣"),
            o("symptoms_headache", "Dolor de cabeza", "🤕"),
            o("symptoms_migraine", "Migraña", "🌀"),
            o("symptoms_back", "Dolor de espalda", "🔙"),
            o("symptoms_pelvic", "Dolor pélvico", "📍"),
            o("symptoms_ovulation_pain", "Punzada a un lado", "⚡"),
            o("symptoms_breasts", "Pecho sensible", "🍒"),
            o("symptoms_joints", "Dolor articular", "🦴"),
            o("symptoms_fatigue", "Cansancio", "🥱"),
            o("symptoms_dizziness", "Mareo", "💫"),
            o("symptoms_hot_flashes", "Sofocos", "🔥"),
            o("symptoms_chills", "Escalofríos", "🥶"),
            o("symptoms_cravings", "Antojos", "🍫"),
            o("symptoms_itch", "Picor íntimo", "🫧"),
            o("symptoms_urination", "Molestias al orinar", "🚽"),
        )),
        SeedCategory(Keys.MOOD, "Ánimo", "🙂", Kind.CHIPS, options = listOf(
            o("mood_calm", "Calma", "😌"),
            o("mood_happy", "Alegría", "😊"),
            o("mood_motivated", "Motivación", "💪"),
            o("mood_sensitive", "Sensibilidad", "🥹"),
            o("mood_swings", "Cambios de humor", "🎢"),
            o("mood_irritable", "Irritabilidad", "😠"),
            o("mood_sad", "Tristeza", "😢"),
            o("mood_anxious", "Ansiedad", "😰"),
            o("mood_stressed", "Estrés", "🤯"),
            o("mood_apathy", "Apatía", "😶"),
            o("mood_low_self", "Autoestima baja", "🫥"),
            o("mood_affectionate", "Ganas de mimos", "🤗"),
        )),
        SeedCategory("discharge", "Flujo vaginal", "💦", Kind.CHIPS, options = listOf(
            o("discharge_none", "Sin flujo", "⚪"),
            o("discharge_sticky", "Pegajoso", "🍯"),
            o("discharge_creamy", "Cremoso", "🥛"),
            o("discharge_watery", "Acuoso", "💧"),
            o("discharge_eggwhite", "Elástico y transparente", "🥚"),
            o("discharge_spotting", "Con restos de sangre", "🟤"),
            o("discharge_unusual", "Color u olor inusual", "⚠️"),
        )),
        SeedCategory("sex", "Sexo y deseo", "❤️", Kind.CHIPS, options = listOf(
            o("sex_none", "Sin relaciones", "🚫"),
            o("sex_protected", "Con protección", "🛡️"),
            o("sex_unprotected", "Sin protección", "❤️‍🔥"),
            o("sex_solo", "En solitario", "✋"),
            o("sex_orgasm", "Orgasmo", "✨"),
            o("sex_pain", "Molestias o dolor", "😖"),
            o("desire_high", "Mucho deseo", "🔥"),
            o("desire_normal", "Deseo habitual", "🙂"),
            o("desire_low", "Poco deseo", "🧊"),
        )),
        SeedCategory("digestion", "Digestión", "🍽️", Kind.CHIPS, options = listOf(
            o("digestion_ok", "Normal", "👍"),
            o("digestion_bloating", "Hinchazón", "🎈"),
            o("digestion_nausea", "Náuseas", "🤢"),
            o("digestion_constipation", "Estreñimiento", "🧱"),
            o("digestion_diarrhea", "Diarrea", "💨"),
            o("digestion_gas", "Gases", "🌬️"),
            o("digestion_heartburn", "Acidez", "🔥"),
            o("appetite_high", "Más apetito", "🍕"),
            o("appetite_low", "Menos apetito", "🥄"),
        )),
        SeedCategory(Keys.LH_TEST, "Test de ovulación", "🧪", Kind.CHIPS, options = listOf(
            o("lh_negative", "Negativo", "➖"),
            o(Keys.LH_POSITIVE, "Positivo", "➕"),
            o("lh_unclear", "Dudoso", "❔"),
        )),
        SeedCategory(PREGNANCY_TEST, "Test de embarazo", "🤰", Kind.CHIPS, options = listOf(
            o("pregnancy_negative", "Negativo", "➖"),
            o(PREGNANCY_POSITIVE, "Positivo", "➕"),
            o("pregnancy_unclear", "Dudoso", "❔"),
        )),
        SeedCategory("activity", "Actividad física", "🏃", Kind.CHIPS, options = listOf(
            o("activity_none", "Descanso", "🛋️"),
            o("activity_walk", "Caminar", "🚶"),
            o("activity_run", "Correr", "🏃"),
            o("activity_strength", "Fuerza", "🏋️"),
            o("activity_yoga", "Yoga o estiramientos", "🧘"),
            o("activity_swim", "Nadar", "🏊"),
            o("activity_bike", "Bici", "🚴"),
            o("activity_dance", "Bailar", "💃"),
            o("activity_team", "Deporte en equipo", "⚽"),
        )),
        SeedCategory("medication", "Medicación", "💊", Kind.CHIPS, options = listOf(
            o("med_painkiller", "Analgésico", "💊"),
            o("med_antiinflammatory", "Antiinflamatorio", "🩹"),
            o("med_hormonal", "Anticonceptivo hormonal", "📅"),
            o("med_emergency", "Pastilla del día después", "⏱️"),
            o("med_iron", "Hierro", "🧲"),
            o("med_folic", "Ácido fólico", "🌿"),
            o("med_supplements", "Vitaminas o suplementos", "🍊"),
            o("med_antibiotic", "Antibiótico", "🦠"),
            o("med_antihistamine", "Antialérgico", "🤧"),
            o("med_other", "Otra medicación", "📦"),
        )),
        SeedCategory("sleep", "Sueño", "😴", Kind.CHIPS, options = listOf(
            o("sleep_good", "Dormí bien", "🌙"),
            o("sleep_bad", "Dormí mal", "😵"),
            o("sleep_insomnia", "Insomnio", "🦉"),
            o("sleep_wakeups", "Me desperté de noche", "⏰"),
            o("sleep_dreams", "Sueños intensos", "🌌"),
            o("sleep_nap", "Siesta", "🛏️"),
        )),
        SeedCategory("sleep_hours", "Horas de sueño", "🛌", Kind.NUMBER, unit = "h"),
        SeedCategory("energy", "Energía", "⚡", Kind.CHIPS, options = listOf(
            o("energy_very_low", "Muy baja", "🪫"),
            o("energy_low", "Baja", "🔋"),
            o("energy_normal", "Normal", "🙂"),
            o("energy_high", "Alta", "⚡"),
            o("energy_very_high", "A tope", "🚀"),
        )),
        SeedCategory("skin", "Piel y pelo", "✨", Kind.CHIPS, options = listOf(
            o("skin_good", "Piel bien", "✨"),
            o("skin_dry", "Piel seca", "🏜️"),
            o("skin_oily", "Piel grasa", "💧"),
            o("skin_acne", "Granitos", "🔴"),
            o("skin_sensitive", "Piel sensible", "🌡️"),
            o("hair_oily", "Pelo graso", "💇"),
            o("hair_loss", "Caída de pelo", "🍂"),
        )),
        SeedCategory("other", "Otros", "📌", Kind.CHIPS, options = listOf(
            o("other_travel", "Viaje", "✈️"),
            o("other_ill", "Enfermedad", "🤒"),
            o("other_alcohol", "Alcohol", "🍷"),
            o("other_tobacco", "Tabaco", "🚬"),
            o("other_caffeine", "Cafeína", "☕"),
            o("other_party", "Fiesta o trasnoche", "🎉"),
            o("other_routine", "Cambio de rutina", "🔄"),
            o("other_doctor", "Cita médica", "🩺"),
            o("other_diet", "Cambio de alimentación", "🥗"),
        )),
        SeedCategory(Keys.WATER, "Agua", "💧", Kind.COUNTER, unit = "vasos"),
        SeedCategory(Keys.WEIGHT, "Peso", "⚖️", Kind.NUMBER, unit = "kg"),
        SeedCategory(Keys.TEMPERATURE, "Temperatura basal", "🌡️", Kind.NUMBER, unit = "°C"),
        SeedCategory(Keys.NOTES, "Notas", "📝", Kind.TEXT),
    )
}
