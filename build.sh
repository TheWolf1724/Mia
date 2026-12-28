#!/bin/bash
# Compilación limitada y en exclusiva (nunca dos builds a la vez). Uso: ./build.sh <tareas gradle>
cd "$(dirname "$0")"
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 ANDROID_HOME=$HOME/Android/Sdk
exec flock /tmp/mia-build.lock systemd-run --user --scope -q -p MemoryMax=3G -p MemorySwapMax=512M -p CPUQuota=300% \
  nice -n 19 ionice -c3 "$HOME/Android/gradle/gradle-8.11.1/bin/gradle" --no-daemon --max-workers=2 --console=plain "$@"
