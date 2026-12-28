# 0002 — Iconos propios en lugar de emojis (28 dic 2026)
**Decisión:** ningún emoji visible. Juego de iconos propio (158) dibujado en SVG (`design/iconos/svg/`, fuente única),
convertido por `design/iconos/iconos.py` a trazados absolutos que se compilan en `ui/icons/MiaIconData.kt`.
**Por qué:** petición de la persona usuaria; los emojis cambian según el fabricante, no se tiñen con el tema y en
temas íntimos resultaban poco serios. Sala limpia: dibujo propio, sin copiar iconos de Flo ni de otras apps.
**Datos:** sin migración. El campo `emoji` guarda `mia:<id>` para lo nuevo; lo preconfigurado se resuelve por clave;
los emojis antiguos de elementos propios se traducen con una tabla (`IconRefs.LEGACY_EMOJI`) o caen en un genérico.
Copias de seguridad con el mismo formato. Una copia hecha con 0.3.0 importada en 0.2.0 mostraría el texto `mia:…`
en vez de un emoji (sin pérdida de datos).
**Cómo añadir un icono:** crear el SVG con su `<title>`, añadir su nombre a `orden.txt`, ejecutar
`python3 design/iconos/iconos.py analisis-local/mia/v3/lamina-iconos.png`, revisar la lámina y compilar.
