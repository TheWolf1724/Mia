# Punto de continuación (30 dic 2026)
**Publicada 0.7.0**: revisada por agentes independientes; la actualización desde la 0.6.0 (SQLCipher 4.17.0) se probó
en emulador. Falta probar en móvil.

**Pendiente:**
1. Probar en móvil: notas escritas deprisa, PIN propio, avisos.
2. compileSdk 36 permitiría SQLCipher 4.22 y Biometric 1.4 (requiere instalar el SDK); actualizar Gradle.
3. Revisión de accesibilidad.
4. Guardar fuera del PC `~/Documents/MIA-firma/` (sin él no hay más actualizaciones). Activar 2FA en GitHub.

Compilar solo con `./build.sh` (`-Pemulador` para el emulador). Si se cambia una librería, regenerar
`gradle/verification-metadata.xml` con `--write-verification-metadata sha256`. Emulador: solo si el usuario lo pide,
con 2 núcleos, CPU al 120 %, gráficos por software y vigilante; nunca a la vez que una compilación.
