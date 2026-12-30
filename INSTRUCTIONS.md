# Instrucciones de desarrollo

## Compilar
Java 21 obligatorio. Usar siempre `./build.sh`, que limita memoria y CPU y no arranca con poca memoria libre:

    ./build.sh test
    ./build.sh :app:assembleRelease

No usar el emulador de Android en el equipo de desarrollo: lo ha apagado. Las pantallas se prueban en un móvil.

## Versionado
SemVer (MAYOR.MENOR.PARCHE). La versión vive en `VERSION`; `versionCode` = MAYOR*10000 + MENOR*100 + PARCHE.
Cada release: actualizar VERSION y CHANGELOG.md, tag `vX.Y.Z`, APK firmado + SHA-256.

## Repositorio
`https://github.com/TheWolf1724/Mia.git`, público: código y releases. La app se actualiza sola desde sus releases. El token de acceso está en `.env.github` (ignorado por git; nunca se sube
ni se escribe en la configuración de git). Para subir:

    git -c credential.helper= -c credential.helper='!f(){ . ./.env.github; echo username=TheWolf1724; echo "password=$GITHUB_TOKEN"; }; f' push -u origin main

## Publicar una versión
Subir `VERSION` y `CHANGELOG.md`, commitear, hacer push y ejecutar `./release.sh "notas en una línea"`.
Comprobar después: `MIA_NET=1 ./build.sh :app:testReleaseUnitTest --rerun`.

## Firma
Las claves (APK: `mia.jks`; manifiesto: `update-ec.pem`) nunca entran en git. Hay que guardar copia de seguridad: si se pierde, no se puede actualizar la app instalada.
