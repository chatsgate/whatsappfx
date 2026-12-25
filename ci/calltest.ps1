<#
A live voice call between two numbers linked in the running WhatsappFx, with no one at the PC: one number calls the other, the
other answers, both "microphones" play a WAV, the caller mutes for a while, the callee hangs up. Then what each side recorded is
transcribed with the app's own speech engine and checked for the other side's words.

Needs the app running with calls = "live" and the WAV ports set, for example (started from this shell):
  $env:WHATSAPPFX_CALL_MIC_WAV     = "$env:USERPROFILE\whatsappfx-calltest\mic-{account}.wav"
  $env:WHATSAPPFX_CALL_SPEAKER_WAV = "$env:USERPROFILE\whatsappfx-calltest\spk-{account}-{callid}.wav"
  $env:WHATSAPPFX_CALL_MEDIA_FOLDER = "$env:USERPROFILE\whatsappfx-calltest\media"   (the test call's recordings stay out of the attachments folder)
  whatsappfx.exe --background --wallet-open=4      (and --quiet-test: no sound, no card, no window, no transcript)
and, in the same folder, mic-<account>.wav and mic-<account>.txt (its sentence) for both numbers: -MakeSpeech writes them with
Windows' own speech voices, a different sentence for each.

  .\ci\calltest.ps1 -Caller <account> -Callee <account> [-Seconds 30] [-MuteAt 10] [-MuteFor 8] [-MuteSide caller|callee] [-HangupSide caller|callee] [-MakeSpeech]

Every call is real WhatsApp traffic: run it rarely, between your own numbers only. The script places and answers only with
--own-only, so the app itself refuses (sending nothing) a call whose other side is not a number linked in it; the app also uses
the WAV ports and the test media folder only for such calls. Restart the app without these variables afterwards.
#>
param(
    [Parameter(Mandatory)] [string] $Caller,
    [Parameter(Mandatory)] [string] $Callee,
    [int] $Seconds = 30,
    [int] $MuteAt = 10,
    [int] $MuteFor = 8,
    [ValidateSet('caller', 'callee')] [string] $MuteSide = 'caller',
    [ValidateSet('caller', 'callee')] [string] $HangupSide = 'callee',
    [string] $WorkDir = "$env:USERPROFILE\whatsappfx-calltest",
    [string] $AppHome = "$env:USERPROFILE\chatsgate\whatsappfx",
    [string] $Jar = '',
    [switch] $MakeSpeech
)
$ErrorActionPreference = 'Stop'
if (-not $Jar) { $Jar = Join-Path $PSScriptRoot '..\ui\target\whatsappfx.jar' } # Windows PowerShell has no $PSScriptRoot in param defaults
$log = Join-Path $AppHome 'wa.log'
$results = [ordered]@{}

function Wacli([string] $account, [string[]] $verb) {
    $ErrorActionPreference = 'Continue' # a refused verb writes to stderr, which Windows PowerShell would turn into a terminating error
    $out = & whatsappcli.exe --account $account --json @verb 2>&1 | Out-String
    try { return ($out | ConvertFrom-Json) } catch { return [pscustomobject]@{ ok = $false; error = $out.Trim() } }
}
function Status([string] $account) {
    $s = Wacli $account @('status')
    if (-not $s.loggedIn -or -not $s.connectorAlive) { throw "$account is not linked and online: $($s | ConvertTo-Json -Compress)" }
    if ($s.calls -ne 'live') { throw "$account cannot carry calls: calls = '$($s.calls)'. Set calls = ""live"" and restart the app." }
    return $s
}
function Pn([object] $status) { ($status.jid -split '[:@]')[0] + '@s.whatsapp.net' }
function LogSince([int] $from) { Get-Content $log -Encoding UTF8 | Select-Object -Skip $from }
function WaitLog([int] $from, [string] $pattern, [int] $seconds) {
    $deadline = (Get-Date).AddSeconds($seconds)
    while ((Get-Date) -lt $deadline) {
        if (LogSince $from | Select-String -SimpleMatch $pattern -Quiet) { return $true }
        Start-Sleep -Milliseconds 300
    }
    return $false
}
function MicUse() {
    $k = 'HKCU:\Software\Microsoft\Windows\CurrentVersion\CapabilityAccessManager\ConsentStore\microphone\NonPackaged'
    Get-ChildItem $k -ErrorAction SilentlyContinue | Where-Object { $_.PSChildName -match 'whatsappfx|java' } |
        ForEach-Object { '{0}={1}' -f $_.PSChildName, (Get-ItemProperty $_.PSPath).LastUsedTimeStart }
}
function Toml([string] $key) {
    $line = Get-Content (Join-Path $AppHome 'whatsappfx_settings.toml') -Encoding UTF8 | Where-Object { $_ -match "^\s*$key\s*=" } | Select-Object -First 1
    if (-not $line) { throw "$key is not set in whatsappfx_settings.toml" }
    return ($line -replace "^\s*$key\s*=\s*", '').Trim().Trim("'").Trim('"')
}
function Check([string] $name, [bool] $ok) { $results[$name] = $ok; '{0,-52} {1}' -f $name, $(if ($ok) { 'ok' } else { 'FAILED' }) }

New-Item -ItemType Directory -Force $WorkDir | Out-Null
if ($MakeSpeech) {
    Add-Type -AssemblyName System.Speech
    $fmt = New-Object System.Speech.AudioFormat.SpeechAudioFormatInfo(16000, [System.Speech.AudioFormat.AudioBitsPerSample]::Sixteen, [System.Speech.AudioFormat.AudioChannel]::Mono)
    $made = @{ $Caller = 'Seven green bicycles are waiting.'; $Callee = 'The blue lantern is on the table.' }
    foreach ($k in $made.Keys) {
        $s = New-Object System.Speech.Synthesis.SpeechSynthesizer; $s.Rate = -1
        $s.SetOutputToWaveFile((Join-Path $WorkDir "mic-$k.wav"), $fmt); $s.Speak($made[$k]); $s.Dispose()
        Set-Content (Join-Path $WorkDir "mic-$k.txt") $made[$k] -Encoding UTF8
    }
}
$sentences = @{}; $keywords = @{}
foreach ($a in @($Caller, $Callee)) {
    if (-not (Test-Path (Join-Path $WorkDir "mic-$a.wav")) -or -not (Test-Path (Join-Path $WorkDir "mic-$a.txt"))) { throw "no mic-$a.wav / mic-$a.txt in $WorkDir (use -MakeSpeech)" }
    $sentences[$a] = (Get-Content (Join-Path $WorkDir "mic-$a.txt") -Encoding UTF8 | Select-Object -First 1).Trim()
    $keywords[$a] = (($sentences[$a].ToLower() -split '[^a-z]+') | Where-Object { $_.Length -ge 4 }) -join ','
}
if ($sentences[$Caller] -eq $sentences[$Callee]) { throw 'both numbers say the same sentence: use -MakeSpeech' }

if ($Caller -eq $Callee) { throw 'caller and callee must be two different numbers of this app' }
$callerStatus = Status $Caller
$calleeStatus = Status $Callee
# The app's quiet test: no window may open for these calls, and with no window there is no live transcript.
$quiet = [bool]$callerStatus.quietTestMinutes
$callerPn = Pn $callerStatus
$calleePn = Pn $calleeStatus
if ($callerPn -eq $calleePn) { throw "$Caller and $Callee are the same number" }
if ($MuteSide -eq 'caller') { $muter, $muterChat, $listener = $Caller, $calleePn, $Callee } else { $muter, $muterChat, $listener = $Callee, $callerPn, $Caller }
$from = (Get-Content $log -Encoding UTF8).Count
$micBefore = MicUse

"placing: $Caller -> $Callee"
$placed = Wacli $Caller @('call-place', '--chat', $calleePn, '--own-only')
if (-not $placed.callId) { throw "call-place failed: $($placed | ConvertTo-Json -Compress)" }
$id = $placed.callId
"call $id, $($placed.phase)"
try {
    Start-Sleep -Seconds 1
    $answered = $null
    # Only the call just placed, and only if the callee's connector says it rings from one of this app's numbers (--own-only):
    # a stranger's call ringing at the same moment is refused by the app before anything is sent.
    for ($i = 0; $i -lt 30 -and -not $answered; $i++) {
        $r = Wacli $Callee @('call-answer', '--chat', $callerPn, '--id', $id, '--own-only')
        if ($r.callId -eq $id) { $answered = $r }
        elseif ("$($r.error)" -match 'could not be taken up') { throw "the callee cannot answer: $($r.error)" } # do not let the phones ring on
        elseif ("$($r.error)" -match 'is not from one of the numbers') { throw "call $id rings from someone else: not answered ($($r.error))" }
        elseif ($e = LogSince $from | Select-String -SimpleMatch "call $id ($Caller): ended" | Select-Object -First 1) { throw "the call ended before it could be answered (another device of $Callee may have declined it): $($e.Line.Substring(20).Trim())" }
        else { Start-Sleep -Milliseconds 500 }
    }
    Check 'callee received the offer and answered' ($null -ne $answered)
    if (-not $answered) { throw 'the call never rang on the callee (no offer reached it): see the log lines below' }
    Check 'caller: active (the other side picked up, audio in)' (WaitLog $from "call $id ($Caller): active" 30)
    Check 'callee: active (audio in)' (WaitLog $from "call $id ($Callee): active" 10)
    $t0 = Get-Date
    Start-Sleep -Seconds $MuteAt
    $m = Wacli $muter @('call-mute', '--chat', $muterChat, '--id', $id)
    Check "$MuteSide muted" ($m.muted -eq $true)
    Check "$listener told the other side muted (mute_v2)" (WaitLog $from "call $id ($listener): the other side muted" 5)
    Start-Sleep -Seconds $MuteFor
    $m = Wacli $muter @('call-mute', '--chat', $muterChat, '--id', $id, '--off')
    Check "$MuteSide unmuted" ($m.muted -eq $false)
    Check "$listener told the other side unmuted" (WaitLog $from "call $id ($listener): the other side unmuted" 5)
    $left = $Seconds - ((Get-Date) - $t0).TotalSeconds
    if ($left -gt 0) { Start-Sleep -Seconds $left }
    if ($HangupSide -eq 'callee') { $h = Wacli $Callee @('call-hangup', '--chat', $callerPn, '--id', $id); $other = $Caller }
    else { $h = Wacli $Caller @('call-hangup', '--chat', $calleePn, '--id', $id); $other = $Callee }
    Check "$HangupSide hung up" ($h.phase -eq 'ended')
    Check "$other ended by the other side" (WaitLog $from "call $id ($other): ended" 15)
} finally {
    $null = Wacli $Caller @('call-hangup', '--chat', $calleePn, '--id', $id)
    $null = Wacli $Callee @('call-hangup', '--chat', $callerPn, '--id', $id)
}
Start-Sleep -Seconds 2

$lines = LogSince $from
$lines | Where-Object { $_ -match [regex]::Escape($id) -or $_ -match 'part=calls|calls:' } | Set-Content (Join-Path $WorkDir "log-$id.txt") -Encoding UTF8
# Both sides must end together, whichever hangs up: the call is over for both when one side ends it.
$endAt = @{}
foreach ($a in @($Caller, $Callee)) {
    $e = $lines | Select-String -SimpleMatch "call $id ($a): ended" | Select-Object -First 1
    if ($e) { $endAt[$a] = [datetime]::ParseExact($e.Line.Substring(0, 19), 'yyyy-MM-dd HH:mm:ss', $null); "  $($e.Line.Substring(20).Trim())" }
}
Check 'both sides ended within 3 s of each other' ($endAt.Count -eq 2 -and [math]::Abs(($endAt[$Caller] - $endAt[$Callee]).TotalSeconds) -le 3)
# A <terminate>/<reject> from a device not in the call (another linked device of either number) is ignored by the connector.
$lines | Select-String -SimpleMatch "calls: $id <" | Where-Object { $_.Line -match 'not in the call' } | ForEach-Object { "  ignored: $($_.Line.Substring(20).Trim())" }
if ($quiet) { Check 'quiet test: no call window opened, no card' ((@($lines | Select-String -SimpleMatch "call $id (" | Where-Object { $_.Line -match 'quiet test, no window' }).Count -ge 2) -and (@($lines | Select-String -SimpleMatch "call $id (" | Where-Object { $_.Line -match 'call window shown' }).Count -eq 0)) }
else { Check 'both call windows opened' ((@($lines | Select-String -SimpleMatch "call $id ($Caller): call window shown").Count -gt 0) -and (@($lines | Select-String -SimpleMatch "call $id ($Callee): call window shown").Count -gt 0)) }
Check 'sound through WAV files on both sides' (@($lines | Select-String -SimpleMatch "call ${id}: sound open (microphone file").Count -ge 2)
Check 'exactly one accept crossed' (@($lines | Select-String -SimpleMatch "calls: $id <accept>").Count -eq 1)
$micAfter = MicUse
Check 'no microphone device opened (Windows privacy record)' ((@($micBefore) -join ';') -eq (@($micAfter) -join ';'))

$server = Toml 'transcriptionServer'
$model = Toml 'transcriptionModel'
$jarPath = (Resolve-Path $Jar).Path
$check = Join-Path $PSScriptRoot 'CallCheck.java'
function Heard([string] $who, [string] $speaker, [int] $mute) {
    $ErrorActionPreference = 'Continue'
    $wav = Join-Path $WorkDir "spk-$who-$id.wav"
    "--- $who heard ($speaker said: '$($sentences[$speaker])')"
    if (-not (Test-Path $wav)) { Check "$who recording exists" $false; return }
    & java -cp $jarPath $check --server $server --model $model --wav $wav --words $keywords[$speaker] --need 2 --mute-seconds $mute 2>&1 | ForEach-Object { "  $_" }
    Check "$who heard $speaker's words$(if ($mute) { ' and the mute' })" ($LASTEXITCODE -eq 0)
}
Heard $Callee $Caller $(if ($listener -eq $Callee) { $MuteFor } else { 0 })
Heard $Caller $Callee $(if ($listener -eq $Caller) { $MuteFor } else { 0 })

# What the app itself wrote after the call: a transcript and a recording from each number (transcription and recording are on by default).
function Lines([string] $text, [bool] $me) { ($text -split "`r?`n" | Where-Object { $_.StartsWith('**') -and ($_.StartsWith('**Me** ') -eq $me) }) -join ' ' }
function Has([string] $text, [string] $words) { @(($words -split ',') | Where-Object { $text.ToLower().Contains($_) }).Count -ge 2 }
$md = @(); $recs = @()
for ($i = 0; $i -lt 90 -and (($md.Count -lt 2 -and -not $quiet) -or $recs.Count -lt 2); $i++) {
    $md = @(Get-ChildItem (Join-Path $AppHome 'transcripts') -Filter *.md -ErrorAction SilentlyContinue | Where-Object { (Get-Content $_.FullName -Raw -Encoding UTF8).Contains("Call $id.") })
    $recs = @(Get-ChildItem (Join-Path $AppHome 'calls') -Filter *.json -ErrorAction SilentlyContinue | ForEach-Object { Get-Content $_.FullName -Raw -Encoding UTF8 | ConvertFrom-Json } | Where-Object { $_.callId -eq $id })
    if (($md.Count -lt 2 -and -not $quiet) -or $recs.Count -lt 2) { Start-Sleep -Seconds 1 }
}
if (-not $quiet) {
Check 'a transcript saved by each number' ($md.Count -ge 2)
$sides = @(foreach ($f in $md) {
    $t = Get-Content $f.FullName -Raw -Encoding UTF8
    Write-Host "--- transcript $($f.Name)"
    $t -split "`r?`n" | Where-Object { $_ } | Select-Object -First 16 | ForEach-Object { Write-Host "  $_" }
    $mine = Lines $t $true; $theirs = Lines $t $false
    if ((Has $mine $keywords[$Caller]) -and (Has $theirs $keywords[$Callee])) { 'caller' }
    elseif ((Has $mine $keywords[$Callee]) -and (Has $theirs $keywords[$Caller])) { 'callee' }
    else { 'unclear' }
})
Check "$Caller's transcript: Me said $Caller's sentence, the other side $Callee's" ($sides -contains 'caller')
Check "$Callee's transcript: Me said $Callee's sentence, the other side $Caller's" ($sides -contains 'callee')
}
Check 'a recording saved by each number' ($recs.Count -ge 2)
foreach ($r in $recs) {
    Write-Host "  recording ($($r.account)): $($r.seconds) s, local $($r.local), drive $($r.drive), transcript beside it $($r.driveTranscript)"
    Check "recording of $($r.account): kept here, filed, transcript beside it" ([bool]$r.local -and (Test-Path $r.local) -and [bool]$r.drive -and (Test-Path $r.drive) -and ($quiet -or ([bool]$r.driveTranscript -and (Test-Path $r.driveTranscript))))
}
# Each side records from its own pick-up to its own end, so the two differ by the seconds between the answer and the accept reaching the caller.
if ($recs.Count -ge 2) {
    $len = @($recs | ForEach-Object { [double]$_.seconds })
    $longest = ($len | Measure-Object -Maximum).Maximum
    Check "both recordings of similar length ($($len -join ' s and ') s)" ([math]::Abs($len[0] - $len[1]) -le [math]::Max(4, 0.15 * $longest))
}
''
$failed = @($results.Keys | Where-Object { -not $results[$_] })
if ($failed.Count) { "FAILED: $($failed -join '; ')"; "log: $(Join-Path $WorkDir "log-$id.txt")"; exit 1 }
"PASSED: call $id, log $(Join-Path $WorkDir "log-$id.txt")"
