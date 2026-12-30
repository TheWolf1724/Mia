# AGENTS.md — reglas para trabajar en MIA

## Orquestación
- Cada tarea se delega al modelo MÁS BARATO que dé el mejor resultado. Si hace falta Opus, se usa.
  - Haiku: tareas mecánicas (listados, formateo, renombrados, comprobaciones).
  - Sonnet: investigación, implementación normal, tests, documentación.
  - Opus: seguridad, privacidad, cifrado, normativa, algoritmo de predicción, arquitectura, auditorías.
- Si hay dudas sobre el encargo, preguntar.

## Reglas fijas
- Privacidad primero: los datos de salud nunca salen del dispositivo, ni van a logs, tests o GitHub. Solo datos ficticios.
- Coste cero: nada de servicios de pago (el repositorio es público).
- Commits y PR como `TheWolf1724` / `145658463+TheWolf1724@users.noreply.github.com`, sin ninguna atribución a IA.
- Sala limpia respecto a Flo: se estudian funciones y comportamiento; no se copia código, textos, imágenes, iconos ni marca.
- No tocar el sistema del equipo (módulos, paquetes, /etc) sin permiso explícito.
- Compilar SIEMPRE con límites de recursos (ver INSTRUCTIONS.md): un build sin límites ya colgó el PC.
- Documentar todo: cada decisión en docs/decisiones/, cada cambio en CHANGELOG.md, estado en PUNTO-DE-CONTINUACION.md.
- Conservar solo las dos últimas versiones del APK (lo hace `release.sh`).
- Los cambios grandes suben el segundo número de versión: es lo que activa la comprobación contra la copia automática.
  Si una migración transforma datos a propósito, debe adaptar antes la copia (data/Snapshot.kt) o la desharía.
- Antes de cada push: comprobar que no van tokens, claves, datos personales ni `analisis-local/`.
- No lanzar el emulador de Android ni máquinas virtuales en el equipo de desarrollo.
