# Build whatsappfx and whatsappcli, Windows exes and Apple silicon binaries (jr launchers, one release, one build) and, only when asked, publish them as a GitHub release and write their update files.
# Run from this folder:
#
#     .\release.ps1 -Version 0.3.0                    build and checksum only; nothing leaves this machine
#     .\release.ps1 -Version 0.3.0 -Publish           also publish the GitHub release and write the update files
#     .\release.ps1 -Version 0.3.0 -Publish -NotesFile notes.md    the release page says what notes.md says
#
# -Version X.Y.Z is a stable release, published as GitHub's latest; X.Y.Z-label (0.4.0-beta.1) is a pre-release on the beta
# channel, which the stable channel, followed by every installed X.Y.Z, never sees. An exe on the beta channel is offered a
# stable release as soon as it is newer than its beta (jr's update check, since jr 1.4.0), and is on the stable channel after it.
#
# The build is made from a copy of HEAD (git archive) in a temporary folder, so it matches a public commit and never
# touches target\ here: a running app reads its jar from there. Nothing is installed anywhere (no -Djr.installDir).
# What speaks WhatsApp is our fork of Cobalt, built first from the commit in connector-cobalt\cobalt.commit (ci/build-cobalt.sh; once
# per commit) and shaded into whatsappfx's jar like any other library.
#
# The release is v<Version> in github.com/chatsgate/whatsappfx with: whatsappfx.exe, whatsappfx-<sha8>.jar,
# whatsappcli.exe, whatsappcli-<sha8>.jar, for Apple silicon whatsappfx-macos-arm64, whatsappcli-macos-arm64 and a
# <name>-mac-aarch64-<sha8>.jar each, version.txt, SHA256SUMS. The update files whatsappfx.json and whatsappcli.json
# are written into update\ of THIS working copy only after the release exists and every asset url answers; the script
# never commits or pushes them: test the update path first, then commit and push (the exes read them from main).
# -Also <file>,<file> adds more files to the release and to SHA256SUMS; 0.4.0 has session-bridge.exe and session-bridge-macos-arm64 (the
# fork's tools/session-bridge, CGO_ENABLED=0 go build -trimpath), for going back to 0.3.16.
# $env:GH names the GitHub CLI to use (default: gh).

param([Parameter(Mandatory)][string]$Version, [switch]$Publish, [string]$NotesFile, [string[]]$Also = @())
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot

$gh = if ($env:GH) { $env:GH } else { 'gh' }
$repo = 'chatsgate/whatsappfx'
$tag = "v$Version"
$pre = $Version -match '-'
$names = @('whatsappfx', 'whatsappcli')
$site = Join-Path $PSScriptRoot 'update'

# Only lines shaped like git's own output are trusted: a git wrapper may print a banner.
function Sha([string]$ref) { @(git rev-parse $ref) | Where-Object { $_ -match '^[0-9a-f]{40}$' } | Select-Object -Last 1 }

if ($Publish) {
    $dirty = @(git status --porcelain) | Where-Object { $_ -match '^[ MADRCU?!]{2} ' }
    if ($dirty) { throw "the working tree is not clean - commit first, so the release matches a public commit:`n$($dirty -join "`n")" }
    git fetch -q origin
    if ((Sha HEAD) -ne (Sha '@{u}')) { throw 'HEAD is not pushed - push first' }
    # A copy of a release the update files do not list cannot tell what is newer: a beta left out was taken down to an older stable.
    $listed = (Get-Content (Join-Path $site 'whatsappfx.json') -Raw | ConvertFrom-Json).releases.version
    # gh prints an ACCOUNT notice on stderr, which Windows PowerShell 5.1 turns into an error under 'Stop'
    $ErrorActionPreference = 'Continue'
    $recent = (& $gh release list -R $repo -L 5 --json tagName) -join "" | ConvertFrom-Json
    $listExit = $LASTEXITCODE
    $ErrorActionPreference = 'Stop'
    if ($listExit -ne 0) { throw 'the published releases could not be read' }
    $missing = @($recent.tagName | ForEach-Object { $_ -replace '^v', '' } | Where-Object { $_ -ne $Version -and $_ -notin $listed })
    if ($missing) { throw "published but not in update/whatsappfx.json: $($missing -join ', ') - add them, commit and push" }
}

$work = Join-Path ([IO.Path]::GetTempPath()) "whatsappfx-release-$Version-$PID"
if (Test-Path $work) { Remove-Item -Recurse -Force $work }
New-Item -ItemType Directory -Path $work | Out-Null
$tar = Join-Path $work 'src.tar'
# A dry run may build uncommitted changes to tracked files (git stash create makes a commit object for them
# without touching the tree); a publish is refused above unless the tree is clean, so it builds HEAD exactly.
$ref = 'HEAD'
if (-not $Publish) {
    # git prints a line-ending warning on stderr, which Windows PowerShell 5.1 turns into an error under 'Stop'
    $ErrorActionPreference = 'Continue'
    $wip = Sha (@(git stash create) | Where-Object { $_ -match '^[0-9a-f]{40}$' } | Select-Object -Last 1)
    $ErrorActionPreference = 'Stop'
    if ($wip) { $ref = $wip; Write-Host 'dry run: building the uncommitted working tree' }
}
$ErrorActionPreference = 'Continue'
git archive --format=tar -o $tar $ref
$archiveExit = $LASTEXITCODE
$ErrorActionPreference = 'Stop'
if ($archiveExit -ne 0) { throw 'git archive failed' }
$src = Join-Path $work 'src'
New-Item -ItemType Directory -Path $src | Out-Null
tar -xf $tar -C $src
if ($LASTEXITCODE -ne 0) { throw 'tar failed' }

Write-Host "building $tag from $(Sha HEAD)"

# 0. Cobalt, from the commit this source names. Git's own bash: the one of Windows (WSL) has another home folder.
# git says where it is installed; where git.exe was found depends on who started this script
$bash = Join-Path (git --exec-path) '..\..\..\bin\bash.exe'
if (-not (Test-Path $bash)) { throw "no Git bash at $bash" }
$ErrorActionPreference = 'Continue'
& $bash -l (Join-Path $src 'ci/build-cobalt.sh').Replace('\', '/')
$cobaltExit = $LASTEXITCODE
$ErrorActionPreference = 'Stop'
if ($cobaltExit -ne 0) { throw 'the build of Cobalt failed' }

# -Djrexe.version names the exe's own version (and the jars' Implementation-Version); -Djrexe.channel keeps a beta off
# the stable channel; -Djr.updateMergeFrom keeps the releases and channels already in the update file.
$mvnArgs = @('-B', '-q', '-DskipTests', '-Djrexe', '-Djr.source=url', "-Djrexe.version=$Version", '-Dwa.build.kind=release')
if ($pre) { $mvnArgs += '-Djrexe.channel=beta' }
function Build([string[]]$more) {
    Push-Location $src
    try {
        # The network here drops connections mid-download often enough that one retry is not enough.
        for ($i = 1; $i -le 4; $i++) {
            & mvn @mvnArgs @more clean package
            if ($LASTEXITCODE -eq 0) { return }
            Write-Host "build attempt $i failed, retrying"
        }
        throw "mvn $more failed"
    } finally { Pop-Location }
}
$all = Join-Path $work 'release'
New-Item -ItemType Directory -Path $all | Out-Null
# One run per exe, because -Djr.updateMergeFrom is one file and each exe has its own update file.
foreach ($m in @(@('whatsappfx', 'ui'), @('whatsappcli', 'cli'))) {
    $u = Join-Path $site "$($m[0]).json"
    $merge = @(if (Test-Path $u) { "-Djr.updateMergeFrom=$((Resolve-Path $u).Path)" })
    Build ($merge + @('-pl', $m[1], '-am'))
    Copy-Item (Join-Path $src "$($m[1])\target\jr\release\*") $all -Force
    # The same release for Apple silicon: its own jar and the macOS binary that runs it, added to the update file of the run above.
    Build @("-Djr.updateMergeFrom=$(Join-Path $all "$($m[0]).update.json")", '-Pmac-aarch64', '-pl', $m[1], '-am')
    Copy-Item (Join-Path $src "$($m[1])\target\jr\release\*") $all -Force
}
$out = $all
foreach ($a in $Also) { Copy-Item (Resolve-Path $a).Path $all }
# SHA256SUMS over everything gathered (each run wrote one for its own files only); the update files are not assets.
$updates = $names | ForEach-Object { "$_.update.json" }
$sums = Get-ChildItem $out -File | Where-Object { $_.Name -ne 'SHA256SUMS' -and $_.Name -notin $updates } | Sort-Object Name |
    ForEach-Object { "$((Get-FileHash $_.FullName -Algorithm SHA256).Hash.ToLower())  $($_.Name)" }
[IO.File]::WriteAllText((Join-Path $out 'SHA256SUMS'), (($sums -join "`n") + "`n"))
foreach ($f in @('whatsappfx.exe', 'whatsappcli.exe', 'whatsappfx-macos-arm64', 'whatsappcli-macos-arm64', 'version.txt', 'SHA256SUMS') + $updates) {
    if (-not (Test-Path (Join-Path $out $f))) { throw "the release folder has no $f - see the jr:exe output above" }
}
foreach ($n in $names) {
    if (@(Get-ChildItem $out -Filter "$n-????????.jar").Count -ne 1) { throw "expected exactly one $n jar" }
    if (@(Get-ChildItem $out -Filter "$n-mac-aarch64-????????.jar").Count -ne 1) { throw "expected exactly one $n Mac jar" }
    $listed = (Get-Content (Join-Path $out "$n.update.json") -Raw | ConvertFrom-Json).releases | Where-Object version -eq $Version
    foreach ($platform in 'windows-x86_64', 'macos-arm64') {
        if (-not $listed.exe.$platform) { throw "$n.update.json has no $platform entry for $Version" }
    }
}
# each app jar must carry Cobalt and its platform's JavaFX natives, not the other's, and nothing of the connector in Go
Add-Type -AssemblyName System.IO.Compression.FileSystem
foreach ($j in @(@('whatsappfx-????????.jar', 'com/github/auties00/cobalt/client/linked/LiveLinkedWhatsAppClient.class', 'glass.dll', '^libglass\.dylib$'),
                 @('whatsappfx-mac-aarch64-????????.jar', 'com/github/auties00/cobalt/client/linked/LiveLinkedWhatsAppClient.class', 'libglass.dylib', '^glass\.dll$'))) {
    $zip = [IO.Compression.ZipFile]::OpenRead((Get-ChildItem $out -Filter $j[0]).FullName)
    try {
        $in = @($zip.Entries | ForEach-Object FullName)
        foreach ($need in $j[1], $j[2]) { if ($in -cnotcontains $need) { throw "$($j[0]) does not carry $need" } }
        $other = @($in | Where-Object { $_ -match $j[3] -or $_ -like 'connector/*' })
        if ($other) { throw "$($j[0]) carries files that do not belong there: $($other -join ', ')" }
    } finally { $zip.Dispose() }
}
Get-ChildItem $out | ForEach-Object { Write-Host ('  {0,-34} {1,7:N1} MB' -f $_.Name, ($_.Length / 1MB)) }
if (-not $Publish) { Write-Host "dry run - nothing published. Assets are in $out"; return }

$assets = (Get-ChildItem $out -File | Where-Object { $_.Name -notin $updates }).FullName
$base = "https://github.com/$repo/releases/download/$tag"
$notes = "WhatsappFx $Version, for Windows and for Macs with Apple silicon. Download the one program and run it with ``install``: it installs itself and the command line (whatsappcli) for you, with no administrator rights, and fetches its jar from this release, checked by sha256 (and a Java 25 if there is none)." +
         "`n`nWindows, in PowerShell:" +
         "`n`n    curl.exe -fLo whatsappfx.exe $base/whatsappfx.exe" +
         "`n    .\whatsappfx.exe install" +
         "`n`nMac (Apple silicon), in Terminal; the same line also replaces the earlier preview:" +
         "`n`n    curl -fLo /tmp/whatsappfx $base/whatsappfx-macos-arm64 && chmod +x /tmp/whatsappfx && /tmp/whatsappfx install" +
         "`n`nUpdate later with ``whatsappfx update`` or Settings, About, F5. whatsappcli only works while WhatsappFx is running. On a Mac it is still a preview, signed ad hoc and not notarised: fetch it with curl, not a browser."
if ($pre) { $notes += "`n`nThis is a pre-release: installed copies of other versions on the stable channel are not offered it." }
# A private repository answers an anonymous GET of its release assets and of raw.githubusercontent.com with 404: the assets
# are checked with a signed-in download then, and the notes say that the exe cannot fetch its jar or its updates by itself.
$ErrorActionPreference = 'Continue'
$isPrivate = (@(& $gh api "repos/$repo" --jq '.private') | Where-Object { $_ -match '^(true|false)$' } | Select-Object -Last 1) -eq 'true'
$ErrorActionPreference = 'Stop'
if ($isPrivate) {
    $notes += "`n`nThis repository is private: the curl lines above answer 404. Someone with access downloads with ``gh release download $tag --repo $repo``; the exe's own first-run download of its jar and its update check read the same private addresses without signing in, so they fail too."
}
# Notes written for this release (what is new, what to know, the install lines) replace the generated ones.
if ($NotesFile) { $notes = [IO.File]::ReadAllText((Resolve-Path $NotesFile).Path).TrimEnd() }
$notesFile = Join-Path $work 'release-notes.md'
[IO.File]::WriteAllText($notesFile, $notes + "`n")
# A stable release is said to be the latest outright, so releases/latest/download/... (the README's install lines) points at it.
# @(...) round the whole if: PowerShell hands a one-element array out of an if as a plain string, and splatting a string
# passes it one character at a time (gh then took "-" for an asset: "no matches found for `-`").
$latest = @(if ($pre) { '--prerelease'; '--latest=false' } else { '--latest=true' })
# gh prints an ACCOUNT notice on stderr, which Windows PowerShell 5.1 turns into an error under 'Stop'
$ErrorActionPreference = 'Continue'
& $gh release create $tag $assets --repo $repo --target (Sha HEAD) --title "WhatsappFx $Version" --notes-file $notesFile @latest
$ghExit = $LASTEXITCODE
$ErrorActionPreference = 'Stop'
if ($ghExit -ne 0) { throw 'gh release create failed' }
Write-Host "published $tag"

# GET every asset url BEFORE the update file goes anywhere: GitHub has served an asset with HTTP 500 on its
# public url while the API had it (cfucli 0.5.1).
foreach ($a in $assets) {
    $n = Split-Path $a -Leaf
    $tmp = Join-Path $work "check-$n"
    if ($isPrivate) {
        $ErrorActionPreference = 'Continue'
        & $gh release download $tag --repo $repo --pattern $n --output $tmp --clobber
        $getExit = $LASTEXITCODE
        $ErrorActionPreference = 'Stop'
    } else {
        & curl.exe -fsSL -o $tmp "$base/$n"
        $getExit = $LASTEXITCODE
    }
    if ($getExit -ne 0) { throw "GET $base/$n failed - do not publish the update files" }
    if ((Get-Item $tmp).Length -ne (Get-Item $a).Length) { throw "$n differs in size from what was uploaded" }
    if ((Get-FileHash $tmp -Algorithm SHA256).Hash -ne (Get-FileHash $a -Algorithm SHA256).Hash) { throw "$n differs in content from what was uploaded" }
    Remove-Item $tmp
}
Write-Host 'every asset url answers, with the bytes that were uploaded'
if ($isPrivate) { Write-Host 'PRIVATE repository: checked with a signed-in download. Installed exes cannot fetch this release or its update files without access.' }

New-Item -ItemType Directory -Force -Path $site | Out-Null
foreach ($n in $names) { Copy-Item (Join-Path $out "$n.update.json") (Join-Path $site "$n.json") -Force }
Write-Host "update files written to $site - test the update path, then commit and push them (the exes read them from main) to offer $Version to -Xjr:update"
