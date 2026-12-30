# MIA: seguridad y normativa

**Versión:** 0.1 (borrador) · **Fecha:** 28 dic 2026 · **Estado:** pendiente de revisión por la usuaria
**Ámbito:** app Android personal "MIA: Tu asistente menstrual". Datos solo en el dispositivo, predicción local, recordatorios y autoactualización desde las releases de un repo público de GitHub (código en repo privado). Sin coste.

> **Aviso honesto.** Este documento orienta, no certifica. No es asesoramiento jurídico, y MIA no tendrá certificación ISO, marcado CE ni ningún sello. Las ISO de sistemas de gestión (27001, 27701) certifican **organizaciones**, no apps sueltas, y la certificación cuesta dinero. Lo que hacemos es **adoptar sus controles como buenas prácticas** y dejar constancia de ello. Si MIA se distribuyera a otras personas como producto, se cobrara o se añadiera un servidor, este análisis cambiaría y habría que repetirlo (ver §1.9).

---

## 1. Normas y leyes: cuáles aplican y cuáles no

### 1.0 Resumen

| Norma | ¿Aplica a MIA tal como se plantea? | Qué hacemos |
|---|---|---|
| RGPD (UE) 2016/679 | **No en lo esencial** (excepción doméstica, art. 2.2.c). Además, la persona desarrolladora no recibe datos de nadie | Aplicar igualmente sus principios (art. 5, 25, 32) como diseño |
| LOPDGDD (LO 3/2018) | No, por el mismo motivo | Igual que el RGPD |
| MDR (UE) 2017/745 | **Depende de la finalidad declarada.** Con finalidad de bienestar y registro, no. Si se declara apoyo a la concepción o anticoncepción, sí | Finalidad declarada solo de bienestar y registro. Prohibido "días seguros" o "apta para anticoncepción" (§1.3) |
| Cyber Resilience Act (UE) 2024/2847 | Probablemente no: no hay "comercialización en el curso de una actividad comercial" | Seguir sus requisitos esenciales como guía (§1.4) |
| Accesibilidad (Directiva (UE) 2019/882 y Ley 11/2023) | No: una app de salud personal y gratuita no es uno de los servicios regulados | WCAG 2.2 AA y EN 301 549 de forma voluntaria |
| Reglamento de IA (UE) 2024/1689 | No: el modelo estadístico local no es un sistema de alto riesgo si MIA no es producto sanitario | Explicabilidad básica de las predicciones |
| ISO/IEC 27001, 27701, 25010, 25023, IEC 62304, ISO 14971, ISO 82304-1, OWASP MASVS | Ninguna es obligatoria | Usarlas como marco (§1.7 y §3) |
| LPI, Directiva 2009/24/CE, Ley 1/2019, marcas y términos de Flo | **Sí**, para el estudio de Flo | Sala limpia (§4) |

### 1.1 RGPD: art. 9 y excepción doméstica

- **Qué datos son.** Los datos de ciclo, síntomas, embarazo, anticoncepción, estado de ánimo y salud sexual son **datos relativos a la salud** (art. 4.15). La actividad sexual son además datos sobre la **vida sexual**. Ambos están en las **categorías especiales del art. 9**, cuyo tratamiento está prohibido salvo que se dé una excepción del art. 9.2 (por ejemplo, el consentimiento explícito del art. 9.2.a).
- **Excepción doméstica (art. 2.2.c y considerando 18).** El RGPD no se aplica al tratamiento que hace una persona física "en el ejercicio de actividades exclusivamente personales o domésticas". Registrar tu propio ciclo en tu propio móvil está dentro de esa excepción.
- **Matiz del considerando 18.** El RGPD **sí** se aplica a quien "proporcione los medios" para esos tratamientos domésticos **si trata datos personales**. MIA está diseñada para que la persona desarrolladora no trate ningún dato de nadie: no hay servidor, ni cuentas, ni telemetría, ni informes de fallos. Por eso tampoco hay responsable del tratamiento frente a otras usuarias.
- **GitHub.** Al buscar actualizaciones, GitHub ve la IP y el user agent. GitHub es responsable de sus propios registros, y la persona desarrolladora solo ve un contador de descargas. Lo explicamos en la app y dejamos que se desactive (SEC-UPD-08).
- **Qué cambiaría el análisis.** Sincronización en la nube, compartir con la pareja a través de un servidor, analítica, informes de fallos remotos, o soporte con datos reales. En cualquiera de esos casos habría que aplicar consentimiento explícito (art. 9.2.a), privacidad desde el diseño (art. 25), seguridad (art. 32), probablemente una EIPD (art. 35; la lista de la AEPD incluye los tratamientos de categorías especiales) y un registro de actividades (art. 30).

### 1.2 LOPDGDD (Ley Orgánica 3/2018)

Adapta el RGPD en España y su ámbito es el mismo, así que tampoco aplica por la excepción doméstica. Una nota para el futuro: su art. 9.1 dice que el consentimiento por sí solo no basta para ciertas categorías (ideología, afiliación sindical, religión, orientación sexual, creencias, origen racial o étnico). La salud **no** está en esa lista, pero la orientación sexual sí. MIA no debe pedir ni inferir orientación sexual.

### 1.3 Reglamento (UE) 2017/745 (MDR): el riesgo regulatorio real

**Cuándo un software es producto sanitario.** Según el art. 2.1 del MDR, un software es producto sanitario si el fabricante lo destina a fines como el diagnóstico, la prevención, el seguimiento, la **predicción**, el pronóstico o el tratamiento de una enfermedad. El mismo artículo dice expresamente que también son productos sanitarios **"los productos para el control o apoyo de la concepción"**. El considerando 19 aclara que el software de estilo de vida y bienestar **no** es producto sanitario. Lo que decide es la **finalidad prevista que declara el fabricante** (art. 2.12): textos de la app, descripción del repositorio, capturas y notas de versión.

**Clasificación según la guía MDCG 2019-11** (orientativa, no vinculante, con revisiones posteriores):
- Una app que **apoya la concepción** calculando el estado de fertilidad (temperatura basal y datos menstruales para predecir la ovulación) aparece como ejemplo de **clase I** por la regla 11.
- Si el software se destina a **anticoncepción**, aplica la regla 15 y es **clase IIb**, con organismo notificado, ensayos clínicos y SGC según ISO 13485. Es el caso de Natural Cycles. En EE. UU., la FDA creó una categoría propia de clase II para este tipo de software.

**El MDR solo se aplica al "comercializar" o "poner en servicio"** (art. 2.27: suministro "en el transcurso de una actividad comercial, ya sea a título oneroso o gratuito"). Para uso propio, sin actividad comercial, es muy difícil que aplique. Pero **el APK será público** y cualquiera podrá instalarlo, así que lo prudente es que la **finalidad declarada nunca sea médica**.

**Reglas de producto (requisitos de cumplimiento):**
- **REG-01.** La finalidad declarada en todos los textos (app, README, releases, tienda si la hubiera) es: "registro personal del ciclo y bienestar, con estimaciones orientativas".
- **REG-02.** Prohibido en la interfaz y en los textos: "días seguros", "no puedes quedarte embarazada", "anticoncepción", "método anticonceptivo", "diagnóstico", "detecta SOP/endometriosis/embarazo", y cualquier indicador de "riesgo bajo de embarazo" pensado para decidir si tener relaciones sin protección.
- **REG-03.** La ventana fértil y la ovulación estimada, si se muestran, van marcadas como **estimación estadística orientativa**, con su incertidumbre (rango, no un único día). Llevan un aviso fijo y visible: "MIA no es un método anticonceptivo ni un producto sanitario. No la uses para evitar ni para buscar un embarazo sin consejo profesional".
- **REG-04.** Las alertas de salud (ciclo muy irregular, ausencia de regla, sangrado prolongado) se limitan a **sugerir consultar a una profesional**. No interpretan ni diagnostican.
- **REG-05.** Primer arranque: pantalla de aceptación del aviso de finalidad. Se puede volver a consultar en Ajustes.
- **REG-06.** Toda nueva función que toque fertilidad, embarazo, anticoncepción, temperatura basal, test de ovulación o alertas médicas requiere revisar este apartado antes de implementarse. Responsable: Opus/"icv".

### 1.4 Cyber Resilience Act, Reglamento (UE) 2024/2847

- **Fechas.** Las obligaciones de notificación de vulnerabilidades explotadas e incidentes (art. 14) aplican desde el **11 sep 2026**. Las obligaciones principales, desde el **11 dic 2027**.
- **Ámbito.** Productos con elementos digitales **comercializados** en la UE. El software libre o gratuito distribuido **sin actividad comercial** queda fuera (considerandos sobre software libre y no comercial). Una app personal, gratuita, sin monetizar y sin soporte de pago, en principio no entra.
- **Qué cambiaría.** Cobrar, poner publicidad, ofrecer soporte de pago o monetizar datos.
- **Qué adoptamos igualmente.** Los requisitos esenciales del anexo I como guía: seguro por defecto, sin vulnerabilidades conocidas al publicar, actualizaciones de seguridad, minimización de datos, SBOM y gestión de vulnerabilidades (SEC-SUP-*).

### 1.5 Accesibilidad

- La Directiva (UE) 2019/882 (European Accessibility Act), transpuesta en España por la **Ley 11/2023**, se aplica desde el 28 jun 2025 a productos y servicios concretos: comercio electrónico, banca, transporte, comunicaciones electrónicas, libros electrónicos, etc. Excluye a las microempresas que prestan servicios. Una app gratuita de salud personal **no está en el ámbito**.
- La Directiva (UE) 2016/2102 solo afecta a organismos públicos.
- **Qué hacemos.** Objetivo voluntario de **WCAG 2.2 nivel AA** (la referencia de EN 301 549): TalkBack, contraste ≥ 4.5:1, objetivos táctiles ≥ 48 dp, texto escalable al 200 %, sin depender solo del color (importante en el calendario del ciclo) y soporte de reducción de movimiento.

### 1.6 Otras normas revisadas

| Norma | Conclusión |
|---|---|
| Reglamento de IA (UE) 2024/1689 | Solo sería de alto riesgo como componente de un producto sanitario con evaluación por terceros. No aplica. Aun así, la app explica en qué se basa cada predicción |
| NIS2 (UE) 2022/2555 | Afecta a entidades esenciales o importantes. No aplica |
| LSSI (Ley 34/2002) | Sin actividad económica no es un servicio de la sociedad de la información. No aplica |
| Ley 24/2015 de Patentes | Su art. 61.1.a excluye los actos privados y sin fines comerciales. Ver §4.5 |
| Ley 17/2001 de Marcas | Aplica: no usar "Flo" ni su logotipo o identidad (§4) |

### 1.7 ISO e IEC: qué son y cómo las usamos (sin certificar)

| Norma | Qué es | Uso en MIA |
|---|---|---|
| ISO/IEC 27001:2022 (+ 27002:2022) | Sistema de gestión de seguridad de la información | Controles del anexo A como lista de comprobación: 8.13 copias de seguridad, 8.24 criptografía, 8.25 ciclo de desarrollo seguro, 8.28 codificación segura, 8.32 gestión de cambios, 5.17 credenciales |
| ISO/IEC 27701:2025 | Gestión de la privacidad. Desde la edición de oct 2025 es norma independiente (ya no extensión de la 27001) | Principios de minimización, transparencia y control por la usuaria (coinciden con MASVS-PRIVACY) |
| ISO/IEC 25010:2023 | Modelo de calidad de producto (adecuación funcional, eficiencia, compatibilidad, capacidad de interacción, fiabilidad, seguridad, mantenibilidad, flexibilidad y protección/safety) | Requisitos no funcionales y criterios de aceptación |
| ISO/IEC 25023:2016 | Medidas de esas características | Métricas: arranque en frío, cobertura de tests, % de fallos, tiempo para registrar un día |
| IEC 62304:2006+A1:2015 | Ciclo de vida del software sanitario | No aplica (no es producto sanitario). Adoptamos el rigor de la "clase A": plan, requisitos trazables, verificación unitaria, gestión de configuración y de problemas |
| ISO 14971:2019 | Gestión de riesgos de productos sanitarios | Se aplica al **riesgo para la persona** (por ejemplo, confiar en la predicción como anticonceptivo, o un recordatorio que delata datos). Tabla en §2.4 |
| ISO 82304-1:2016 (+ ISO/TS 82304-2:2021) | Seguridad del producto de software de salud; etiqueta de calidad de apps de salud | Información de producto: finalidad, limitaciones, versión y contacto. La 82304-2 sirve como lista de autoevaluación |
| OWASP MASVS v2.1.0 (+ MASTG) | Estándar de verificación de seguridad de apps móviles; incluye MASVS-PRIVACY | **Referencia principal** de los requisitos técnicos (§3) y de su verificación con el MASTG |

---

## 2. Modelo de amenazas

Método: STRIDE para seguridad y LINDDUN para privacidad, de forma simplificada. Se revisa en cada versión MENOR.

### 2.1 Activos

| ID | Activo | Sensibilidad |
|---|---|---|
| A1 | Registros de salud: reglas, síntomas, flujo, sexo, anticoncepción, tests, embarazo, ánimo, notas libres | Crítica |
| A2 | Parámetros aprendidos del modelo de predicción (revelan el patrón del ciclo) | Alta |
| A3 | Clave de la base de datos y clave envolvente en el Keystore | Crítica |
| A4 | Copias de seguridad exportadas | Crítica |
| A5 | Clave de firma del APK | Crítica (su pérdida impide actualizar; su robo permite actualizaciones maliciosas) |
| A6 | Canal de actualización: cuenta y repos de GitHub | Alta |
| A7 | Cadena de compilación: dependencias, Gradle, SDK | Alta |
| A8 | Hecho mismo de usar MIA (metadato) | Media o alta según el contexto |

### 2.2 Adversarios

| ID | Adversario | Capacidad |
|---|---|---|
| T1 | Persona cercana con acceso físico ocasional (pareja, familia), incluido el **control coercitivo** | Ve la pantalla bloqueada, las notificaciones y la lista de apps; puede conocer el PIN del móvil |
| T2 | Robo o pérdida del móvil | Acceso físico prolongado; el móvil puede estar desbloqueado |
| T3 | App maliciosa en el mismo móvil | Permisos normales; quizá accesibilidad o superposición; lee el portapapeles en segundo plano en versiones antiguas |
| T4 | Atacante de red (wifi pública) | Intercepta o altera el tráfico de actualización |
| T5 | Compromiso de la cuenta o el repo de GitHub | Sustituye el APK o los metadatos de la release |
| T6 | Dependencia o herramienta comprometida | Inserta código en la compilación |
| T7 | Proveedor de copias en la nube (Google) o extracción forense / requerimiento legal | Accede a copias automáticas o a la imagen del móvil. Relevante si la usuaria viaja a jurisdicciones que penalizan el aborto |
| T8 | La propia persona desarrolladora por error | Logs, capturas con datos reales, claves en git |

### 2.3 Amenazas y mitigaciones

| ID | Amenaza (STRIDE/LINDDUN) | Adversario | Mitigación (requisitos de §3) |
|---|---|---|---|
| M1 | Una notificación en la pantalla bloqueada revela el contenido ("Tu regla empieza mañana") (Disclosure / Linkability) | T1 | SEC-NOT-01..06 |
| M2 | Abrir la app en un móvil desbloqueado y prestado | T1, T2 | SEC-AUTH-01..07 |
| M3 | Leer la base de datos del almacenamiento (root, forense, copia ADB) | T2, T7 | SEC-STO-01..08 |
| M4 | Copia automática en la nube o transferencia entre dispositivos con datos en claro | T7 | SEC-STO-05/06 |
| M5 | Captura de pantalla, miniatura en recientes o grabación por otra app | T1, T3 | SEC-PLA-01 |
| M6 | Teclado predictivo que aprende y sugiere términos de salud; portapapeles; autorrelleno | T1, T3 | SEC-PLA-04..06 |
| M7 | Otra app abusa de componentes exportados, intents o PendingIntents | T3 | SEC-PLA-02/03 |
| M8 | Actualización maliciosa o versión anterior vulnerable (Tampering / Elevation) | T4, T5 | SEC-UPD-01..09 |
| M9 | Dependencia maliciosa | T6 | SEC-SUP-01..07 |
| M10 | Datos de salud en logcat, informes de fallo o tests | T3, T8 | SEC-COD-01..03, SEC-PRI-04 |
| M11 | Copia exportada sin cifrar o con contraseña débil | T1, T2, T7 | SEC-BAK-01..07 |
| M12 | Pérdida de la clave de firma: no se puede actualizar | T8 | SEC-KEY-01..06 |
| M13 | Pérdida de datos por invalidación de la clave del Keystore (cambio de huella, restablecimiento) o por desinstalar | — | SEC-BAK-*, SEC-STO-04 |
| M14 | El icono o el nombre "MIA: Tu asistente menstrual" en el lanzador revela el uso (Detectability) | T1 | SEC-PRI-06 (opcional) |
| M15 | La usuaria confía en la predicción como anticonceptivo (riesgo para la salud) | — | REG-01..06 |

### 2.4 Riesgos para la persona (enfoque ISO 14971)

| Peligro | Daño | Prob. | Grav. | Control |
|---|---|---|---|---|
| Ventana fértil mal estimada usada como anticonceptivo | Embarazo no deseado | Media | Alta | REG-02/03, rangos de incertidumbre |
| No avisar de una anomalía (amenorrea, sangrado largo) | Retraso diagnóstico | Baja | Media | REG-04, umbrales conservadores |
| Recordatorio visible para una persona coercitiva | Daño físico o psicológico | Baja | Alta | SEC-NOT-*, SEC-PRI-06 |
| Pérdida de todo el historial | Pérdida del valor de la app; peores predicciones | Media | Media | SEC-BAK-*, SEC-STO-04 |

Riesgo residual aceptado: un atacante con root y el móvil desbloqueado con la app abierta puede leer los datos. Ninguna app lo evita.

---

## 3. Requisitos de seguridad verificables

Cada requisito tiene un ID estable, su referencia MASVS y cómo se verifica. "Test" significa test automatizado; "Revisión" significa lista de comprobación en la PR o release; "MASTG" significa la prueba equivalente de la OWASP MASTG. Ningún requisito se marca como cumplido sin su evidencia en `docs/` o en los tests.

### 3.1 Almacenamiento y cifrado (MASVS-STORAGE, MASVS-CRYPTO)

| ID | Requisito | Verificación |
|---|---|---|
| SEC-STO-01 | Todos los datos de A1 y A2 se guardan solo en una base Room cifrada con **SQLCipher** (AES-256). Ningún dato de salud va en SharedPreferences, DataStore en claro, ficheros sueltos ni caché | Test: abrir el fichero `.db` sin clave falla; `grep` del fichero no encuentra un texto conocido de prueba |
| SEC-STO-02 | La clave de la base es de 256 bits, aleatoria (`SecureRandom`), generada en el primer arranque. **Nunca** se escribe en claro ni va en el código | Revisión y test |
| SEC-STO-03 | La clave de la base se guarda **envuelta** con una clave AES-256-GCM no exportable del **Android Keystore**, respaldada por **StrongBox** si existe (con alternativa a TEE). IV único por cifrado | Test instrumentado; revisión del `KeyGenParameterSpec` |
| SEC-STO-04 | Si la clave del Keystore se invalida o se pierde, la app lo detecta, **no borra nada en silencio** y ofrece restaurar desde una copia (SEC-BAK) | Test que simula `KeyPermanentlyInvalidatedException` |
| SEC-STO-05 | `android:allowBackup="false"` y `dataExtractionRules` / `fullBackupContent` que **excluyen todo**: ni copia en la nube ni transferencia entre dispositivos | Revisión del manifiesto fusionado; MASTG-TEST de copias |
| SEC-STO-06 | Sin almacenamiento externo ni compartido para datos (solo el SAF iniciado por la usuaria para exportar) | Revisión del manifiesto: sin permisos de almacenamiento |
| SEC-STO-07 | Solo algoritmos estándar de las librerías de la plataforma o de SQLCipher: AES-GCM, SHA-256, Argon2id/scrypt. Nada de criptografía casera, ECB, MD5 ni SHA-1 para seguridad | Revisión y análisis estático (MobSF, gratuito) |
| SEC-STO-08 | **Borrado total** desde Ajustes: elimina la base y los ficheros y **destruye las claves del Keystore** (borrado criptográfico) tras confirmar | Test instrumentado |

### 3.2 Bloqueo y autenticación (MASVS-AUTH)

| ID | Requisito | Verificación |
|---|---|---|
| SEC-AUTH-01 | Bloqueo de la app opcional (**activado por defecto**, a confirmar): biometría fuerte (`BIOMETRIC_STRONG`) o credencial del dispositivo mediante `BiometricPrompt` | Test de UI |
| SEC-AUTH-02 | Se vuelve a bloquear al pasar a segundo plano tras un tiempo configurable (por defecto 30 s) y al apagar la pantalla | Test de UI |
| SEC-AUTH-03 | El bloqueo no es solo visual: en el "modo estricto" (opcional) la clave del Keystore exige autenticación (`setUserAuthenticationParameters`), de modo que los datos no se pueden descifrar sin autenticar. Debe avisar de que cambiar las huellas o el bloqueo del móvil puede invalidar la clave y obligar a restaurar una copia | Test y revisión |
| SEC-AUTH-04 | Si se usa un PIN propio de MIA: mínimo 6 dígitos, derivado con Argon2id (nunca guardado en claro), y espera creciente tras 5 fallos | Test unitario |
| SEC-AUTH-05 | Ni recordatorios ni widgets muestran datos mientras la app está bloqueada | Revisión |
| SEC-AUTH-06 | Sin cuentas, contraseñas en remoto ni recuperación por correo (no hay servidor) | Revisión de arquitectura |
| SEC-AUTH-07 | No se presume "detección de root" como medida de seguridad. Como mucho, un aviso informativo | Revisión |

### 3.3 Notificaciones discretas (MASVS-PRIVACY, MASVS-PLATFORM)

| ID | Requisito | Verificación |
|---|---|---|
| SEC-NOT-01 | El texto por defecto de **todas** las notificaciones es neutro ("MIA: tienes un recordatorio") y no menciona regla, ovulación, fertilidad, embarazo, sexo, píldora ni síntomas | Test unitario de las plantillas |
| SEC-NOT-02 | Visibilidad en la pantalla bloqueada `VISIBILITY_PRIVATE` con `publicVersion` neutra, o `VISIBILITY_SECRET` (configurable). Canales con `lockscreenVisibility` coherente | Test y prueba manual en el dispositivo |
| SEC-NOT-03 | La usuaria puede personalizar el título y el texto (por ejemplo, "Beber agua"). El texto detallado es una opción **desactivada por defecto** | Test de UI |
| SEC-NOT-04 | Icono pequeño genérico, sin símbolos menstruales | Revisión |
| SEC-NOT-05 | Los recordatorios persistentes (si no ha registrado en el día) se repiten con un límite diario configurable, sobreviven al reinicio (`RECEIVE_BOOT_COMPLETED`) y se cancelan al registrar | Test instrumentado |
| SEC-NOT-06 | Los recordatorios se programan con datos mínimos: el `Intent` o `WorkRequest` no lleva datos de salud en los extras, solo un ID de tipo | Revisión y test |

### 3.4 Plataforma y permisos mínimos (MASVS-PLATFORM)

| ID | Requisito | Verificación |
|---|---|---|
| SEC-PLA-01 | `FLAG_SECURE` en todas las ventanas: sin capturas, sin grabación y sin miniatura en recientes. Opción para desactivarlo, con aviso | Prueba manual y test |
| SEC-PLA-02 | Solo la actividad del lanzador lleva `exported=true`. Receptores y servicios, `exported=false`. Sin proveedores de contenido exportados. Sin enlaces profundos | Revisión del manifiesto fusionado (test en CI o script) |
| SEC-PLA-03 | Todos los `PendingIntent` con `FLAG_IMMUTABLE` e intents explícitos | Lint y revisión |
| SEC-PLA-04 | Los campos de texto libre usan `IME_FLAG_NO_PERSONALIZED_LEARNING` (el teclado no aprende) y `importantForAutofill="no"` | Test de UI y revisión |
| SEC-PLA-05 | No se copia nada de salud al portapapeles. Si alguna vez se hace, se marca con `EXTRA_IS_SENSITIVE` | Revisión |
| SEC-PLA-06 | Sin WebView. Si fuera imprescindible, sin JavaScript ni acceso a ficheros | Revisión |
| SEC-PLA-07 | **Lista cerrada de permisos**: `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`, `SCHEDULE_EXACT_ALARM` (o, mejor, alarmas inexactas si basta), `USE_BIOMETRIC`, `INTERNET` y `REQUEST_INSTALL_PACKAGES` (solo para el actualizador). **Prohibidos**: ubicación, contactos, almacenamiento, cámara, micrófono, `AD_ID` (eliminarlo con `tools:node="remove"` si lo mete una librería), `QUERY_ALL_PACKAGES` y accesibilidad | Script que compara el manifiesto fusionado con la lista; falla el build si difiere |
| SEC-PLA-08 | Los permisos se piden en el momento de uso, con explicación (notificaciones al activar recordatorios; instalación al aceptar una actualización) | Test de UI |

### 3.5 Código, logs y privacidad (MASVS-CODE, MASVS-PRIVACY, MASVS-RESILIENCE)

| ID | Requisito | Verificación |
|---|---|---|
| SEC-COD-01 | Ningún dato de salud en logs. En release, R8 elimina `Log.*` (`-assumenosideeffects`) y se usa un logger propio que nunca acepta objetos de dominio | Test y grep en CI |
| SEC-COD-02 | Sin SDK de analítica, publicidad, informes de fallos remotos, Firebase ni Google Play Services | Revisión del árbol de dependencias |
| SEC-COD-03 | Los tests y capturas usan solo **datos ficticios** generados (regla fija de AGENTS.md) | Revisión |
| SEC-COD-04 | R8 activo (minificación y ofuscación) en release; `debuggable=false`; sin `android:testOnly` | Revisión del APK (`aapt dump badging`) |
| SEC-COD-05 | Se validan todas las entradas, incluida la **importación de copias** (formato, versión, tamaños y rangos de fechas) para que un fichero manipulado no corrompa la base ni cuelgue la app | Tests de fuzzing ligero del importador |
| SEC-COD-06 | `minSdk` ≥ 26 (a confirmar) para tener el Keystore moderno, firma v2/v3 y `BiometricPrompt` | Revisión |
| SEC-PRI-01 | Los datos **nunca salen del dispositivo** salvo por exportación explícita de la usuaria | Revisión de arquitectura y test de red (ver SEC-UPD-07) |
| SEC-PRI-02 | **Exportación legible** (CSV/JSON) solo tras un aviso explícito de que el fichero va sin cifrar | Test de UI |
| SEC-PRI-03 | Pantalla "Tus datos" que explica qué se guarda, dónde y qué conexiones hace la app (solo GitHub para actualizar) | Revisión |
| SEC-PRI-04 | Sin identificadores persistentes: ni ID de instalación ni huella digital del dispositivo | Revisión |
| SEC-PRI-05 | Minimización: cada campo de registro es opcional y se puede ocultar del formulario | Revisión |
| SEC-PRI-06 | (Opcional, a decidir) **Modo discreto**: icono y nombre alternativos en el lanzador mediante `activity-alias` (por ejemplo, "Calendario" o "Notas") | Test |

### 3.6 Copias de seguridad cifradas

| ID | Requisito | Verificación |
|---|---|---|
| SEC-BAK-01 | Copia manual (y automática periódica opcional) a un fichero `.mia` elegido por la usuaria con el SAF (`ACTION_CREATE_DOCUMENT`), sin permisos de almacenamiento | Test |
| SEC-BAK-02 | Cifrado **AES-256-GCM** con clave derivada de una **frase de paso** mediante **Argon2id** (parámetros mínimos: 64 MiB, 3 iteraciones; ajustables y guardados en la cabecera) y sal aleatoria de 16 bytes | Tests con vectores conocidos |
| SEC-BAK-03 | La copia **no** depende del Keystore: se puede restaurar en otro móvil o tras un restablecimiento | Test de restauración en un emulador limpio |
| SEC-BAK-04 | Cabecera versionada (magia, versión de formato, parámetros KDF, sal, nonce) autenticada como AAD. Cualquier alteración hace fallar el descifrado | Test de manipulación |
| SEC-BAK-05 | Frase de paso mínima de 12 caracteres o 5 palabras, con medidor de fortaleza. La app **no** la guarda; si la olvida, la copia es irrecuperable (se avisa claramente) | Test de UI |
| SEC-BAK-06 | Al restaurar se valida todo (SEC-COD-05) y se ofrece fusionar o reemplazar, con confirmación | Test |
| SEC-BAK-07 | Recordatorio de copia si la última tiene más de N días (configurable), con texto neutro | Test |

### 3.7 Actualizador seguro (MASVS-NETWORK, MASVS-CODE)

Contexto: el APK se descarga de las releases de un repo **público** de GitHub y Android instala la actualización **solo si la firma coincide** con la app instalada. Esa es la defensa principal frente a T5: quien comprometa GitHub sin la clave de firma no puede colar un APK que Android acepte como actualización.

| ID | Requisito | Verificación |
|---|---|---|
| SEC-UPD-01 | Solo HTTPS (`cleartextTrafficPermitted="false"` en `network_security_config`), solo CA del sistema (sin CA de usuario en release) y una **lista cerrada de hosts de GitHub** en el código. Cualquier otro host se rechaza, incluidas las redirecciones | Test con un servidor simulado |
| SEC-UPD-02 | Los metadatos de la release incluyen un **manifiesto firmado con Ed25519** (minisign o similar): versión, `versionCode`, SHA-256 del APK y fecha. La clave pública va dentro de la app. Sin firma válida no se descarga | Tests con manifiestos alterados |
| SEC-UPD-03 | El SHA-256 del APK descargado coincide con el del manifiesto firmado | Test |
| SEC-UPD-04 | Antes de instalar, se comprueba con `PackageManager.getPackageArchiveInfo(..., GET_SIGNING_CERTIFICATES)` que el certificado del APK descargado **es el mismo** que el de la app instalada (huella SHA-256 fijada) | Test instrumentado |
| SEC-UPD-05 | **Anti-retroceso**: solo se ofrecen versiones con `versionCode` mayor que la instalada | Test |
| SEC-UPD-06 | La instalación se hace con `PackageInstaller` (sesión) en el almacenamiento interno de la app. La usuaria confirma; nada se instala sin su conocimiento. El APK descargado se borra tras instalar o al fallar | Prueba manual y test |
| SEC-UPD-07 | El actualizador es el **único** código con acceso a red y **nunca** envía datos: solo hace GET sin cookies, sin cabeceras con identificadores y con un user agent genérico | Revisión; test con proxy local que registra el tráfico |
| SEC-UPD-08 | Búsqueda de actualizaciones configurable: automática (por defecto cada 24 h, solo con wifi si así se elige), manual o desactivada | Test de UI |
| SEC-UPD-09 | Las notas de versión se muestran como texto plano, sin HTML ni enlaces ejecutables | Revisión |

### 3.8 Cadena de suministro (MASVS-CODE)

| ID | Requisito | Verificación |
|---|---|---|
| SEC-SUP-01 | Pocas dependencias y todas justificadas en `docs/decisiones/`. Solo de Maven Central o Google Maven | Revisión |
| SEC-SUP-02 | Versiones fijadas en el *version catalog* (`libs.versions.toml`), sin rangos dinámicos ni `+` | Script en el build |
| SEC-SUP-03 | **Verificación de dependencias de Gradle** (`gradle/verification-metadata.xml` con SHA-256) | El build falla si un artefacto cambia |
| SEC-SUP-04 | El *wrapper* de Gradle con `distributionSha256Sum` y comprobación del JAR del wrapper | Revisión |
| SEC-SUP-05 | SBOM CycloneDX generado en cada release y publicado junto al APK | Existe el fichero en la release |
| SEC-SUP-06 | Revisión de vulnerabilidades conocidas antes de cada release (OSV-Scanner u OWASP Dependency-Check, gratuitos) | Informe en la release |
| SEC-SUP-07 | Compilación reproducible en lo posible (JDK y SDK fijados; sin marcas de tiempo variables). La huella SHA-256 del APK se publica en la release | Comparar dos compilaciones |
| SEC-SUP-08 | Activar la autenticación en dos pasos (2FA) en la cuenta de GitHub, protección de la rama principal y tags de release firmados | Revisión |
| SEC-SUP-09 | Si alguna vez se usa GitHub Actions: acciones fijadas por SHA de commit, `permissions:` mínimos, sin `pull_request_target`, y **la clave de firma nunca en Actions** (se firma en local) | Revisión de los workflows |

### 3.9 Clave de firma y su copia

| ID | Requisito | Verificación |
|---|---|---|
| SEC-KEY-01 | La clave de firma va en un keystore PKCS12 (RSA 4096 o EC P-256), con una contraseña larga y única. Se genera y se usa **solo en el equipo local** | Revisión |
| SEC-KEY-02 | **Nunca** en git: `*.jks`, `*.keystore`, `*.p12` y `keystore.properties` en `.gitignore`, más un hook de pre-commit que bloquee esas extensiones | Test del hook |
| SEC-KEY-03 | **Al menos dos copias offline cifradas** en sitios físicos distintos (por ejemplo, un USB cifrado con LUKS o VeraCrypt en casa y otro fuera de casa). La contraseña va en el gestor de contraseñas y en papel, en un sitio seguro y separado de las copias | Lista de comprobación con fecha. Prueba de restauración anual (firmar un APK de prueba con la copia) |
| SEC-KEY-04 | Firma APK v2 + v3 (y v1 solo si `minSdk` < 24). La v3 permite **rotar la clave** en el futuro con `apksigner rotate` mientras se conserve la clave antigua | `apksigner verify --print-certs -v` en cada release |
| SEC-KEY-05 | La huella SHA-256 del certificado de firma se publica en el README del repo de releases y en `docs/`, para verificar a mano | Revisión |
| SEC-KEY-06 | La clave de firma del manifiesto Ed25519 (SEC-UPD-02) se trata igual: copia offline y nunca en git ni en la nube | Lista de comprobación |

> Si se pierde la clave de firma, **no hay recuperación**: habría que desinstalar MIA (perdiendo los datos salvo que haya copia, SEC-BAK) e instalar una app nueva con otra firma.

### 3.10 Proceso

- **SEC-PRO-01.** Cada release pasa la lista MASVS L1 aplicable y MASVS-PRIVACY, más un análisis estático con MobSF (local y gratuito). El resultado se guarda en `docs/auditorias/vX.Y.Z.md`.
- **SEC-PRO-02.** Cualquier cambio en cifrado, actualizador, permisos, notificaciones o textos de finalidad (REG-*) lo revisa Opus/"icv" antes de hacer commit.
- **SEC-PRO-03.** Este documento se revisa en cada versión MENOR y cuando cambie la arquitectura (servidor, sincronización o compartir datos), lo que obligaría a rehacer el §1.

---

## 4. Estudiar Flo: límites legales y sala limpia

### 4.1 Lo que dice la ley

- **LPI (RDL 1/1996), art. 100.3**: quien usa legítimamente un programa puede, sin autorización, **"observar, estudiar o verificar su funcionamiento"** para "determinar las ideas y principios implícitos", siempre que lo haga **durante las operaciones** de carga, visualización, ejecución, transmisión o almacenamiento que tiene derecho a hacer. Es decir: usar la app y analizar lo que hace está permitido.
- **LPI, art. 100.5 y 100.6**: la **descompilación** (reproducir y traducir el código) solo se permite si es **indispensable para la interoperabilidad** de un programa creado de forma independiente. La información obtenida **no puede usarse para desarrollar "un programa sustancialmente similar en su expresión"**. MIA no necesita interoperar con Flo, así que **la descompilación no está amparada**.
- **Directiva 2009/24/CE**: art. 1.2 (las ideas y principios **no** se protegen, solo su expresión), art. 5.3 (observar, estudiar, verificar), art. 6 (descompilación) y art. 8 (son **nulas** las cláusulas contractuales contrarias al art. 6 y al art. 5.2 y 5.3). El TJUE, en *SAS Institute* (C-406/10, 2 may 2012), confirmó que la funcionalidad, los lenguajes de programación y los formatos de datos no están protegidos por derechos de autor, y que el art. 5.3 no puede excluirse por contrato.
- **Términos de uso de Flo** (Flo Health UK Ltd., cláusula 7.2.2 en las versiones consultadas): prohíben modificar, hacer **ingeniería inversa**, **descompilar** o desensamblar la app. La prohibición de observar y estudiar (art. 5.3) sería nula, pero la de descompilar es válida en lo que excede el art. 6. Incumplirla sería un incumplimiento contractual (y Flo podría cerrar la cuenta).
- **Ley 1/2019 de Secretos Empresariales, art. 2**: la ingeniería inversa de un producto obtenido lícitamente (observación, estudio, desmontaje o ensayo) es una vía **lícita** de obtener información, **salvo** que exista una obligación válida de no hacerlo. Los términos de Flo la imponen para el desmontaje.
- **LPI, art. 102.c y art. 160**: prohibido eludir medidas tecnológicas de protección. No se salta el muro de pago de Flo Premium, ni su detección de emulador, root o manipulación.
- **Marcas (Ley 17/2001) y derechos de autor sobre contenidos**: no usar "Flo", su logotipo, iconos, ilustraciones, paleta o diseño reconocible, ni los textos de sus artículos o consejos de salud.

### 4.2 Qué está permitido y qué no

| Permitido (✔) | Prohibido (✘) |
|---|---|
| Usar Flo con una cuenta propia y anotar qué funciones tiene, qué pide registrar y cómo se comporta | Descompilar, desensamblar o extraer recursos del APK (jadx, apktool, etc.) |
| Leer su web, tiendas, blog, documentación pública, artículos científicos y política de privacidad | Interceptar o descifrar el tráfico de Flo (MITM) o llamar a su API privada |
| Describir con **palabras propias** funciones, flujos y reglas observadas | Copiar textos, artículos, microcopys, iconos, ilustraciones, sonidos o maquetación pixel a pixel |
| Basar la predicción en **literatura científica publicada** | Saltarse el muro de pago, la detección de emulador o los controles de integridad |
| Usar capturas propias como apunte **privado y temporal**, fuera del repo, y borrarlas tras describirlas | Subir capturas, recursos o textos de Flo al repo (ni siquiera al privado) |
| Observar Flo en redroid o en el móvil como una usuaria normal | Automatizar o hacer scraping de Flo, o usar datos reales de otras personas |

### 4.3 Procedimiento de sala limpia

1. **Separar papeles.** El agente "observador" estudia Flo y escribe solo `analisis-local/analisis-flo/funciones-flo.md` (fuera del repositorio): especificación funcional en palabras propias (qué hace, nunca cómo está escrito). Los agentes "implementadores" trabajan **solo** con la especificación de MIA (`docs/requisitos.md` y `docs/arquitectura/`). No ven capturas de Flo, ni sus textos, ni el análisis en bruto.
2. **Filtro.** Antes de pasar a implementación, una revisión (Opus/"icv") quita de la especificación cualquier texto literal, nombre de pantalla propio de Flo o detalle de expresión, y deja solo ideas y requisitos.
3. **Diseño propio.** Interfaz, textos, iconos, colores y nombre originales. Iconos de librerías con licencia compatible (por ejemplo, Material Symbols, Apache 2.0), con su licencia anotada.
4. **Trazabilidad.** Cada requisito de MIA indica su origen ("observación de funcionalidad", "petición de la usuaria" o "literatura: referencia"). Queda en `docs/decisiones/` y git conserva el historial como prueba de creación independiente.
5. **Nada de Flo en el repo.** Regla de `.gitignore` y del hook de pre-commit para `*.apk` de terceros y la carpeta local de apuntes de observación.
6. **Fase 2 (redroid).** Solo instalar y **usar** Flo. El APK se obtiene de una fuente legítima y no se modifica. Si Flo detecta el emulador y se niega a funcionar, se acepta; no se evita.

### 4.4 Algoritmo de predicción

Las ideas (por ejemplo, "estimar la duración del ciclo ponderando más los ciclos recientes") no están protegidas. Se implementan a partir de fuentes públicas (literatura sobre la variabilidad del ciclo, métodos bayesianos o de suavizado, temperatura basal) y se citan en `docs/arquitectura/algoritmo-prediccion.md`.

### 4.5 Patentes

La sala limpia **no** protege frente a patentes. Pueden existir patentes sobre métodos de predicción del ciclo. Para uso privado y sin fines comerciales, el art. 61.1.a de la Ley 24/2015 excluye esos actos del derecho de patente. Si MIA se distribuyera comercialmente, habría que revisarlo.

---

## 5. Decisiones pendientes de la usuaria

1. **Bloqueo**: ¿activado por defecto? ¿"Modo estricto" (la clave exige autenticación, con riesgo de tener que restaurar si cambian las huellas) o solo bloqueo de interfaz? (SEC-AUTH-01/03)
2. **Notificaciones**: ¿visibilidad oculta (`SECRET`) o privada con texto neutro? ¿Texto por defecto? (SEC-NOT-02/03)
3. **Modo discreto** con icono y nombre alternativos: ¿sí o no? (SEC-PRI-06)
4. **Actualizaciones**: ¿automáticas cada 24 h, solo con wifi, o manuales? (SEC-UPD-08). Aceptar que GitHub vea la IP.
5. **Copias**: ¿copia automática periódica a una carpeta elegida, o solo manual? Asumir que, si se olvida la frase de paso, la copia no se puede recuperar.
6. **Clave de firma**: dónde guardar las dos copias offline y la contraseña (SEC-KEY-03).
7. **Fertilidad**: ¿mostrar ventana fértil y ovulación estimadas, con los avisos de REG-03, o no mostrarlas? Nunca como anticonceptivo.
8. **`minSdk`**: confirmar ≥ 26 según los móviles en los que se instalará.
9. **Redroid** (Fase 2): solo uso normal de Flo. Sin descompilar ni interceptar tráfico.

---

## 6. Fuentes

Legislación y guías oficiales:
- RGPD, Reglamento (UE) 2016/679 (arts. 2.2.c, 4.15, 9, 25, 30, 32, 35; considerando 18): https://eur-lex.europa.eu/eli/reg/2016/679/oj
- LOPDGDD, Ley Orgánica 3/2018: https://www.boe.es/buscar/act.php?id=BOE-A-2018-16673
- MDR, Reglamento (UE) 2017/745 (arts. 2.1, 2.12, 2.27; considerando 19; anexo VIII, reglas 11 y 15): https://eur-lex.europa.eu/eli/reg/2017/745/oj
- MDCG 2019-11, *Qualification and classification of software* (ejemplo de app de fertilidad, clase I): https://health.ec.europa.eu/document/download/b45335c5-1679-4c71-a91c-fc7a4d37f12b_en
- Resumen de MDCG 2019-11 (anticoncepción → regla 15, clase IIb): https://www.simmons-simmons.com/en/publications/ck1t1brmb5c820b235aka2g0e/software-under-the-medical-devices-regulations y https://mhc.ie/latest/insights/product-regulatory-new-mdcg-guidance-on-software-as-medical-device-is-rule-11-sufficiently-clear-now
- FDA, clasificación del software de anticoncepción (clase II): https://www.federalregister.gov/documents/2019/03/06/2019-04028/medical-devices-obstetrical-and-gynecological-devices-classification-of-the-software-application-for
- Cyber Resilience Act, Reglamento (UE) 2024/2847: https://eur-lex.europa.eu/eli/reg/2024/2847/oj
- Comisión Europea, notificaciones del CRA desde el 11 sep 2026 y obligaciones principales desde el 11 dic 2027: https://commission.europa.eu/news-and-media/news/safer-and-more-secure-digital-products-2026-09-11_en y https://digital-strategy.ec.europa.eu/en/policies/cra-reporting
- Directiva (UE) 2019/882 (accesibilidad): https://eur-lex.europa.eu/eli/dir/2019/882/oj · Ley 11/2023: https://www.boe.es/buscar/act.php?id=BOE-A-2023-11022
- Reglamento de IA (UE) 2024/1689: https://eur-lex.europa.eu/eli/reg/2024/1689/oj
- LPI, RDL 1/1996 (arts. 100, 102 y 160; texto del art. 100 comprobado en el BOE el 28 dic 2026): https://www.boe.es/buscar/act.php?id=BOE-A-1996-8930
- Directiva 2009/24/CE (arts. 1.2, 5, 6 y 8): https://eur-lex.europa.eu/eli/dir/2009/24/oj
- TJUE, C-406/10 *SAS Institute*: https://curia.europa.eu/juris/liste.jsf?num=C-406/10
- Ley 1/2019 de Secretos Empresariales (art. 2): https://www.boe.es/buscar/act.php?id=BOE-A-2019-2364 · comentario: https://www.garrigues.com/es_ES/noticia/el-secreto-empresarial
- Ley 24/2015 de Patentes (art. 61): https://www.boe.es/buscar/act.php?id=BOE-A-2015-8328
- Ley 17/2001 de Marcas: https://www.boe.es/buscar/act.php?id=BOE-A-2001-23093
- Términos de uso de Flo (cláusula 7.2.2, versiones IT y DA consultadas): https://flo.health/it/condizioni-duso · https://flo.health/da/vilkar-for-brug · portal legal: https://flo.health/privacy-portal/legal-documents-and-policies

Estándares:
- OWASP MASVS v2.1.0 (incluye MASVS-PRIVACY): https://github.com/OWASP/owasp-masvs/releases · https://mas.owasp.org/checklists/MASVS-PRIVACY · MASTG: https://mas.owasp.org/MASTG/
- ISO/IEC 27701:2025 (norma independiente, 14 oct 2025): https://www.dnv.com/news/2025/iso-iec-27701-standard-update-release/
- ISO/IEC 27001:2022 https://www.iso.org/standard/27001 · ISO/IEC 25010:2023 https://www.iso.org/standard/78176.html · ISO/IEC 25023:2016 https://www.iso.org/standard/35747.html · IEC 62304 https://www.iso.org/standard/38421.html · ISO 14971:2019 https://www.iso.org/standard/72704.html · ISO 82304-1:2016 https://www.iso.org/standard/59543.html
- WCAG 2.2: https://www.w3.org/TR/WCAG22/

Android (documentación oficial):
- Keystore: https://developer.android.com/privacy-and-security/keystore
- Copias y `dataExtractionRules`: https://developer.android.com/identity/data/autobackup
- Visibilidad de notificaciones en la pantalla bloqueada: https://developer.android.com/develop/ui/views/notifications/build-notification#lockscreenNotification
- `PackageInstaller`: https://developer.android.com/reference/android/content/pm/PackageInstaller
- Firma de apps y rotación de clave (`apksigner`): https://developer.android.com/tools/apksigner
- Verificación de dependencias de Gradle: https://docs.gradle.org/current/userguide/dependency_verification.html

*Las referencias a ISO, MDCG, CRA y MASVS se comprobaron con búsquedas el 28 dic 2026. El texto literal del art. 100 LPI se comprobó en el BOE. Los números exactos de cláusula de los términos de Flo pueden cambiar: volver a comprobarlos antes de la Fase 2.*
