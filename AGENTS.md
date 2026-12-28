# AGENTS.md — reglas para trabajar en MIA

## Orquestación
- Cada tarea se delega al modelo MÁS BARATO que dé el mejor resultado. Si hace falta Opus, se usa.
  - Haiku: tareas mecánicas (listados, formateo, renombrados, comprobaciones).
  - Sonnet (el usuario lo llama "jeannette"): investigación, implementación normal, tests, documentación.
  - Opus (el usuario lo llama "icv"): seguridad, privacidad, cifrado, normativa, algoritmo de predicción, arquitectura, auditorías.
- Si hay dudas sobre lo que quiere el usuario (dicta con erratas), preguntar.

## Reglas fijas
- Privacidad primero: los datos de salud nunca salen del dispositivo, ni van a logs, tests o GitHub. Solo datos ficticios.
- Coste cero: nada de servicios de pago (ojo con los minutos de Actions en repos privados).
- Commits y PR como `TheWolf1724` / `145658463+TheWolf1724@users.noreply.github.com`, sin ninguna atribución a IA.
- Sala limpia respecto a Flo: se estudian funciones y comportamiento; no se copia código, textos, imágenes, iconos ni marca.
- No tocar el sistema del equipo (módulos, paquetes, /etc) sin permiso explícito.
- Compilar SIEMPRE con límites de recursos (ver INSTRUCTIONS.md): un build sin límites ya colgó el PC.
- Documentar todo: cada decisión en docs/decisiones/, cada cambio en CHANGELOG.md, estado en PUNTO-DE-CONTINUACION.md.
- Por ahora TODO EN LOCAL: sin repos remotos, push ni releases. GitHub vendrá más adelante, cuando el usuario lo pida.
