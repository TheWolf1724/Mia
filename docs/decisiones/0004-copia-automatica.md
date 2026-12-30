# 0004 · Copia automática ante actualizaciones (30 dic 2026)

Archivo `auto.snapshot` en `noBackupFilesDir`, cifrado y autenticado con AES-256-GCM y clave no extraíble del Keystore.
Se reescribe tras cada cambio de datos (también al instalar un APK a mano queda al día).

Al abrir la app, antes de cualquier escritura, se restaura si la base aparece vacía, o si la copia es de otra versión
mayor o menor y falta o ha cambiado algo (una sola vez por versión, y no si quedaron cambios sin copiar). Lo añadido
después se conserva. Si la base está dañada o falla la migración, se aparta (`.failed`) y se reconstruye desde la copia.
Una copia ilegible se aparta (`.bad`), no se sobrescribe. Antes de instalar una versión grande la copia es obligatoria. «Borrar todo» elimina copia y clave.

Límites: no protege si se desinstala la app, se pierde el móvil o se borran sus datos (para eso está la copia manual).
Con root y el móvil desbloqueado, un atacante puede usar la clave como lo haría la app.
