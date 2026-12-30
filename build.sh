#!/bin/bash
# Compilación limitada y en exclusiva (nunca dos builds a la vez). Uso: ./build.sh <tareas gradle>
cd "$(dirname "$0")"
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 ANDROID_HOME=$HOME/Android/Sdk
# 30 dic 2026: el PC se apagó dos veces con el emulador. Aquí solo compilar y tests de JVM.
libre=$(awk '/MemAvailable/{print int($2/1024)}' /proc/meminfo)
[ "$libre" -ge 6000 ] || { echo "Solo ${libre} MB libres; no compilo." >&2; exit 1; }
exec flock /tmp/mia-build.lock systemd-run --user --scope -q -p MemoryMax=3G -p MemorySwapMax=512M -p CPUQuota=150% \
  nice -n 19 ionice -c3 "$HOME/Android/gradle/gradle-8.11.1/bin/gradle" --no-daemon --max-workers=2 --console=plain "$@"
