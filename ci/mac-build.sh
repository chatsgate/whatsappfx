#!/bin/bash
# Builds the two Mac programs on the runner the way release.ps1 does, twice (9.9.1 and 9.9.2, versions that exist nowhere), into
# ci-served/, which ci/fake-curl.sh serves in place of GitHub: ci/mac-smoke.sh installs 9.9.1 and updates it to 9.9.2.
set -e
SERVED="$PWD/ci-served"; rm -rf "$SERVED"; mkdir -p "$SERVED"
COBALT_CPUS=4 bash ci/build-cobalt.sh
mkdir -p ci-fixture/db; cp connector-cobalt/src/test/resources/android/msgstore.db ci-fixture/db/
while read -r f; do mkdir -p "ci-fixture/$(dirname "$f")"; echo stub > "ci-fixture/$f"; done <<'FILES'
Media/WhatsApp Business Images/IMG-20251206-WA0001.jpg
Media/WhatsApp Business Voice Notes/202549/PTT-20251206-WA0002.opus
Media/WhatsApp Business Documents/Sent/DOC-20251206-WA0003.pdf
Media/WhatsApp Business Stickers/STK-20251206-WA0005.webp
FILES
for v in 9.9.1 9.9.2; do
  mkdir -p "$SERVED/v$v"
  for m in whatsappfx:ui whatsappcli:cli; do
    name=${m%:*}; module=${m#*:}
    merge=(); [ -f "$SERVED/$name.update.json" ] && merge=("-Djr.updateMergeFrom=$SERVED/$name.update.json")
    mvn -B -q -DskipTests -Pmac-aarch64 -Djrexe -Djr.source=url "-Djrexe.version=$v" -Dwa.build.kind=release "${merge[@]}" -pl $module -am clean package
    cp $module/target/jr/release/* "$SERVED/v$v/"
    cp "$SERVED/v$v/$name.update.json" "$SERVED/"
  done
  ls -la "$SERVED/v$v"
done
