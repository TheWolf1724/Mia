# Instrucciones de desarrollo

## Compilar (cuando exista el código)
Java 21 obligatorio; siempre limitado:

    export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 ANDROID_HOME=$HOME/Android/Sdk
    systemd-run --user --scope -q -p MemoryMax=2560M -p MemorySwapMax=512M -p CPUQuota=200% \
      nice -n 19 ionice -c3 ~/Android/gradle/gradle-8.11.1/bin/gradle --no-daemon --max-workers=2 assembleRelease

## Versionado
SemVer (MAYOR.MENOR.PARCHE). La versión vive en `VERSION`; `versionCode` = MAYOR*10000 + MENOR*100 + PARCHE.
Cada release: actualizar VERSION y CHANGELOG.md, tag `vX.Y.Z`, APK firmado + SHA-256.

## Repositorios
Estado actual: solo git local. Lo siguiente es el plan para cuando se suba a GitHub.
- Código: repositorio privado.
- APK: repositorio público solo con releases (de ahí se autoactualiza la app).

## Firma
La clave de firma nunca entra en git. Hay que guardar copia de seguridad: si se pierde, no se puede actualizar la app instalada.
