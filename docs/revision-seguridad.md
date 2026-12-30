# Revisión de integración, código y seguridad (28 dic 2026)

> Desde la 0.4.0 la app sí pide INTERNET y REQUEST_INSTALL_PACKAGES, solo para el actualizador
> (ver decisiones/0003). Lo de abajo describe la revisión de la 0.1.0.

Alcance: todo `engine/` y `app/` (core, data, security, reminders, ui), manifiesto fusionado y reglas R8.
Compilación verificada con `./build.sh :engine:test :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease`
(todo correcto; 36 tests de app + tests del motor en verde). Manifiesto final comprobado con `aapt2 dump permissions`:
**no pide INTERNET** (solo POST_NOTIFICATIONS, RECEIVE_BOOT_COMPLETED, USE_BIOMETRIC, SCHEDULE_EXACT_ALARM,
USE_FINGERPRINT —lo añade androidx.biometric— y el permiso interno DYNAMIC_RECEIVER_NOT_EXPORTED de AndroidX).

## 1. Integración entre módulos

| # | Problema | Corrección |
|---|----------|------------|
| I1 | Marcar en «Regla» una opción de flujo (Ligera, Moderada…) no marcaba el día como regla: el motor no lo veía. | `RoomMiaRepository.saveEntry` marca el día en la misma transacción si la opción está en `Catalog.PERIOD_FLOW_KEYS` (ligera, moderada, abundante, muy abundante, coágulos). El **manchado no cuenta**. Quitar el flujo no desmarca el día (puede haberse marcado a mano). |
| I2 | Fecha prevista incoherente: los recordatorios calculaban la previsión al final de la última regla; la UI usaba la de hoy, que al acercarse la fecha se desplaza (mediana condicionada) y con retraso se mueve a mañana. Podía decir «regla en 2 días» mientras la notificación decía «hoy es el día previsto». | Nuevo `core/Forecasting.kt`: `outlook(today)` / `buildOutlook()` (puro, con tests). `expectedPeriod` = previsión al terminar la última regla; `daysLate` = días desde esa fecha (coincide con el `daysLate` del motor). Mientras no hay retraso, el próximo periodo de `forecast` se alinea con esa fecha, así Hoy, Calendario, Análisis y recordatorios dicen lo mismo. Con retraso, Hoy muestra «Fecha prevista: X» + «Retraso de N días». |
| I3 | La UI no usaba `security.KeyLoss`: tras perder la clave del Keystore, MIA arrancaba vacía sin explicar nada. | Diálogo «No se pueden leer tus datos anteriores» con **Restaurar copia** (flujo de importación reutilizable `rememberImportBackup`), **Más tarde** y **Descartar** (con confirmación). Restaurar una copia limpia los restos `.lost`. |
| I4 | La UI exigía 8 caracteres de frase y `data/` 12 caracteres o 5 palabras: la exportación fallaba con un error genérico. | La UI usa `BackupCrypto.isAcceptablePassphrase` y muestra la regla exacta. |
| I5 | Permisos: alarmas exactas solo en Recordatorios; notificaciones sin salida si Android ya no deja volver a preguntar. | `PermissionCards()` (notificaciones + alarmas exactas) en Recordatorios y en la bienvenida; si el sistema ya denegó, abre los ajustes de notificaciones de la app. Al volver con el permiso concedido se reprograma. `BootReceiver` escucha también `SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED`. |
| I6 | Días de la semana. | Verificado: 1 = lunes … 7 = domingo en `data/` (`encodeDays`), `ReminderLogic` (`dayOfWeek.value`) y la UI (`DayOfWeek.of(d)`). Sin cambios. |

## 2. Fallos en ejecución

| # | Hallazgo | Estado |
|---|----------|--------|
| R1 | Si la base no se abre (Keystore averiado, error transitorio), los Flows no emiten nunca: la app se quedaba en blanco y los receptores colgados hasta que Android los mata. | Corregido: `MiaRepository.awaitOpen()`; la UI muestra una pantalla de error (sin borrar nada) y los receptores tienen `withTimeout(9 s)` dentro de `goAsync`. |
| R2 | Exportar/importar corrían en `rememberCoroutineScope`: al girar el móvil o cambiar de pestaña se cancelaban (archivo vacío). | Corregido: corren en `appScope` (ámbito de proceso) y el estado «ocupado» vive en `BackupState`. |
| R3 | Abrir el selector de archivos sin app de documentos lanzaba `ActivityNotFoundException` (cierre). | Corregido: `Session.launchPicker` lo captura y avisa. |
| R4 | El informe para el médico se escribía en el hilo principal. | Corregido: se escribe en IO; si falla se borra el archivo vacío. |
| R5 | Los recordatorios solo observaban registros hasta el día de arranque del proceso: tras medianoche, registrar no reprogramaba. | Corregido: se observa hasta `BackupCodec.MAX_DATE`. |
| R6 | La pantalla de bloqueo pedía huella en cada `onResume`: al cancelar en Android < 11 (el PIN se pide en otra actividad) entraba en bucle. | Corregido: se pide una vez por vuelta a primer plano. |

## 3. Bloqueo de la app

Revisado: recreación de actividad (`Session` vive en el proceso; tras matar el proceso vuelve a estar bloqueada), recientes,
receptores, acciones de notificación y selector de archivos.

| # | Hallazgo | Estado |
|---|----------|--------|
| B1 | `FLAG_SECURE` se ponía tras leer los ajustes: el primer fotograma y la miniatura podían salir sin protección. | Corregido: se pone en `onCreate` y se quita solo si el bloqueo está desactivado. Los diálogos de Compose heredan la política segura. |
| B2 | Las acciones de la notificación («Sí, me ha venido», «Silenciar»…) escriben datos sin pasar por el bloqueo. | Mitigado: en Android 12+ `setAuthenticationRequired(true)` exige desbloquear el móvil. No revelan datos. En Android 8–11 se pueden pulsar con el móvil bloqueado solo si la notificación es visible (con texto discreto es `VISIBILITY_SECRET`, no aparece). |
| B3 | Con el bloqueo de MIA activo, las notificaciones podían mostrar «¿Te ha venido la regla?» si se desactivaba el texto discreto (SEC-AUTH-05). | Corregido: con bloqueo los avisos son siempre discretos. |
| B4 | Mientras el selector de archivos está abierto la app no se bloquea (para no perder la operación); si se deja abierto, hay hasta 2 minutos sin bloqueo al volver. | Aceptado y documentado. |
| B5 | Si el móvil se queda sin huella ni PIN, la pantalla ofrece «Entrar». Quitar el PIN requiere conocerlo. | Aceptado. |
| B6 | Receptores `exported=false`, `PendingIntent` explícitos e inmutables, sin proveedores ni enlaces profundos. Único componente exportado propio: la actividad del lanzador (más `ProfileInstallReceiver` de AndroidX, protegido con `DUMP`). | Correcto. |

## 4. Fugas de datos

| # | Hallazgo | Estado |
|---|----------|--------|
| F1 | Logs: no hay ninguna llamada a `Log`/`println`/`printStackTrace` en el código. | Además, R8 elimina `android.util.Log` en release (`-assumenosideeffects`). |
| F2 | Notas y números del registro se guardaban con `rememberSaveable` (van al estado guardado de la actividad). | Corregido: `remember`; se releen de la base cifrada. |
| F3 | Informe exportado: texto **sin cifrar**, elegido por la persona; incluye modo (p. ej. «Embarazo»), año de nacimiento, ciclos y síntomas de 90 días; las notas solo si se pide. El nombre ya no menciona MIA (`informe-<fecha>.txt`). | Aceptado con aviso en pantalla. |
| F4 | Notificaciones: discretas por defecto (`VISIBILITY_SECRET`), con versión pública neutra si no lo son; los `Intent` de alarma no llevan datos de salud (solo la hora del aviso). | Correcto. |
| F5 | Copias del sistema: `allowBackup=false` y `dataExtractionRules` excluyen todo; clave envuelta en `noBackupFilesDir`. | Correcto. |

## 5. Pérdida de datos

- La clave de la base solo se aparta (`.lost`) ante fallos permanentes; un error transitorio no toca nada (ahora además se informa en pantalla).
- Importar descifra y valida **todo** antes de tocar la base y sustituye en una transacción; una copia mala no cambia nada.
- `wipeAll` cierra la base, borra ficheros y destruye la clave del Keystore (borrado criptográfico).

## 6. Criptografía

- Base: SQLCipher con clave aleatoria de 256 bits envuelta con AES-256-GCM del Android Keystore (StrongBox si existe).
- Copias: AES-256-GCM con cabecera autenticada y **PBKDF2-HMAC-SHA256 (600 000 iteraciones)** en lugar de **Argon2id**,
  que pide la normativa (SEC-STO-07, SEC-BAK): Argon2id no está en la plataforma Android y exigiría una librería nativa
  de terceros. El formato reserva un byte de KDF para pasar a Argon2id sin romper las copias antiguas.
  Frase mínima: 12 caracteres o 5 palabras.

## 7. Pendientes

1. Argon2id para las copias (nueva versión de KDF) cuando haya una implementación auditada y sin dependencias de red.
2. SEC-PLA-04: el teclado puede aprender lo escrito en las notas (Compose 1.7 no expone `IME_FLAG_NO_PERSONALIZED_LEARNING`); la frase de paso sí usa teclado de contraseña.
3. SEC-AUTH-01/02/03: bloqueo desactivado por defecto, acepta biometría débil (`BIOMETRIC_WEAK`), sin «modo estricto» con clave ligada a la autenticación y sin tiempo de gracia configurable (ahora bloquea siempre al salir).
4. La frase de paso pasa por `String` de Compose (inmutable, no se puede borrar de memoria); solo el `CharArray` final se limpia.
5. Si la app se bloquea con el diálogo de frase abierto tras crear el archivo de exportación, el archivo vacío queda en el destino.
6. La ventana fértil del ciclo en curso se sigue calculando con la previsión del motor de hoy (puede diferir 1 día de la fecha prevista fijada).
7. Las opciones de flujo creadas por la persona no marcan la regla (solo las preconfiguradas, por clave).
8. Pruebas instrumentadas (Keystore, SQLCipher, notificaciones) y prueba en un móvil real: pendientes.
9. El APK release sale sin firmar si no existe `keystore.properties`.
