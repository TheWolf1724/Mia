# Sistema de diseño de MIA (v0.3.0)

Rediseño completo de la interfaz tras la prueba de 0.1.0 («el diseño es horrible, súper tosco y difícil de usar»).
Identidad propia: no se toman colores, iconos, ilustraciones, textos ni composición de Flo ni de ninguna otra app
(ver AGENTS.md, «sala limpia»). Referencias generales usadas: guías de Material 3 y de diseño Android.

## 1. Auditoría de 0.1.0 (qué fallaba)
| Problema | Dónde | Consecuencia |
|---|---|---|
| Muros de texto: la portada eran tres tarjetas de párrafos («Fecha estimada…», «Margen probable (80 %)…», aviso largo) | Hoy | No se entiende nada «de un vistazo» |
| Ningún elemento visual del ciclo | Hoy | Hay que leer para saber en qué punto estás |
| El aviso de estimación aparecía dos veces y grande | Hoy | Ruido; se percibía como alarma |
| Registro como pestaña con 20 tarjetas apiladas y chips de texto con emoji | Registro | Larguísimo, sin jerarquía; la intensidad eran tres chips por síntoma |
| No se podía añadir una opción desde el registro | Registro | Había que ir a Ajustes → Categorías |
| Ajustes como una columna de tarjetas con botones, radios y steppers mezclados | Ajustes | Difícil de encontrar nada |
| Bienvenida: todo en una pantalla larga; el botón «Empezar» quedaba fuera de la vista | Bienvenida | Parecía que no había forma de seguir |
| Morado genérico de plantilla, Roboto, esquinas medianas, emojis como iconos de navegación | Global | Aspecto «por defecto», tosco |
| Calendario con leyenda al final, mes sin deslizamiento | Calendario | La leyenda no se veía al mirar el mes |
| Análisis: líneas de texto («Ciclo medio: 28 días»), barras sin etiquetas | Análisis | Poco útil |

## 2. Principios
1. **Un vistazo**: cada pantalla responde a una pregunta con un elemento visual (anillo, rejilla, barras) y una cifra grande.
2. **Un toque**: lo frecuente (regla de hoy, lo que más registras) está a un toque desde Hoy y desde la barra inferior.
3. **Calma**: colores cálidos y suaves, sin rojo de alarma; los avisos legales son discretos pero siempre presentes donde hay estimaciones.
4. **Honestidad**: toda fecha futura se presenta como estimación con su margen; nunca «días seguros» ni probabilidad de embarazo. Texto fijo: «Es una estimación. MIA no es infalible ni es un anticonceptivo.»
5. **Control**: todo lo preconfigurado se puede ocultar y se puede crear lo propio desde la misma pantalla en que se usa.
6. **Accesible**: contraste AA en todos los pares de texto, objetivos táctiles ≥ 48 dp, todo escala con el tamaño de letra del sistema, descripciones para TalkBack en anillo, calendario y gráficos.

## 3. Color
Paleta «ciruela, arcilla y salvia» sobre crema cálido. Roles de Material 3 + colores semánticos del ciclo (`CycleColors`).
No se usa color dinámico (Material You) para que los colores del ciclo sean estables y reconocibles.

### Claro
| Rol | Color | Uso |
|---|---|---|
| primary / onPrimary | `#7A3A6A` / `#FFFFFF` | Botón registrar, selección, cifras de análisis |
| primaryContainer | `#FFD7F0` / `#35072D` | Ánimo, selección suave |
| secondary (arcilla) | `#8A4B36` | Fase folicular, avisos de servicio |
| secondaryContainer | `#FFDCCF` / `#3A1409` | Síntomas, retraso, permisos |
| tertiary (salvia) | `#3F6646` | Privacidad, confirmaciones |
| tertiaryContainer | `#CFEBCF` / `#0B2711` | Tarjeta de privacidad |
| background / surface | `#FFF8F5` / `#2A1F26` | Fondo crema |
| surfaceContainerLow…Highest | `#FCF1F2` … `#EDE0E6` | Tarjetas y rellenos |
| onSurfaceVariant | `#5C4B55` | Texto secundario |
| **Regla** period / onPeriod | `#B0213F` / `#FFFFFF` | Días de regla, botón «Me ha venido» |
| periodSoft / onPeriodSoft | `#FFDADF` / `#5A0A1E` | Regla prevista, tarjeta de regla |
| **Fértil** fertile / onFertile | `#CDEBD2` / `#0B3A1C` | Ventana fértil estimada (relleno) |
| fertileStrong | `#3F7A52` | Ventana fértil en el anillo |
| **Ovulación** | `#8F5300` | Anillo del día estimado, línea media |
| **Lútea** luteal / onLuteal | `#E9E0F5` / `#2E2340` | Fase lútea, distintivos |

### Oscuro
| Rol | Color |
|---|---|
| primary / onPrimary | `#F3AEDD` / `#4C1240` |
| primaryContainer | `#652A58` / `#FFD7F0` |
| secondaryContainer | `#6B3422` / `#FFDCCF` |
| tertiaryContainer | `#27492E` / `#CFEBCF` |
| background / onSurface | `#1A1317` / `#F1DEE7` |
| onSurfaceVariant | `#D7C1CC` |
| period / onPeriod | `#FFB1BD` / `#66001C` |
| periodSoft / onPeriodSoft | `#6E1A2D` / `#FFDADF` |
| fertile / onFertile | `#24452D` / `#CDEBD2` |
| ovulation | `#FFBA5E` |
| luteal / onLuteal | `#3D3450` / `#E9E0F5` |

### Contraste (WCAG 2.1, calculado)
Todos los pares de texto ≥ 4,5:1 (AA). Mínimos: claro, ovulación sobre fondo 5,87; arcilla sobre fondo 6,37;
regla con texto blanco 6,70. Oscuro: contorno 5,87; resto ≥ 7,6. El contorno claro (`#8A7882`, 3,93:1) solo se usa
para bordes y elementos no textuales (mínimo 3:1). Los segmentos atenuados del anillo son decorativos: la
información está siempre también en texto.

## 4. Tipografía
**Nunito** (variable, pesos 400–800), redondeada y cálida, legible en tamaños pequeños.
Licencia SIL Open Font License 1.1 — copia en `docs/diseno/licencias/OFL-Nunito.txt`; fuente en
`app/src/main/res/font/nunito.ttf` (google/fonts, `ofl/nunito/Nunito[wght].ttf`, SHA-256
`bb55a5ca5c2042335b3991af27c4d0705d0ef41cac6164ac737fd8f2a1e85207`). Empaquetada: la app no descarga nada.
Se acredita en Ajustes → Acerca de MIA.

| Estilo | Tamaño / interlínea / peso | Uso |
|---|---|---|
| displayLarge | 56/60 ExtraBold (64 en el anillo) | Cifra central de Hoy |
| displaySmall | 34/40 ExtraBold | «Hola, soy MIA», textos largos del anillo |
| headlineMedium | 26/32 ExtraBold | Título de pestaña, preguntas de bienvenida, cifras de análisis |
| headlineSmall | 22/28 Bold | Título de subpantalla, fechas de tarjetas |
| titleMedium | 16/22 Bold | Filas, cabeceras de tarjeta |
| bodyLarge/Medium | 16/24 y 14/20 Medium | Texto |
| bodySmall | 12/16 Medium | Avisos discretos |
| labelMedium | 12/16 Bold | Etiquetas de opciones, leyenda |
Todo en `sp`: respeta el tamaño de letra del sistema.

## 5. Formas, espacio y elevación
- Esquinas: 8 (xs), 12 (s, celdas), 20 (m, burbujas y bloques internos), 28 (l, tarjetas), 32 (xl).
- Margen lateral 20 dp; separación entre bloques 16 dp; dentro de tarjeta 12 dp.
- Sin sombras: jerarquía por tono de superficie (surfaceContainerLow → High). Solo el botón central tiene 2 dp.
- Objetivos táctiles ≥ 48 dp (burbujas 56 dp, botones principales 56 dp de alto).

## 6. Iconografía (0.3.0: sin emojis)
- **Navegación y acciones**: Material Symbols **Rounded** (Apache 2.0, `material-icons-extended`). Contorno en pestañas no
  seleccionadas, relleno en la seleccionada.
- **Todo lo que se registra** (20 categorías, 115 opciones preconfiguradas y 22 generales para lo propio): iconos propios de MIA.
  Ver decisión 0002 y la lámina `analisis-local/mia/v3/lamina-iconos.png`.
  - Rejilla 24 × 24, zona útil 2–22; trazo 1,75 con extremos y uniones redondeadas; rellenos solo para acentos.
  - Un solo color (se tiñe con el tema: claro/oscuro); los matices se hacen con opacidad (0,35–0,5), nunca con colores fijos.
  - Legibles a 24–32 dp: como mucho un objeto principal y un acento (p. ej. el rayo de «dolor» en la esquina superior derecha).
  - Motivos comunes: **rayo** = dolor o molestia (regla, cabeza, espalda, articular, orinar, pecho, sexo); **caras** = ánimo;
    **estómago** = digestión; **tira/test** con ventana = tests; **barra diagonal** = «sin» (sin flujo, sin relaciones, sin protección).
  - Escalas graduadas: flujo (manchado = puntos → gota ligera/moderada con relleno parcial → abundante llena → muy abundante con gotas),
    energía (batería de 1 a 5 barras), deseo (corazón con relleno pequeño, mediano y lleno).
  - Temas íntimos con símbolos sobrios y no explícitos (gotas, texturas, corazones, escudo, silueta).
- Fuente: `design/iconos/svg/*.svg` (con `<title>` en español); `design/iconos/iconos.py` genera `ui/icons/MiaIconData.kt`
  y la lámina; orden de galería en `design/iconos/orden.txt`. `IconRefs` decide el icono: elección guardada (`mia:<id>`),
  clave del catálogo, emoji antiguo traducido o genérico por tipo.
- Distintivo de categoría: círculo con el color de la paleta (`Category.tint`) + icono propio. Burbuja de opción: icono en
  `onSurfaceVariant` sin marcar; marcada, relleno y color de su categoría.
- Crear/editar: galería por grupos (Generales y cada categoría), 48 dp por icono, con nombre para TalkBack.

## 7. Movimiento
- Registro: entra deslizándose desde abajo (hoja a pantalla completa) y sale hacia abajo.
- Pestañas: fundido cruzado. Bienvenida: deslizamiento lateral corto + fundido en la dirección del paso.
- Tarjetas plegables: `animateContentSize`. Calendario: deslizamiento horizontal entre meses (pager).
- Duraciones por defecto de Material (≈ 300 ms); nada en bucle ni decorativo.

## 8. Pantallas
### Navegación
Barra inferior con cuatro destinos — **Hoy, Calendario, Análisis, Ajustes** — y en el centro un botón redondo grande
**+ (Registrar el día)**. Registro deja de ser pestaña: se abre desde el botón central, desde Hoy o desde un día del calendario.
Las subpantallas (Recordatorios, Categorías, Mi ciclo, Privacidad, Copia, Acerca de) se abren encima con flecha atrás;
el gesto atrás cierra subpantalla → registro → vuelve a Hoy.

### Hoy
1. Cabecera: «Hoy» + fecha; campana a Recordatorios.
2. **Anillo del ciclo** (Canvas, `CycleRing.kt`): un segmento por día del ciclo en curso, coloreado por fase
   (regla, folicular, fértil, ovulación, lútea), días pasados en color pleno y futuros atenuados, marcador blanco en hoy.
   Centro: una cifra grande («15 / días (estimación)», «Día 2 / de regla», «3 / días de retraso», «Mañana») y la píldora «Día N del ciclo».
   Debajo, la fase de hoy con su punto de color. TalkBack lee todo en una frase.
3. Dos acciones: **Me ha venido** (granate; si hoy ya es regla, «✓ Hoy con regla» permite quitarlo) y **Registrar día**.
4. Dos tarjetas: **Próxima regla** (fecha + «probable del X al Y», margen del 80 %) y **Ventana fértil** (rango o «Ahora», ovulación ~fecha); debajo, en pequeño, el aviso de estimación.
5. Si hay retraso: tarjeta serena con causas posibles y «No insistir en 3 días».
6. **¿Cómo estás hoy?**: fila deslizable de burbujas con lo que más registras (90 días) o, al principio, síntomas y ánimo básicos.
7. **Sobre esta estimación** (plegada, con contador de avisos): avisos del motor, explicación, ciclos usados, media, variabilidad y margen del 95 %.

### Registro (hoja inferior a pantalla completa)
- Cabecera fija: cerrar · ‹ Hoy/Ayer/día › (toca para elegir fecha) · buscar.
- **Regla** (tarjeta rosada): interruptor «Regla» + escala de cantidad de un solo valor (Manchado → Muy abundante, con gotas) + «Coágulos».
- **Lo que más usas**: rejilla de favoritos automáticos (frecuencia de los últimos 90 días; sin cambiar la base de datos).
- Cada categoría es una tarjeta **plegable** con distintivo, nombre, resumen de lo marcado y contador. Abiertas por defecto:
  Síntomas, Ánimo y las que ya tienen algo ese día.
- Opciones en **rejilla de burbujas** (56 dp, 3–6 columnas según ancho y tamaño de letra); marcada = relleno de color + borde + ✓.
  Intensidad **evidente**: bajo la rejilla, «¿Con qué intensidad?» con botones segmentados Leve/Media/Fuerte por cada
  opción marcada; la burbuja muestra 1–3 puntos. No se ofrece en regla, productos ni tests.
- Burbuja **+ Añadir** al final de cada rejilla: crea una opción propia (nombre + emoji) sin salir.
- Números (temperatura, peso, horas): campo con − y + (pasos 0,05 °C, 0,1 kg, 0,5 h). Contador (agua): píldora grande − n +.
- Botón **Listo** fijo abajo. «Personalizar categorías» al final.
- Se dibuja en la misma ventana (no es un diálogo): hereda FLAG_SECURE y gestiona el teclado.

### Calendario
- Mes con deslizamiento horizontal y flechas; «Hoy» aparece si te alejas.
- **Leyenda siempre arriba** en una línea: regla (relleno), prevista (relleno suave + borde discontinuo), fértil (est.), ovulación (est., anillo), con registros (punto).
- Celdas: hoy con anillo oscuro y número en negrita; seleccionado con fondo suave; 6 filas fijas para que no salte la altura.
- **Editar días de regla**: botón que activa un modo con aviso «Toca los días…» y «Hecho».
- Panel del día: etiquetas de color, resumen de lo registrado, aviso de estimación si procede y «Registrar este día / Ver o editar».

### Análisis
- Cuatro **tarjetas de cifra**: ciclo medio, regla media, variabilidad, más corto–largo (con nº de reglas).
- **Barras** de duración de los últimos 8 ciclos con valor encima, mes debajo y media discontinua.
- **Historial** como barras horizontales: parte de regla en granate y el resto del ciclo en la pista.
- **Lo más frecuente en cada fase**: punto de color de la fase + chips con recuento.
- Temperatura y peso: último valor grande, área bajo la línea, mínimo/máximo y fechas de los extremos.
- Informe para el médico: interruptor de notas + botón grande.

### Ajustes
Tarjeta de privacidad arriba y tres grupos de filas con icono, título, subtítulo de estado y flecha:
- Tu ciclo: Mi ciclo y modo · Recordatorios · Categorías y opciones.
- Privacidad y datos: Bloqueo y privacidad · Copia de seguridad.
- MIA: Acerca de (versión, avisos, licencias) · Borrar todos los datos (rojo, con confirmación).
Subpantallas: **Mi ciclo y modo** (modos como filas con icono y explicación, duraciones con − +, año de nacimiento,
ventana fértil); **Bloqueo y privacidad**; **Copia de seguridad**; **Recordatorios** (grupos Regla / Otros / Mis recordatorios,
horas como chips con reloj); **Categorías** (lista plegable con interruptor de visibilidad y edición de opciones).

### Bienvenida (0.3.0: preguntas, permisos y guía; «Omitir tutorial» siempre visible)
0. Hola, soy MIA (anillo de muestra + tres ventajas: en tu móvil, sin cuenta ni internet, personalizable).
1. ¿Para qué quieres usar MIA? (modo).
2. ¿Cuándo empezó tu última regla? (calendario integrado).
3. ¿Cuántos días suele durar tu regla? (− 5 días +).
4. ¿Y tu ciclo completo? (− 28 días +).
5. Notificaciones (solo Android 13+ y si faltan): para qué sirven, qué pasa sin ellas, «Permitir» / «Ahora no».
6. Alarmas exactas (solo Android 12+ y si faltan): abre el ajuste del sistema y al volver muestra «Permitido».
   Ambas recuerdan que MIA no tiene permiso de internet.
7–10. Guía (ilustraciones propias): Hoy y el anillo (+ aviso de estimación), registrar con +, calendario, avisos y personalizar.
«Omitir tutorial» (arriba a la derecha) guarda lo contestado (lo no visto queda «sin indicar»), no pide permisos y abre Hoy.
La guía se puede volver a ver en Ajustes → Guía de uso. Al actualizar con la app ya configurada no se muestra.
Barra inferior **siempre visible**: Atrás · No lo sé (en las preguntas opcionales) · Siguiente/Listo. Progreso arriba («2 de 5»).

### Bloqueo
Distintivo grande con candado, «MIA está bloqueada», botón «Desbloquear» con huella. Sin cambios de comportamiento.

## 9. Avisos de estimación (dónde aparecen)
- Hoy: bajo las tarjetas de previsión (pequeño, con icono «i»); textos del anillo dicen «estimación».
- Calendario: leyenda «(est.)» y aviso en el panel del día si es previsto, fértil u ovulación.
- Recordatorios y Mi ciclo: subtítulos del interruptor de ventana fértil.
- Bienvenida (último paso), Análisis y Ajustes: «no es un producto sanitario ni sirve como anticonceptivo».
- Acerca de MIA: «no existen “días seguros”». Nunca se muestra probabilidad de embarazo ni «días seguros».

## 10. Seguridad que se conserva
Sin cambios en `engine/`, `data/`, `security/`, `reminders/` ni contratos. FLAG_SECURE desde `onCreate`; bloqueo
biométrico; nada visible hasta saber si hay bloqueo; diálogo de pérdida de clave; los datos de salud no se guardan en
el estado guardado de la actividad (`remember`, no `rememberSaveable`, en campos de texto de salud); el registro se
dibuja en la misma ventana. Sin permiso INTERNET (la fuente va dentro del APK).
