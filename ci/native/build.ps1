# Builds a native image of the published app's jar, for measuring only: the exe is never shipped.
param([string]$Release = 'v0.4.2', [string]$Optimization = 'b')
$ErrorActionPreference = 'Stop'; $PSNativeCommandUseErrorActionPreference = $true
$w = "$env:RUNNER_TEMP/n"; New-Item -ItemType Directory -Force $w, "$w/out", "$w/classes" | Out-Null
gh release download $Release --pattern 'whatsappfx-*.jar' --dir $w
$jar = Get-ChildItem $w -Filter 'whatsappfx-*.jar' | Where-Object Name -NotMatch 'mac' | Select-Object -First 1
Move-Item $jar.FullName "$w/app.jar"
# JavaFX comes in the version StaticFX was built for; GraalVM's own classes must not be on the class path; gRPC and Undertow with its family are never loaded by the app
7z d "$w/app.jar" 'javafx' 'com/sun/javafx' 'com/sun/glass' 'com/sun/prism' 'com/sun/scenario' 'com/sun/marlin' 'com/sun/pisces' 'com/sun/openpisces' 'org/graalvm' 'com/oracle' 'io/grpc' 'io/undertow' 'org/xnio' 'org/jboss' 'org/wildfly' 'io/smallrye' 'com/arcadedb/server' 'META-INF/services/org.graalvm*' 'META-INF/services/com.oracle*' 'META-INF/services/io.grpc*' 'META-INF/services/org.xnio*' 'META-INF/services/io.smallrye*' 'META-INF/native-image' 'module-info.class' 'glass.dll' 'prism_*.dll' 'javafx_*.dll' 'decora_sse.dll' | Select-Object -Last 3
$central = 'https://repo1.maven.org/maven2'
foreach ($m in 'base', 'graphics', 'controls') { curl.exe -fsSL --retry 5 -o "$w/fx-$m.jar" "$central/org/openjfx/javafx-$m/27/javafx-$m-27-win.jar" }
curl.exe -fsSL --retry 5 -o "$w/fx-static.jar" "$central/us/hebi/graalvm/jfx-static-libs/27-2/jfx-static-libs-27-2.jar"
curl.exe -fsSL --retry 5 -o "$w/fx-feature.jar" "$central/us/hebi/graalvm/jfx-static-feature/1.1.1/jfx-static-feature-1.1.1.jar"
$fx = (Get-ChildItem $w -Filter 'fx-*.jar').FullName -join ';'
# this branch's own classes and files over those of the release (they come first on the class path); what is generated or unchanged comes from its jar
$own = 'wire', 'core', 'daemon', 'connector-cobalt', 'ui' | Where-Object { Test-Path "$_/src/main/java" }
$src = $own | ForEach-Object { Get-ChildItem "$_/src/main/java" -Recurse -Filter *.java } | Where-Object { $_.Name -notin 'module-info.java', 'RuntimeIcons.java' } | ForEach-Object { '"' + $_.FullName.Replace('\', '/') + '"' }
[IO.File]::WriteAllLines("$w/sources.txt", [string[]]$src)
javac -proc:none -nowarn -encoding UTF-8 -d "$w/classes" -cp "$w/app.jar;$fx" "@$w/sources.txt" ci/native/RuntimeIcons.java
foreach ($m in $own) { if (Test-Path "$m/src/main/resources") { Copy-Item "$m/src/main/resources/*" "$w/classes" -Recurse -Force } }
javac -proc:none -nowarn -d "$w/classes" -cp "$w/classes;$w/app.jar;$fx" ci/native/StartAtStandIn.java ci/native/StartNative.java ci/native/AudioCheck.java connector-cobalt/src/test/java/chatsgate/whatsappfx/cobalt/MainAtStandIn.java
native-image "-O$Optimization" --exact-reachability-metadata -R:MissingRegistrationReportingMode=Warn -H:+UnlockExperimentalVMOptions -H:+ReportExceptionStackTraces -march=compatibility `
    --enable-native-access=ALL-UNNAMED --enable-url-protocols=http,https -H:+AddAllCharsets -R:MaxHeapSize=384m `
    "-H:ConfigurationFileDirectories=ci/native/metadata/arcadedb,ci/native/metadata/app,ci/native/metadata/more,ci/native/metadata/calls,ci/native/metadata/files" `
    -cp "$w/classes;$fx;$w/app.jar" -o "$w/out/wfxnative" chatsgate.whatsappfx.core.StartNative
Get-ChildItem "$w/out"
