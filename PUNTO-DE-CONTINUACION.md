# Punto de continuación (28 dic 2026)
**0.2.0 compilada (rediseño completo):** `MIA-0.2.0.apk` (firmada). Diseño: docs/diseno/sistema-de-diseno.md. Capturas: analisis-local/mia/v2/.
Pruebas 0.1.0: docs/pruebas-0.1.0.md. Seguridad: docs/revision-seguridad.md.

Pendiente:
1. Probar 0.2.0 en móvil real y recoger opinión del diseño.
2. Sin verificar en 0.2.0: pantalla de bloqueo con huella/PIN, copia/restauración, informe, TalkBack.
3. Copia de seguridad de `~/Documents/MIA-firma/` (clave de firma y contraseña) fuera del PC.
4. GitHub y autoactualización cuando se pida (la app no tiene permiso de internet).

Compilar: `./build.sh :app:assembleRelease`. Emulador: AVD `mia-flo`. Todo en local.
