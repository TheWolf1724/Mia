# Módulos y propiedad
- `engine/` — Kotlin puro. API fija en `Api.kt`; implementación `CyclePredictor.predict(input, today): Forecast`.
- `app/.../core/` — contratos (`Model.kt`, `Forecasting.kt`). No se cambian sin coordinar.
- `app/.../data/`, `security/` — Room + SQLCipher, clave en Keystore, copias cifradas, catálogo preconfigurado. Entrada: `createRepository(context)`.
- `app/.../reminders/` — `Reminders.init(context)`, `Reminders.reschedule(context)`, `AlarmReceiver`, `ActionReceiver`, `BootReceiver`.
- `app/.../ui/` — Compose. `MainActivity` (FragmentActivity). Repositorio: `(application as MiaApp).repository`.
- Compilar solo con `./build.sh` (limitado y en exclusiva).
