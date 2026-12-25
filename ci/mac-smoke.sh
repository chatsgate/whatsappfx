#!/bin/bash
# Mac smoke test, run by .github/workflows/mac.yml on an Apple-silicon runner after ci/mac-build.sh. It installs the built programs over
# a copy of what the earlier Mac preview installed, starts the installed app on a scratch data home with the test approval hook (App.testApprove: only
# with a scratch WHATSAPPFX_HOME and WHATSAPPFX_TEST_APPROVE=1), looks at it with the installed `whatsappcli` through the real caller
# check, updates both, installs again over the running app, and takes screenshots. It writes into the runner's HOME: never run it on a
# person's Mac. Every check prints "ok" or "FAIL"; the script ends non-zero if any failed. Output goes to ci-out/.
set +e
[ -n "$CI" ] || { echo "CI only: this writes into your home folder"; exit 2; }
OUT="$PWD/ci-out"; mkdir -p "$OUT"
export WA_SERVED="$PWD/ci-served"
SHIM="${RUNNER_TEMP:-/tmp}/shim"; mkdir -p "$SHIM"; cp ci/fake-curl.sh "$SHIM/curl"; chmod +x "$SHIM/curl"; export PATH="$SHIM:$PATH"
export WHATSAPPFX_HOME="${RUNNER_TEMP:-/tmp}/wa-smoke-home"
rm -rf "$WHATSAPPFX_HOME"; mkdir -p "$WHATSAPPFX_HOME"
echo '[{"id":"default","title":"Personal","colour":"#21c063"},{"id":"work","title":"Work","colour":"#58a6ff"}]' > "$WHATSAPPFX_HOME/accounts.json"
export WHATSAPPFX_TEST_APPROVE=1
# the runner is a VM whose paravirtual GPU lacks a Metal call JavaFX uses (NSInvalidArgumentException newArgumentEncoderWithLayout): software rendering
export JAVA_TOOL_OPTIONS=-Dprism.order=sw
FAILS=0
check() { if [ "$2" = "0" ]; then echo "ok    $1"; else echo "FAIL  $1"; FAILS=$((FAILS+1)); fi; }
shot() { screencapture -x "$OUT/$1.png" 2>>"$OUT/screencapture.err"; [ -s "$OUT/$1.png" ]; check "screenshot $1" $?; }
sha() { shasum -a 256 "$1" | cut -d' ' -f1; }
BIN="$HOME/.local/bin"; APPDIR="$HOME/Applications/WhatsappFx.app"; INSIDE="$APPDIR/Contents/MacOS/whatsappfx"
PL="$HOME/Library/LaunchAgents/io.github.chatsgate.whatsappfx.plist"
CLI() { "$BIN/whatsappcli" "$@"; }
answers() { for i in $(seq 1 60); do CLI accounts > "$OUT/accounts.json" 2>>"$OUT/cli.err" && return 0; sleep 1; done; return 1; }
gone() { for i in $(seq 1 60); do pgrep -x whatsappfx >/dev/null || return 0; sleep 1; done; return 1; }

sw_vers > "$OUT/system.txt"

# what the earlier Mac preview left on a person's Mac, with start at logon on in its jar form
mkdir -p "$HOME/.local/share/whatsappfx" "$BIN" "$HOME/chatsgate/whatsappfx" "$(dirname "$PL")"
echo old > "$HOME/.local/share/whatsappfx/whatsappfx.jar"; echo old > "$HOME/.local/share/whatsappfx/whatsappcli.jar"
for n in whatsappfx whatsappcli; do printf '#!/bin/sh\nexec java -jar "$HOME/.local/share/whatsappfx/%s.jar" "$@"\n' $n > "$BIN/$n"; chmod +x "$BIN/$n"; done
echo "the person's data" > "$HOME/chatsgate/whatsappfx/keep.txt"
echo "<plist><string>$HOME/.local/share/whatsappfx/whatsappfx.jar</string></plist>" > "$PL"

# install, as the one line in the release notes does it
DL="${RUNNER_TEMP:-/tmp}/dl"; mkdir -p "$DL"
cp "$WA_SERVED/v9.9.1/whatsappfx-macos-arm64" "$DL/whatsappfx"; chmod +x "$DL/whatsappfx"
"$DL/whatsappfx" install > "$OUT/install-app.txt" 2>&1; check "whatsappfx install" $?
cat "$OUT/install-app.txt"
[ -x "$INSIDE" ]; check "WhatsappFx.app is in ~/Applications" $?
[ "$(readlink "$BIN/whatsappfx")" = "$INSIDE" ]; check "~/.local/bin/whatsappfx links into the app" $?
[ ! -L "$BIN/whatsappcli" ] && file "$BIN/whatsappcli" | grep -q Mach-O; check "install put whatsappcli in ~/.local/bin" $?
[ ! -e "$HOME/.local/share/whatsappfx" ]; check "the old jars are gone" $?
[ "$(cat "$HOME/chatsgate/whatsappfx/keep.txt")" = "the person's data" ]; check "the data folder is untouched" $?
grep -q "$INSIDE" "$PL" && plutil -lint "$PL" >/dev/null; check "the existing start-at-logon agent now starts the new program" $?
plutil -p "$APPDIR/Contents/Info.plist" > "$OUT/info.plist.txt"; grep -q NSMicrophoneUsageDescription "$OUT/info.plist.txt"; check "the app says why it wants the microphone" $?
plutil -lint "$APPDIR/Contents/Info.plist" >/dev/null; check "Info.plist is valid" $?
grep -q '"CFBundleIdentifier" => "io.github.chatsgate.whatsappfx"' "$OUT/info.plist.txt"; check "bundle id io.github.chatsgate.whatsappfx" $?
grep -q '"CFBundleName" => "WhatsappFx"' "$OUT/info.plist.txt"; check "bundle name WhatsappFx" $?
grep -q LSUIElement "$OUT/info.plist.txt"; [ $? -ne 0 ]; check "a regular app with a Dock icon (no LSUIElement)" $?
ls "$APPDIR/Contents/Resources/" | grep -q icns; check "the app has its own .icns icon" $?
[ ! -e "$HOME/Applications/whatsappcli.app" ]; check "no app is made for the command line" $?
# both fail on jr 1.6.0 and earlier (jarrunner PRP 0023)
signed() {
  codesign --verify --strict "$APPDIR" 2>>"$OUT/codesign.txt"; check "$1: the app bundle verifies" $?
  codesign --verify --strict "$BIN/whatsappcli" 2>>"$OUT/codesign.txt"; check "$1: whatsappcli has a valid signature" $?
  codesign -dv "$APPDIR" >>"$OUT/codesign.txt" 2>&1
}
signed "after install"
rm -f "$PL"

# the installed app and command line
"$BIN/whatsappfx" --background > "$OUT/app.out" 2>&1 &
answers; grep -q '"account":"work"' "$OUT/accounts.json"; check "the installed app starts and answers the installed whatsappcli (two numbers)" $?
pgrep -x whatsappfx >/dev/null; check "the app's process is named whatsappfx, not java" $?
dock() {
  lsappinfo list > "$OUT/lsappinfo-$1.txt" 2>&1
  grep -q '"WhatsappFx" ASN' "$OUT/lsappinfo-$1.txt"; $2 "$1: the running app is registered as WhatsappFx" $?
  grep -q '"java" ASN' "$OUT/lsappinfo-$1.txt"; [ $? -ne 0 ]; check "$1: nothing registered as java" $?
}
dock from-command check
# the command line must never become an app: look while it runs, several times
SEEN=0; for i in 1 2 3 4 5; do CLI --account work chats >/dev/null 2>&1 & C=$!; while kill -0 $C 2>/dev/null; do lsappinfo list | grep -q whatsappcli && SEEN=1; sleep 0.1; done; done
[ $SEEN = 0 ]; check "whatsappcli makes no Dock tile" $?
shot 01-started
cp "$WHATSAPPFX_HOME/wa.log" "$OUT/wa-after-start.log" 2>/dev/null
if grep -q "tray unavailable\|no system tray" "$WHATSAPPFX_HOME/wa.log"; then echo "info  TRAY: ABSENT or failed: $(grep -h 'tray' "$WHATSAPPFX_HOME/wa.log" | head -2)"; else echo "info  TRAY: no complaint in the log (the menu-bar icon itself is in the screenshots)"; fi
grep -q "Dock integration not set up" "$WHATSAPPFX_HOME/wa.log"; [ $? -ne 0 ]; check "Dock integration set up without a warning" $?
grep -q "TEST MODE" "$WHATSAPPFX_HOME/wa.log"; check "test approval hook active (scratch home)" $?
[ ! -e "$WHATSAPPFX_HOME/bin/wa-connector" ]; check "no connector of its own beside the app" $?
CLI --account work status > "$OUT/status-connector.txt" 2>&1; grep -q '"connectorAlive":true' "$OUT/status-connector.txt"; check "the connector runs inside the app" $?

# the real caller check (TcpPeer on macOS): status and a read go through the gate, the answer names the right number
CLI --account default status > "$OUT/status-default.json" 2>>"$OUT/cli.err"; grep -q '"account":"default"' "$OUT/status-default.json"; check "status through the caller check: default" $?
CLI --account work status > "$OUT/status-work.json" 2>>"$OUT/cli.err"; grep -q '"account":"work"' "$OUT/status-work.json"; check "status through the caller check: work" $?
CLI chats > "$OUT/chats-noflag.txt" 2>&1; grep -q "has 2 numbers" "$OUT/chats-noflag.txt"; check "no --account with two numbers is refused and lists them" $?
CLI --account work chats > "$OUT/chats-work.txt" 2>&1; ! grep -qi "cannot tell which program" "$OUT/chats-work.txt"; check "the caller was identified (no 'cannot tell which program')" $?
cat "$WHATSAPPFX_HOME/run/access.log" > "$OUT/access.log" 2>/dev/null; grep -q "number" "$OUT/access.log"; check "access.log names the number on each line" $?
grep -q "whatsappcli" "$OUT/access.log"; check "access.log names whatsappcli as the program" $?

# windows
CLI show --all > /dev/null 2>&1; sleep 4; shot 02-chats-windows

# a second launch from the terminal hands over to the running app (PRP 0022): it must end at once and the app must have been asked to show
N0=$(grep -c "show asked" "$WHATSAPPFX_HOME/wa.log")
# macOS has no GNU timeout (it gave exit 127 and the launch never ran): perl's alarm limits it to 20 s
perl -e 'alarm shift; exec @ARGV' 20 "$BIN/whatsappfx" > "$OUT/second-launch.txt" 2>&1; check "a second launch ends by itself (exit $?)" $?
sleep 2; N1=$(grep -c "show asked" "$WHATSAPPFX_HOME/wa.log"); [ "$N1" -gt "$N0" ]; check "the running app was asked to show (wa.log)" $?
pgrep -x whatsappfx | wc -l | grep -q '^ *1$'; check "still one whatsappfx process after the second launch" $?
shot 02b-after-second-launch
# the Dock click: macOS sends the running app a 'reopen' event, which osascript can send too
N0=$(grep -c "Dock: " "$WHATSAPPFX_HOME/wa.log")
osascript -e 'tell application "WhatsappFx" to reopen' > "$OUT/reopen.txt" 2>&1; cat "$OUT/reopen.txt"
# a Dock click on an app in the background makes it active: another app to the front first, then WhatsappFx, as a click would
osascript -e 'tell application "Finder" to activate' > /dev/null 2>&1; sleep 1
osascript -e 'tell application "WhatsappFx" to activate' >> "$OUT/reopen.txt" 2>&1
sleep 3; N1=$(grep -c "Dock: " "$WHATSAPPFX_HOME/wa.log"); [ "$N1" -gt "$N0" ]; check "the app saw the Dock click (became active; wa.log: Dock: ...)" $?
grep "Dock: " "$WHATSAPPFX_HOME/wa.log" | tail -3
shot 02c-after-reopen
CLI --account work show --window settings > /dev/null 2>&1; sleep 3; shot 03-settings
sleep 22; shot 04-link-windows
CLI notify-test > /dev/null 2>&1; sleep 3; shot 05-notification-card

CLI show > "$OUT/show-chooser.json" 2>&1; sleep 2; shot 05b-which-number-chooser
CLI --account work account-set --colour red > "$OUT/recolour.json" 2>&1; grep -q "e5534b" "$OUT/recolour.json"; check "recolour a number" $?

# start at logon, switched on from the app
CLI --account default autostart --set on > "$OUT/autostart.json" 2>&1
grep -q "$INSIDE" "$PL" && plutil -lint "$PL" > "$OUT/plutil.txt" 2>&1; check "start at logon writes an agent for the installed program" $?
cp "$PL" "$OUT/launchagent.plist" 2>/dev/null
CLI --account default autostart --set off > /dev/null 2>&1

# update, with the app running
"$BIN/whatsappfx" update > "$OUT/update.txt" 2>&1; cat "$OUT/update.txt"
grep -q "Updated to 9.9.2" "$OUT/update.txt"; check "whatsappfx update" $?
# jr signs the copy inside the app, so its bytes are not the released ones: ask it its version
"$INSIDE" -Xjr:update-check -Xjr:batch 2>/dev/null | grep -q '"version":"9.9.2"'; check "the program in the app is 9.9.2" $?
[ "$(sha "$BIN/whatsappcli")" = "$(sha "$WA_SERVED/v9.9.2/whatsappcli-macos-arm64")" ]; check "whatsappcli was updated with it" $?
CLI update > "$OUT/update-cli.txt" 2>&1; grep -q "Up to date: 9.9.2" "$OUT/update-cli.txt"; check "whatsappcli update says up to date" $?

signed "after update"

# install over a running app while the earlier preview's script is there: it asks the app to quit first (approved by the test hook)
mkdir -p "$HOME/.local/share/whatsappfx"; echo old > "$HOME/.local/share/whatsappfx/whatsappfx.jar"
rm -f "$BIN/whatsappfx"; printf '#!/bin/sh\nexec java -jar "$HOME/.local/share/whatsappfx/whatsappfx.jar" "$@"\n' > "$BIN/whatsappfx"
"$INSIDE" install > "$OUT/reinstall.txt" 2>&1; check "install over a running app" $?
cat "$OUT/reinstall.txt"; gone; check "the running app had quit" $?

# as Finder and Launchpad start it
open --env "WHATSAPPFX_HOME=$WHATSAPPFX_HOME" --env WHATSAPPFX_TEST_APPROVE=1 --env "JAVA_TOOL_OPTIONS=$JAVA_TOOL_OPTIONS" --env "PATH=$PATH" --env "WA_SERVED=$WA_SERVED" "$APPDIR" --args --background
check "open the app bundle" $?
answers; check "the app opened as a bundle answers" $?
grep -q '9\.9\.2' "$WHATSAPPFX_HOME/run/daemon.json" "$WHATSAPPFX_HOME/daemon.json" 2>/dev/null; check "it is 9.9.2" $?
dock from-bundle check
signed "after reinstall"
sleep 3; shot 06-opened-from-bundle

# a phone's backup into an archive, from where Google Drive puts a shared drive on a Mac (made-up backup, ci/mac-build.sh)
BK="$HOME/Library/CloudStorage/GoogleDrive-someone@example.com/Shared drives/Test drive/Old phone"
mkdir -p "$BK"; cp -R ci-fixture/. "$BK/"
CLI account-add --archive --title "Old phone" --number 15550100009 > "$OUT/archive-add.json" 2>&1; check "add an archive number" $?
CLI --account "Old phone" import-backup "$BK" --media link --wait > "$OUT/import.txt" 2>&1; check "import a backup, media linked" $?
CLI --account "Old phone" search "maps" > "$OUT/import-search.txt" 2>&1; grep -q "Who brings maps" "$OUT/import-search.txt"; check "an imported message is found" $?
CLI --account "Old phone" chats --contains "follow up" > "$OUT/import-labels.txt" 2>&1; grep -q "15550100001" "$OUT/import-labels.txt"; check "a chat is found by its label" $?
CLI --account "Old phone" media --state done > "$OUT/import-media.txt" 2>&1; grep -q "CloudStorage" "$OUT/import-media.txt"; check "a linked attachment points into the shared drive" $?
CLI --account "Old phone" show > /dev/null 2>&1; sleep 4; shot 07-archive

# Cmd+Q: the same Apple event as the menu's Quit; JavaFX's own handler only closed the windows and left the app running (PRP 002A)
osascript -e 'tell application "WhatsappFx" to quit' > "$OUT/cmdq.txt" 2>&1; cat "$OUT/cmdq.txt"
gone; check "Cmd+Q (an AppleScript quit) stops the app" $?
grep -q "Dock: Cmd+Q / Quit asked (Glass)" "$WHATSAPPFX_HOME/wa.log"; check "the quit came through Glass (wa.log: Dock: Cmd+Q / Quit asked)" $?
grep "Dock: Cmd+Q\|quit requested\|shutdown" "$WHATSAPPFX_HOME/wa.log" | tail -4
pkill -x whatsappfx 2>/dev/null; gone
open --env "WHATSAPPFX_HOME=$WHATSAPPFX_HOME" --env WHATSAPPFX_TEST_APPROVE=1 --env "JAVA_TOOL_OPTIONS=$JAVA_TOOL_OPTIONS" --env "PATH=$PATH" --env "WA_SERVED=$WA_SERVED" "$APPDIR" --args --background
answers; check "the app started again after Cmd+Q" $?

cp "$WHATSAPPFX_HOME/wa.log" "$OUT/wa-final.log" 2>/dev/null
T0=$(date +%s); CLI quit > /dev/null 2>&1; gone; check "quit stops the app" $?
T1=$(date +%s); [ $((T1-T0)) -le 8 ]; check "quit took $((T1-T0)) s (8 at most; the old watchdog needed 10)" $?
grep -q "did not finish in 10s" "$WHATSAPPFX_HOME/wa.log"; [ $? -ne 0 ]; check "the quit watchdog did not have to halt it" $?

"$BIN/whatsappfx" uninstall > "$OUT/uninstall.txt" 2>&1; check "whatsappfx uninstall" $?
cat "$OUT/uninstall.txt"
[ ! -e "$APPDIR" ] && [ ! -e "$BIN/whatsappfx" ] && [ ! -L "$BIN/whatsappfx" ] && [ ! -e "$BIN/whatsappcli" ] && [ ! -e "$PL" ]; check "uninstall leaves no app, command or agent" $?
[ -f "$HOME/chatsgate/whatsappfx/keep.txt" ]; check "uninstall keeps the data folder" $?
echo "---- $FAILS check(s) failed"
exit $FAILS
