# 0003 · Actualizaciones desde las releases de GitHub (30 dic 2026)

Cada release `vX.Y.Z` lleva `MIA-X.Y.Z.apk`, `update.txt` (versión, `versionCode`, SHA-256, tamaño y notas) y
`update.sig` (ECDSA P-256 sobre `update.txt`). La app lee `releases/latest/download/`, sin API ni token.

Se instala solo si: la firma del manifiesto es válida, el SHA-256 y el tamaño coinciden, el `versionCode` es mayor
y el APK está firmado con el mismo certificado que la app instalada. Android pide siempre confirmación.

- Red: solo `update/`, solo HTTPS, solo servidores de GitHub, sin enviar datos.
- Se puede desactivar en Ajustes (SEC-UPD-08). No hay opción «solo wifi»: la búsqueda pesa menos de 1 KB y la
  descarga se inicia a mano.
- Desviación de SEC-UPD-02: se usa ECDSA P-256 en lugar de Ed25519, porque Android no trae Ed25519 antes de la 13.
- La clave privada del manifiesto vive fuera del repositorio (`~/Documents/MIA-firma/update-ec.pem`). Si se pierde,
  las apps instaladas no podrán actualizarse solas.
