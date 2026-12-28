# Changelog
Formato: Keep a Changelog. Versionado: SemVer.

## [Sin publicar]
### Añadido
- Estructura del proyecto, reglas para agentes, instrucciones y documentación inicial.
- Integración de módulos y revisión de seguridad (docs/revision-seguridad.md): fecha prevista única para UI y
  recordatorios (`outlook`), el flujo de regla marca el día, aviso de pérdida de clave con restauración,
  frase de paso de 12 caracteres o 5 palabras, permisos de notificaciones y alarmas exactas, avisos siempre
  discretos con bloqueo, FLAG_SECURE desde el primer fotograma, R8 elimina `Log`.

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
