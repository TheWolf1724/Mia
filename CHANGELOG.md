# Changelog
Formato: Keep a Changelog. Versionado: SemVer.

## [0.8.0] - 2026-12-30
### Cambiado
- Al registrar, la regla se marca en un calendario eligiendo el primer y el último día, en lugar del interruptor de
  un solo día. «Editar días de regla» funciona igual y sustituye a «Añadir una regla anterior».
- En «¿Cómo estás hoy?» y «Lo que más usas», síntomas, ánimo y demás van en apartados separados.
- El anillo tiene leyenda y colores de fase que se distinguen mejor.

### Corregido
- Con letra muy grande ya no se recortan los días del calendario ni el centro del anillo.

## [0.7.1] - 2026-12-30
### Corregido
- El calendario distingue el día de hoy, el seleccionado y la ventana fértil; la línea de media queda a su altura.
- El anillo no se desborda en apaisado; las pantallas de bloqueo se pueden desplazar.
- «Próximo aviso» se actualiza al cambiar los recordatorios; el buscador deja un solo nivel de flujo.
- La bienvenida no se acorta al girar; dos importaciones seguidas no pierden lo apuntado entre ambas.
- Mejoras para lector de pantalla y textos más claros.

## [0.7.0] - 2026-12-30
### Añadido
- PIN propio de MIA y oferta de bloqueo en la bienvenida.
- Deshacer una importación; apuntar una regla anterior con su primer y último día.
- Accesos directos en el icono; «Hecho» y «En 1 hora» en tus recordatorios; comprobar y probar los avisos.
- Recordatorio de copia de seguridad cada tres meses.
- Aprende de tus respuestas sobre reglas olvidadas; tiene en cuenta la pastilla del día después, el embarazo,
  el posparto, la anticoncepción y las temperaturas alteradas.
### Corregido
- Los avisos perdidos se recuperan; «Ya terminó» para el aviso de flujo; un sangrado suelto no alarga la regla.
- Peso, temperatura y sueño no parten de una cifra inventada.
### Seguridad
- Librería de cifrado actualizada (SQLCipher 4.17.0), huellas de las librerías fijadas, frases de paso más
  exigentes y protección frente a ventanas superpuestas.

## [0.6.0] - 2026-12-30
### Corregido
- La bienvenida ya no guarda duraciones de regla o ciclo que no hayas indicado.
- Un test de ovulación muy temprano o repetido ya no desplaza las fechas, y uno tardío no oculta un retraso.
- Los contadores ya no pierden pulsaciones rápidas; las notas y los números se guardan al terminar de escribir.
- «Borrar todo» quita también avisos visibles y alarmas, y respeta la búsqueda de actualizaciones desactivada.
### Seguridad
- Con bloqueo: se vuelve a pedir identidad para exportar, importar, sacar el informe o borrar; los avisos no
  tienen botones; apagar la pantalla bloquea.
- Límites más estrictos al importar copias; la clave de la base se guarda de forma duradera.
### Cambiado
- APK más pequeño y arranque con menos trabajo.
- Ovulación estimada un día antes (corregida la fase lútea de referencia) y regla de referencia de 4 días.
- Con test de LH o temperatura, la próxima regla se cuenta desde la ovulación; el test de hoy ya cuenta.
- El margen se ajusta a tus aciertos y fallos anteriores y se muestra cuánto se ha desviado MIA.
- Análisis e informe muestran solo medias de lo registrado.

## [0.5.0] - 2026-12-30
### Corregido
- La copia de seguridad dejaba de poder crearse con unos 180 días de flujo anotados.
- Cancelar o fallar al exportar (copia o informe) ya no borra un archivo que existía.
- Importar una copia no desactiva el bloqueo ni las notificaciones discretas.

### Añadido
- Copia automática cifrada dentro del móvil; tras una actualización grande se comprueba y se restaura lo que falte.

### Cambiado
- La búsqueda de actualizaciones es cada día a las 15:00, también con MIA cerrada (avisa con una notificación).

## [0.4.0] - 2026-12-30
### Añadido
- Actualización automática desde las releases de GitHub, verificada y desactivable (permisos de Internet e instalación).
- Preguntar si faltó apuntar una regla en un ciclo muy largo; ofrecer el modo Embarazo tras un test positivo.
- «Añadir una regla anterior» en el calendario, restaurar copia desde la bienvenida y fecha de la última copia.
- Cabecera propia en embarazo, posparto y anticoncepción hormonal.
### Cambiado
- Sin estimación de ovulación el anillo no inventa fase. «Recordar luego» no suena de madrugada.
- Los avisos perdidos con el móvil apagado se recuperan el mismo día. Los cálculos salen del hilo principal.
- Con el móvil bloqueado por PIN no se puede entrar sin autenticarse. No hay doble aviso nocturno.
### Corregido
- El día siguiente a marcar la regla se pregunta si continúa; una regla de un solo día no enseña la duración.
- Los ciclos largos (hasta 90 días) se aprenden en lugar de tratarse siempre como olvidos.
- La respuesta a un aviso se apunta en el día del aviso, y el aviso caduca a medianoche.
- Quitar el flujo quita la marca de regla que había puesto; desmarcar la regla borra su flujo.
- El informe para el médico ya no puede salir vacío al girar el móvil.
- La fecha de hoy cambia a medianoche con la app abierta.
- No se habla de retraso dentro del margen previsto, ni se calcula ventana fértil sin registros recientes.
- Reglas separadas menos de 10 días cuentan como una sola en todas las pantallas.
### Añadido
- Estructura del proyecto, reglas para agentes, instrucciones y documentación inicial.
- Integración de módulos y revisión de seguridad (docs/revision-seguridad.md): fecha prevista única para UI y
  recordatorios (`outlook`), el flujo de regla marca el día, aviso de pérdida de clave con restauración,
  frase de paso de 12 caracteres o 5 palabras, permisos de notificaciones y alarmas exactas, avisos siempre
  discretos con bloqueo, FLAG_SECURE desde el primer fotograma, R8 elimina `Log`.

## [0.3.0] - 2026-12-28
Iconos propios en lugar de emojis y bienvenida con permisos explicados y guía de uso.
### Cambiado
- Fuera todos los emojis visibles: cada categoría y cada opción preconfigurada tiene un icono propio y reconocible
  (158 iconos vectoriales, rejilla 24, trazo 1,75, esquinas redondeadas, tintados con el tema claro/oscuro).
  Fuente única en `design/iconos/svg/`; `design/iconos/iconos.py` genera `ui/icons/MiaIconData.kt` y la lámina de revisión.
- Escalas graduadas: flujo (puntos → gota con poco/medio/todo relleno → gota con gotas), energía (batería de 1 a 5),
  deseo (corazón cada vez más lleno). Temas íntimos con símbolos sobrios (gotas, texturas, corazones, escudo).
- La escala de cantidad de la regla, los chips de análisis, la intensidad y la lista de Categorías usan los iconos.
- Crear o editar categorías y opciones: galería con todos los iconos (por grupos) más 22 generales, en lugar del selector de emojis.
- Bienvenida: un permiso por pantalla (notificaciones en Android 13+, alarmas exactas en Android 12+; solo si faltan),
  explicando para qué sirve y qué pasa si no se concede, con «Permitir» y «Ahora no»; recuerda que MIA no usa internet.
- Bienvenida: guía breve de 4 pantallas con ilustraciones propias (Hoy y el anillo, registrar con +, calendario,
  avisos y personalizar). «Omitir tutorial» siempre visible: guarda lo ya contestado, no pide permisos y deja la app lista.
- Ajustes → «Guía de uso» para volver a verla. Quien actualiza con la app ya configurada no ve de nuevo la bienvenida.
### Corregido
- Hoy: la fila «¿Cómo estás hoy?» podía quedar desplazada y ocultar lo más usado al cargar el historial.
### Datos y compatibilidad
- Sin migración: el campo `emoji` guarda ahora `mia:<icono>` para lo nuevo. Lo preconfigurado se resuelve por su clave
  estable; los emojis antiguos de elementos creados por la persona se traducen al icono más parecido (o a uno genérico).
  Las copias de seguridad mantienen el mismo formato (las de 0.1–0.2 se importan sin cambios).
- Test nuevo `IconsTest`: toda clave del catálogo tiene icono, trazados válidos, compatibilidad con emojis antiguos.

## [0.2.0] - 2026-12-28
Rediseño completo de la interfaz (docs/diseno/sistema-de-diseno.md). Sin cambios en engine/, data/, security/, reminders/ ni contratos.
### Cambiado
- Identidad propia: paleta «ciruela, arcilla y salvia» en claro y oscuro (contraste AA), tipografía Nunito (OFL, empaquetada),
  iconos Material Symbols Rounded, esquinas amplias y superficies tonales.
- Navegación: Hoy · Calendario · botón central «+» para registrar · Análisis · Ajustes. Registro deja de ser pestaña.
- Hoy: anillo del ciclo dibujado (fases, hoy marcado) con una cifra central; botones «Me ha venido» y «Registrar día»;
  tarjetas de próxima regla y ventana fértil con aviso discreto; registro rápido con lo más usado; avisos del motor plegados.
- Registro como hoja a pantalla completa (misma ventana: FLAG_SECURE): escala de flujo con gotas (un solo nivel), favoritos
  automáticos (90 días), categorías plegables con rejilla de burbujas, intensidad con botones segmentados, botón «Listo» fijo.
- Calendario deslizable con leyenda arriba, modo «Editar días de regla» y panel del día con lo registrado.
- Análisis con tarjetas de cifras, barras con media, historial en barras, fases con chips y gráficos con área.
- Ajustes en grupos de filas con subpantallas (Mi ciclo y modo, Bloqueo y privacidad, Copia, Acerca de con licencias).
- Bienvenida en 6 pasos, una pregunta por pantalla, con botones siempre visibles; ahora pregunta también el modo y la duración del ciclo.
- Pantalla de bloqueo y de error rediseñadas; fondo de ventana claro/oscuro sin destello al abrir.
### Añadido
- Crear una opción propia desde el propio registro («+ Añadir»).

## [0.1.0] - 2026-12-28
Primera versión utilizable.
