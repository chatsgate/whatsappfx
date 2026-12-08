#!/bin/bash
# Test only, never for a release: builds jr from a branch and puts its macOS launcher into this runner's copy of jr-maven-plugin,
# so ci/mac-build.sh stamps the programs on a jr fix that is not released yet. Usage: ci/mac-jr.sh <jr branch>
set -e
ref=$1; root=$PWD; work="${RUNNER_TEMP:-/tmp}/jr-src"; rm -rf "$work"
git clone -q --depth 1 -b "$ref" https://github.com/jarrunner/jr.git "$work"
(cd "$work" && git log --oneline -1 && mvn -B -q clean package)
ver=$(sed -n 's/.*<jr.plugin.ver>\(.*\)<\/jr.plugin.ver>.*/\1/p' pom.xml)
mvn -B -q dependency:get -Dartifact=io.github.jarrunner:jr-maven-plugin:$ver
jar="$HOME/.m2/repository/io/github/jarrunner/jr-maven-plugin/$ver/jr-maven-plugin-$ver.jar"
mkdir -p "$work/patch/jarrunner/jr/maven"; cp "$work/dist/jr-macos-arm64" "$work/patch/jarrunner/jr/maven/"
(cd "$work/patch" && jar uf "$jar" jarrunner/jr/maven/jr-macos-arm64)
unzip -p "$jar" jarrunner/jr/maven/jr-macos-arm64 | shasum -a 256; shasum -a 256 "$work/dist/jr-macos-arm64"
