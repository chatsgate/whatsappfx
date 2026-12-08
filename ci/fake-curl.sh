#!/bin/bash
# Stands in for curl on the CI runner only (first on PATH): the release downloads and update files of this repository come from
# ci-served/ (WA_SERVED), everything else goes to the real curl. jr runs curl for its jar, the update file and the update.
args=("$@"); url="${args[$((${#args[@]}-1))]}"; out=""
for ((i=0; i<${#args[@]}; i++)); do [ "${args[$i]}" = "-o" ] && out="${args[$((i+1))]}"; done
case "$url" in
  https://github.com/chatsgate/whatsappfx/releases/download/*) from="$WA_SERVED/${url#*/releases/download/}" ;;
  https://raw.githubusercontent.com/chatsgate/whatsappfx/main/update/*.json) n="${url##*/}"; from="$WA_SERVED/${n%.json}.update.json" ;;
  *) exec /usr/bin/curl "$@" ;;
esac
[ -f "$from" ] || { echo "fake-curl: nothing for $url" >&2; exit 22; }
mkdir -p "$(dirname "$out")" && cp "$from" "$out"
