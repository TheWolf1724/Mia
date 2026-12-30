#!/bin/bash
# Compila, firma el manifiesto y publica la versión de VERSION como release de GitHub.
# Necesita: keystore.properties, la clave del manifiesto (fuera del repo) y .env.github. Uso: ./release.sh "notas en una línea"
set -euo pipefail
cd "$(dirname "$0")"
notes=${1:?Faltan las notas de la versión}
version=$(cat VERSION); tag="v$version"
key=${MIA_UPDATE_KEY:-$HOME/Documents/MIA-firma/update-ec.pem}
[ -f keystore.properties ] && [ -f "$key" ] && [ -f .env.github ] || { echo "Falta una clave o el token." >&2; exit 1; }
[ -z "$(git status --porcelain)" ] || { echo "Hay cambios sin commitear." >&2; exit 1; }
./build.sh test :app:assembleRelease
IFS=. read -r major minor patch <<<"$version"
out=$(mktemp -d); trap 'rm -rf "$out"' EXIT
cp app/build/outputs/apk/release/app-release.apk "$out/MIA-$version.apk"
printf 'versionName=%s\nversionCode=%d\nsha256=%s\nsize=%s\nnotes=%s\n' "$version" $((major * 10000 + minor * 100 + patch)) \
  "$(sha256sum "$out/MIA-$version.apk" | cut -d' ' -f1)" "$(stat -c%s "$out/MIA-$version.apk")" "${notes//$'\n'/ }" > "$out/update.txt"
openssl dgst -sha256 -sign "$key" -out "$out/update.sig" "$out/update.txt"

. ./.env.github
auth() { echo "Authorization: Bearer $GITHUB_TOKEN"; }
api=https://api.github.com/repos/TheWolf1724/Mia
# Primero en borrador: la release no se ve hasta que tiene todos sus archivos.
body=$(python3 -I -c 'import json,sys; print(json.dumps({"tag_name":sys.argv[1],"name":"MIA "+sys.argv[1][1:],"body":sys.argv[2],"draft":True,"target_commitish":sys.argv[3]}))' "$tag" "$notes" "$(git rev-parse HEAD)")
id=$(curl -sf -H @<(auth) "$api/releases" -d "$body" | python3 -I -c 'import json,sys; print(json.load(sys.stdin)["id"])')
for f in "MIA-$version.apk" update.txt update.sig; do
  curl -sf -H @<(auth) -H 'Content-Type: application/octet-stream' --data-binary "@$out/$f" \
    "https://uploads.github.com/repos/TheWolf1724/Mia/releases/$id/assets?name=$f" >/dev/null
done
curl -sf -X PATCH -H @<(auth) "$api/releases/$id" -d '{"draft":false,"make_latest":"true"}' >/dev/null
cp "$out/MIA-$version.apk" . 
echo "Publicada $tag"

# Solo se conservan las dos últimas versiones del APK, aquí y en GitHub (las etiquetas git se quedan).
ls MIA-*.apk | sort -V | head -n -2 | xargs -r rm -v --
curl -sf -H @<(auth) "$api/releases?per_page=100" |
  python3 -I -c 'import json,sys; r=[x for x in json.load(sys.stdin) if not x["draft"]]; r.sort(key=lambda x: tuple(map(int, x["tag_name"].lstrip("v").split("."))), reverse=True); print(*(x["id"] for x in r[2:]))' |
  tr ' ' '\n' | while read -r old; do [ -z "$old" ] || curl -sf -X DELETE -H @<(auth) "$api/releases/$old"; done
