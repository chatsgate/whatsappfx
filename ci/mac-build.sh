#!/bin/bash
# Builds the two Mac programs on the runner the way release.ps1 does, twice (9.9.1 and 9.9.2, versions that exist nowhere), into
# ci-served/, which ci/fake-curl.sh serves in place of GitHub: ci/mac-smoke.sh installs 9.9.1 and updates it to 9.9.2.
set -e
SERVED="$PWD/ci-served"; rm -rf "$SERVED"; mkdir -p "$SERVED"
(cd connector && CGO_ENABLED=0 go build -trimpath -o wa-connector .)
file connector/wa-connector
(cd connector && WFX_FIXTURE_DIR="$PWD/../ci-fixture" go test -count=1 -run MakeFixtureForCI .)
for v in 9.9.1 9.9.2; do
  mkdir -p "$SERVED/v$v"
  for m in whatsappfx:ui whatsappcli:cli; do
    name=${m%:*}; module=${m#*:}
    merge=(); [ -f "$SERVED/$name.update.json" ] && merge=("-Djr.updateMergeFrom=$SERVED/$name.update.json")
    mvn -B -q -DskipTests -Pmac-aarch64 -Djrexe -DembedConnector -Djr.source=url "-Djrexe.version=$v" -Dwa.build.kind=release "${merge[@]}" -pl $module -am clean package
    cp $module/target/jr/release/* "$SERVED/v$v/"
    cp "$SERVED/v$v/$name.update.json" "$SERVED/"
  done
  ls -la "$SERVED/v$v"
done
