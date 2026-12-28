# 0001 — Lenguaje y pila técnica (propuesta, 28 dic 2026)
**Decisión:** Kotlin + Jetpack Compose, nativo. minSdk por confirmar, targetSdk 35.
**Por qué no Rust:** la carga de esta app (pocos miles de registros) no lo justifica. Rust obligaría a puentes JNI/UniFFI, APK mayor y más superficie de fallo; Kotlin ya es seguro en memoria y es el camino oficial de Android para interfaz, notificaciones y almacenamiento.
**Piezas previstas:** Room + SQLCipher con clave en Android Keystore; AlarmManager/WorkManager para recordatorios; R8 y Baseline Profiles; motor de predicción en un módulo Kotlin puro, testeable sin móvil.
**Estado:** aprobada el 28 dic 2026 (la elección se dejó a criterio del asistente).
