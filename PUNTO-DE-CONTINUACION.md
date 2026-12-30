# Punto de continuación (30 dic 2026)
**Publicada 0.6.0** (30 dic): revisada por agentes independientes y probada en emulador; falta probar en móvil
(en especial escribir notas deprisa).

**Pendiente:**
1. PIN propio de MIA opcional (quien sepa el del móvil entra).
2. Actualizar SQLCipher (4.6.1) probando que abre la base existente; verificación de dependencias de Gradle;
   «deshacer importación».
3. Aprendizaje: olvidos según tus respuestas, píldora de urgencia, temperaturas alteradas (docs/base-cientifica.md §4).
4. Uso: accesos directos del icono, editar una regla como rango, recordar la copia, fiabilidad de avisos.
5. Letra 1.5: «Calendario» se recorta. No prerrellenar temperatura, peso y sueño con valores fijos.
6. Guardar fuera del PC `~/Documents/MIA-firma/`.

Compilar solo con `./build.sh` (`-Pemulador` para el emulador). Emulador: solo si el usuario lo pide, con 2 núcleos,
CPU al 120 %, gráficos por software y vigilante de temperatura; nunca a la vez que una compilación.
