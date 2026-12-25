#!/bin/bash
# Builds our fork of Cobalt (github.com/chatsgate/cobalt) from the commit in connector-cobalt/cobalt.commit into the local Maven repository, where
# connector-cobalt finds it as com.github.auties00:cobalt-lib. Does nothing when that very commit was built before. It takes ten minutes or more on a slow
# machine, so it runs with low priority and two processors; COBALT_CPUS changes that. Needs JDK 25, Maven, git; on Windows from Git Bash.
set -e
cd "$(dirname "$0")/.."
commit=$(tr -d '[:space:]' < connector-cobalt/cobalt.commit)
version=$(sed -n 's#.*<cobalt.ver>\(.*\)</cobalt.ver>.*#\1#p' pom.xml)
mark="$HOME/.m2/repository/com/github/auties00/cobalt-lib/$version/built-from"
[ "$(cat "$mark" 2>/dev/null)" = "$commit" ] && { echo "Cobalt $version is there, built from $commit"; exit 0; }
work=$(mktemp -d); trap 'rm -rf "$work"' EXIT
git init -q "$work"; cd "$work"
git fetch -q --depth 1 https://github.com/chatsgate/cobalt.git "$commit"; git checkout -q FETCH_HEAD
[ "$(git rev-parse HEAD)" = "$commit" ]
rm -f "$mark"
sh tools/libsignal/build.sh
MAVEN_OPTS="-Xmx1800m -XX:+UseSerialGC -XX:ActiveProcessorCount=${COBALT_CPUS:-2}" nice -n 19 mvn -B -q -Dmaven.test.skip=true -pl modules/lib -am install
echo "$commit" > "$mark"
echo "Cobalt $version built from $commit"
