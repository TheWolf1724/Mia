# Punto de continuación (28 dic 2026, noche)
**0.3.0 (iconos propios + tour inicial omitible):** programada, compila, tests pasan, `MIA-0.3.0.apk` generado. Guardada en commit local.

El agente se paró a petición del usuario cuando iba a probar la opción de omitir. Falta:
1. Probar en emulador (AVD `mia-flo`): "Omitir tutorial" en instalación limpia, y actualizar desde 0.2.0 conservando datos (instalar MIA-0.2.0.apk, meter datos, instalar 0.3.0 encima).
2. Revisar la lámina `analisis-local/mia/v3/lamina-iconos.png` (si no existe, generarla con `design/iconos/iconos.py`).
3. Enseñar al usuario la lámina y las capturas del tour (`analisis-local/mia/v3/bien-*.png`) y recoger sus cambios.
4. De antes: probar en móvil real, bloqueo, copia/restauración, informe; copiar `~/Documents/MIA-firma/` fuera del PC.

Compilar: `./build.sh :app:assembleRelease`. Todo en local. Reglas: AGENTS.md (Sonnet = "jeannette", Opus = "icv").
