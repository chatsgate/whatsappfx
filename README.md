<p align="center">
  <img src="ui/icons/png/whatsappfx-256.png" width="128" alt="WhatsappFx logo">
</p>

<h1 align="center">WhatsappFx</h1>

<p align="center"><b>WhatsApp on your desktop, the way you wish it was.</b><br>
Many numbers, each in its own colour and its own window. A fraction of the memory. Your messages kept on your own disk. And a command line your AI agents can use, with you holding the key.</p>

<p align="center">
  <img src="docs/screenshots/chats-personal.png" width="100%" alt="WhatsappFx with the green Personal number open on a chat that has a picture in it">
</p>

<p align="center"><i>All people, numbers and messages in the screenshots are invented.</i></p>

> **Please read before you link a number.** WhatsappFx is an independent open-source project. It is **not affiliated with, endorsed by or connected to WhatsApp or Meta**; "WhatsApp" is their trademark. It is an *unofficial* client: it joins your account as a linked device through [Cobalt], a reverse-engineered implementation of the WhatsApp protocol, not through any API WhatsApp offers. **Using an unofficial client is against WhatsApp's terms and your number can be restricted or banned for it.** Use it with a number you can afford to lose, link only accounts that are yours, keep your activity human (never bulk, never unsolicited, never fast loops of messages), and treat every automation you connect as a way to get banned if it misbehaves. Read *Staying on the right side of WhatsApp* below.

## Anonymous bug reports

Once a day the app sends the project's server a count of what went wrong in the last two weeks, so faults can be found and fixed. It is on by default. **To turn it off:** Settings, "Anonymous bug reports", or `bugReports = false` in `whatsappfx_settings.toml`.

A report holds: a random number made once on your PC (so one PC is not counted as many), the app's version, the operating system, and for each warning or error its fixed wording, the kind of exception, the place in the code, a count and the first and last day; also the code lines where the window last froze. It holds no name, phone number, message, file name, or the text of an exception. The server keeps no IP addresses and drops a report's rows 90 days after they were last sent. The last report sent is in `run/last-report.json` in the data folder.

## New in 0.4.4

- **Saved profile pictures appear at once**: they no longer wait behind the requests to WhatsApp for new ones, and stay when you scroll back.
- **No more grey placeholders**: a chat without a picture shows the initials of its name on a coloured disc, as WhatsApp does. A chat known only by its number keeps the silhouette.

## New in 0.4.3

- **Less memory**: about a fifth less while you work and over a quarter less with the windows closed, measured on one PC with invented chats. The windows are cleaned up after three seconds when they are minimised or closed, not after minutes.
- **Faster start after the first runs**: Java's start-up cache can be made again. Before, it was tried at every quit and never finished, which kept the processor busy for minutes.
- **A pasted picture is no longer black** when the program it was copied from left its transparency empty.

## New in 0.4.2

- `whatsappcli problems` and the reports mask file names too.

- **Anonymous bug reports**, on by default, with a switch in Settings: see *Anonymous bug reports* above for exactly what is sent.

## New in 0.4.1

- **Logs that show trouble over time.** Every start writes its version to `wa.log`, the log no longer grows without end (5 MB, three older ones kept), errors nothing caught are written down, and `whatsappcli problems` lists what keeps going wrong, with ids, numbers and quoted names taken out. Nothing is sent anywhere.

## New in 0.4.0

- **The app is one program now, all in Java.** What speaks WhatsApp used to be a program of its own beside the app, written in Go. Now it is part of the app and built on [Cobalt], in our own copy with many repairs. For each number one process less runs.
- **Your numbers move over by themselves; you do not link again.** At the first start the app takes over each number's login. It takes a few seconds, and once only. If it cannot be done, for example because the disk is full, the chat window says why and the old login stays as it was. Update as always, then quit the app and start it again.
- **Going back** to 0.3.16 is possible without linking again: see *Going back to 0.3.16* below. Do it that way, not by copying old files back.
- **It is new, so tell us what you see.** It was compared with the earlier version message by message and has carried two real numbers, but not for long, and not on a person's Mac.
- Importing an Android backup works as before; it, too, is Java now.

## New in 0.3.16

- **Less memory while a chat window is open.** The list of messages used to prepare over 200 empty rows in a large window, each with everything a message can show. Now a row is built only when it gets a message: with two windows open, about 50 MB less in use here.
- The experimental connector written in Java now runs inside the app instead of beside it. It is not in this download, and nothing changes for your numbers.

## New in 0.3.15

- **A call you place no longer rings on, on a device that woke up late.** If the other person has several devices and one of them, for example WhatsApp Desktop, only begins to ring after the call was answered or ended, it is now told to stop. Before, it could ring for many minutes.
- **Quitting is gentler.** The part of the app that talks to WhatsApp is now asked to finish and gets a moment to save, instead of being ended at once.
- Groundwork for a connector written in Java (`connector-cobalt`), an experiment. It is not in the download and nothing changes for your numbers.

## New in 0.3.14

- **A call you place no longer ends as "rejected" when nobody declined it.** If one of the other person's devices cannot read the key of the call, WhatsappFx now sends it a new one and the call rings on, as in WhatsApp's own apps.
- **The same when you are called:** if the key of an incoming call cannot be read here, WhatsappFx asks the caller for a new one instead of leaving a call that cannot be answered.

## New in 0.3.13

- **Choose your microphone and speaker.** Settings, Sound: one microphone and one speaker for calls, and a separate device for ringing and the short sounds, so a call can ring on the speakers and be spoken through a headset. During a call **F12** changes them at once. A device that is unplugged gives way to the system default, and the app says so. Windows' own devices and volume are never changed.
- **Quiet test**, off by default: calls and messages between your own numbers in this app make no sound, use no microphone and open no window, for a few hours. For trying things out while you work.
- **whatsappcli on Windows reads Hindi, Arabic and emoji whole**: until now such letters arrived as question marks.
- **Declining a call works for every caller.** Someone calling from a computer (WhatsApp Desktop, Web or another WhatsappFx) went on hearing it ring; now they are told at once. A call you declined here is shown as declined, no longer as missed.
- `whatsappcli` can make a group and leave one.
- A file the app has just written no longer fails to be saved when a virus scanner looks at it in that moment.

## New in 0.3.12

- **The newest message stays in view.** A picture that came in, a bar over the messages or a pane beside them used to push the last message under the edge. Now the chat stays at its end until you scroll away. The formatting row is under the write box instead of over it.
- **Save and rename a contact** from the contact card (**F5**; click the name at the top of a chat). It is written to your phone, as WhatsApp's own apps do. A name in your Google contacts is still shown first.
- **Notes on a contact**, in the same card (**F6**). They stay on this computer.
- **AI replies**, if you want them: a pane beside the chat drafts an answer with your own key (Groq, OpenAI, Gemini, Anthropic or another service), or writes with you from what you want to say. You read it, change it and press Send; nothing is sent by itself. Off until you enter a key in Settings, AI replies. The last messages of the chat (20, or as many as you choose) go to that service when you ask for a draft: no photos, files or phone numbers, but names typed inside messages do go.
- **Group messages that raised no notice.** A person's first message after their group key changed was stored without its words in the journal and without a notice. Both are repaired, and words only the index still had are written into the journal at the first start. **If you use `whatsappcli reindex`, update first:** in older versions it empties such messages.
- `whatsappcli contact-save`, and `whatsappcli history` works again.

## New in 0.3.11

- **The line of F-keys at the bottom is gone unless you want it.** The keys work as before. Settings, General: **F2** shows them, **F3** shows how much memory the app uses, with a click on it to free some. Both are also in the menu over the chat list.
- **One person is one chat.** WhatsApp knows people by a phone number and by a hidden id, and a person could appear twice, with the history in one place and the reply in the other. Both are now one chat with one name; the saved name also shows in the call window and on recordings. Nothing stored is changed.
- **Calls you place are in the chat** of the person called, answered or not, and you hear it ringing.
- **Calls on a poor connection**: a lost bit of sound no longer holds up what follows, and speech that arrives late in a bunch is played instead of dropped. On a busy computer the app no longer skips bits of what you say. The log says where sound was lost.
- **What you were writing stays with its chat** when you open another one, files too.
- **A received program never starts by a click.** Documents, pictures, sound and video open as before; anything else is shown in its folder.
- **Scrolling**: a new message no longer redraws the whole list, and scrolling up brings the older messages by itself.
- **Memory**: closed chat and call windows are let go. Before, some stayed in memory until the app was quit, call windows with a transcript always. If memory still runs short, the app writes down what fills it (kinds and numbers of objects, never your messages).
- **When WhatsApp stops accepting the version the app names**, the app takes over the current version and connects again, instead of standing still until an update comes. If WhatsApp asks for a passkey while linking, which the app cannot give yet, it says so.

## New in 0.3.1

0.3.1 fixes calls when the same number also rings on the phone and on WhatsApp Desktop. Calls on the PC stay **on by default**; Settings, Calls and transcription, **F2** turns them off (from the next start of the app), and every call is then left to the phone.

- **A call can be answered on the PC while the phone and WhatsApp Desktop ring too.** WhatsApp Desktop sometimes turns a call down for itself at once ("busy"); in 0.3.0 that ended the call on the PC, the card said "Missed call" and it could no longer be answered. Now the PC rings on, as the phone does.
- **Nothing is sent while a call only rings here.** 0.3.0 answered every incoming call to WhatsApp at once with a "ready" signal, before anyone decided anything; with it on, WhatsApp Desktop turned calls down far more often. Now the PC says nothing until you press Answer here.
- **The other devices stop ringing.** When a call placed from the PC is picked up, hung up or rings out, every device of the other person is told; before, their WhatsApp Desktop could keep ringing for minutes and turn new calls down as busy meanwhile. A call placed here that nobody picks up is hung up after 60 seconds; an incoming call that nobody answers or ends stops ringing here after 90 seconds.
- **Decline on WhatsApp Desktop** (or on the phone) ends the ringing on the PC too, and the card says "Declined". A call placed here that the other person declines on any of their devices ends.
- **No more silent calls placed from the PC** when WhatsApp points the other side at a different relay server: the PC now uses the relay the other side is told to use.

Tested between two numbers of our own, each linked to the app, with WhatsApp Desktop and the phone linked too: answered on the PC in both directions with audio both ways; picked up on WhatsApp Desktop (every other device stopped ringing); declined on WhatsApp Desktop; hung up before an answer; rung out. **Not tested yet:** a call from another person answered on the PC; a call placed from the PC answered on WhatsApp Desktop or on the phone, with its audio; declining on the phone; calls on a Mac.

## New in 0.3.0

0.3.0 is the first release on the stable channel, for Windows. Since 0.2.0-beta.1:

- **Voice calls on the PC**, answered and placed in a call window, **recorded**, with a **live transcript** of both sides (see *Voice calls on the PC* below).
- **A new look**, closer to the WhatsApp you know, and a **light theme** beside the dark one (Settings, General, **F6**; it changes at once).
- **WhatsApp formatting**: bold, italic, strikethrough, monospace, lists and quotes are drawn in the bubbles, and the reply box writes them (**Shift+Enter** for the next line of a list).
- **Colour emoji** in the chats, and an emoji button with a picker in the reply box.
- **Forward** one or many messages (right-click a message, Forward…; Space ticks a chat, Enter forwards).
- **Voice messages**: the microphone at the end of the empty reply box records one and sends it as WhatsApp does.
- **Show pictures**: one button downloads and shows every picture of a chat, or always does for that chat.
- **Delete for everyone** for your own messages, after asking.
- **Contact names from Google**: names from your own Google address books, through an OAuth client of your own (see *Contact names from Google* below).
- **Which version you have** is said by "Check for updates" (tray menu, and Settings, About, **F5**) before it checks, and shown in Settings, About for the app and for `whatsappcli`, with a warning when the two are not the same build.

Please read these before your first call:

- **Use headphones.** There is no echo cancelling yet: through speakers the other person hears their own voice back. The call window says so when the sound goes to speakers.
- **Calls are untested on a Mac.** On a Mac only the start, the windows and the command line have been checked, on GitHub's CI runner; see *macOS* under *Get it* for what has not been tried there.
- **Recording and transcription are on by default.** Every call answered or placed on the PC is recorded (both voices) into your attachments folder. When transcription keys are present, the audio of both sides is streamed to **Deepgram** while the call runs, and each finished sentence goes to **Groq** for a second, more accurate pass, together with a list of names to spell right (the other person's name, your own list, and the names of your 30 busiest chats). Nothing is sent without a key. **F6** in the call window turns the transcript off for that call; Settings, Calls and transcription turns transcription (**F3**), recording (**F4**) or calls on the PC (**F2**) off for every call.
- **The law is yours to follow.** Recording or transcribing a call is regulated in many countries and states; many require you to tell the other person first, some require their consent. Tell them.
- **Keys are your own** and live in the speech key files this PC's speech tools share (`~/speechfx/keys`); speechfx's key manager adds, switches off and removes them (Settings, Calls and transcription, **F9**). WhatsappFx never writes a key into its settings, its log or its command line.

## Why this exists

Three reasons, in this order:

1. **Agentic command-line access.** We wanted AI agents, the "Claude, but it can read and answer my WhatsApp" kind, to be able to speak with people and work from conversations, without handing the agent the keys to everything. WhatsappFx gives them a command line (`whatsappcli`) and gives *you* a window that decides, for each program and each number, what is allowed.
2. **Saving RAM.** The official desktop app is a browser in disguise and keeps hundreds of megabytes busy even when you are not looking at it. WhatsappFx gives its memory back when its window is closed.
3. **Keeping more than two numbers straight.** Work, personal, the shop, the club. With several WhatsApps it is far too easy to answer from the wrong one. Here every number has its own colour, name and window, and a key to jump between them.

## What you get

**One app, all your numbers, each with its own colour.** Link up to eight numbers, the way people keep several email accounts. Every number gets its own window, name and colour, and the colour runs all the way through: title bar, buttons, your bubbles, notification cards, the taskbar icon and the approval window. You always know which number you are typing as. **F4** jumps to the next number.

<p align="center">
  <img src="docs/screenshots/chats-studio.png" width="49%" alt="The violet Studio number">
  <img src="docs/screenshots/chats-family.png" width="49%" alt="The amber Family number">
</p>

**Pictures, videos, files, voice notes: you see them.** A photo shows as a thumbnail the moment it arrives, and one you send appears at once. Anything else (a PDF, a voice note) is a card with its name and size. Click to open: if the file is not on your machine yet it is downloaded into the folder you chose, then opened. Paste a screenshot with Ctrl+V (Cmd+V on a Mac), drop files on the chat, or press **F6**; a preview shows what will go, Enter sends, Esc cancels.

**Voice calls on the PC.** One-to-one voice calls are answered and placed here (on by default): **F7** on the ringing call card (it arms after two seconds, so a keystroke meant for something else never answers), or **F7** (or the phone icon) in a chat. The call window shows the clock, **F2** mutes, **F4** hangs up. Every call answered or placed here is recorded into your attachments folder, with a live transcript beside it (Deepgram and Groq when their keys are in `~/speechfx/keys`; F6 in the call window turns the transcript off for that call; recording laws in many places require telling the other person). There is no echo cancelling yet: use headphones, and the window says so when the sound goes to speakers. Group and video calls ring here but are answered on the phone. To leave every call to the phone, turn off "Calls on this PC" in Settings, Calls and transcription (**F2** there), and start the app again.

**Transcription keys, and what is sent where.** Live transcription uses two speech services with keys of your own: Deepgram (the live text; a key from console.deepgram.com) and Groq (a more accurate second pass with Whisper, and the live text when Deepgram fails; a key from console.groq.com). The keys live in the key files that speech tools on this PC share, `~/speechfx/keys/deepgram_keys.xml` and `groq_keys.xml`, one line per key: `<deepgram_key account="you@example.org" enabled="y">THE-KEY</deepgram_key>` inside `<deepgram_keys>` (any `enabled` other than `y` switches a key off); speechfx's key manager edits them, or the environment variables `DEEPGRAM_API_KEY` and `GROQ_API_KEY` take their place. Keys are never written into WhatsappFx's settings, its log or its command line. Settings, Calls and transcription shows where the keys come from and how many are usable, **F8** tests them with a small signed-in request (no audio) and **F9** opens the folder. During a call the audio of both sides goes to Deepgram, and each finished sentence to Groq, together with names to spell right (the other person's name, your own list from **F7** in that section, and the names of your 30 busiest chats). Without any key the call still works and is still recorded; the call window says to add a key. Recording and transcribing a call is regulated in many places, and the law may require telling the other person first.

**Notifications that match.** A new message appears as a clean, solid card in the colour of the number it came to, so you know which inbox to answer without reading a word.

<p align="center">
  <img src="docs/screenshots/notification.png" width="420" alt="A notification card in the colour of its number">
</p>

**Keyboard first.** Every window is driven by the function keys, and Settings, General, F2 shows them on a one-row bar at the bottom (F1 settings, F2 search, F3 write, F4 next number, F6 attach, Esc back). Every key is also a button for the mouse. Built for people whose hands get tired.

**Your messages stay yours.** Everything is kept in a plain journal on your own disk, one file per chat, with a search index you can rebuild from it. The WhatsApp session is encrypted with a key only your user account can open (Windows data protection, the macOS Keychain), and one recovery code, shown once, restores it.

**One recovery code, shown once.** The first time the app starts it creates the key that protects your session and shows its recovery code for you to write down. It is the only way to restore the session on another machine.

<p align="center">
  <img src="docs/screenshots/recovery-code.png" width="420" alt="The first-start window showing the recovery code">
</p>

**Linking is a QR code away.** Scan it from the phone, or type the number and use a pairing code.

<p align="center">
  <img src="docs/screenshots/link-qr.png" width="70%" alt="Linking a number: scan the QR from the phone">
</p>

## Memory: the point of it

Measured on one Windows 11 PC, working set in MB (what Task Manager shows), after the apps had settled for a few minutes. The official app is the Microsoft Store WhatsApp, summed over its whole process tree because it is a browser engine (one WebView2 process per job). WhatsappFx is the app plus the connector processes it had at the time (up to 0.3.16).

<p align="center">
  <img src="docs/screenshots/memory.png" width="90%" alt="Bar chart: official WhatsApp about 900 to 1100 MB; WhatsappFx with one number and with three numbers a fraction of that">
</p>

| | window open | window closed or minimised |
|---|---|---|
| WhatsApp, the official app (one number) | 1082 MB (8 processes) | 880 MB (7 processes) |
| WhatsappFx, one number | about 340 MB | 134 MB |
| WhatsappFx, three numbers | 438 MB (three windows) | 270 MB |

The invented three-number setup used for the screenshots was not linked to real accounts; the one-number rows are a real linked number. In this measurement each extra number cost about 75 MB for its connector process, and the Java side grew by only a few MB.

**Since 0.4.0 there are no connector processes.** What speaks WhatsApp runs inside the app. On one PC with two real numbers the Java part of that is about 50 MB smaller than with a second Java process beside it; the table above has not been measured again.

**Why more numbers cost so little.** All the numbers run in the *same* process. They share one Java virtual machine and its classes, one garbage-collected heap, one code cache, one window toolkit, one ArcadeDB index and one local web server. Adding a number adds its connection to WhatsApp and its data, inside the same process; it does not add another app. You can add several. The rise when a window opens and the fall when it closes are bigger the more numbers you have, because the window code and its images are the part that is given back: the app trims itself two minutes after the last window closes, and a periodic full collection returns heap to the operating system.

These are numbers from one machine, measured once; your machine will differ. The method is in the commit that added this section and in `docs/screenshots/Seed.java`, which builds the invented three-number setup used for the screenshots.

## For agents and scripts

`whatsappcli` is a real command line for scripts and AI agents: every verb prints TSV or `--json`, long jobs return a job id, and every verb has `--help`.

    whatsappcli accounts                                    # the linked numbers
    whatsappcli --account studio chats --contains harbor     # find a chat
    whatsappcli --account studio messages --chat <jid>       # read it (asks you first)
    whatsappcli --account studio search "invoice"            # full-text search across chats
    whatsappcli --account studio send --chat <jid> --text "On my way"   # asks you again
    whatsappcli --account studio send --chat <jid> --file proof.pdf     # a document, or a picture as a picture
    whatsappcli --account studio send --chat <jid> --text "..." --draft # sends nothing: puts a link in your own chat

With several numbers every command names one (`--account` takes the short name, the name you gave it, or the last digits of the phone number); without it the command is refused and told what exists, so an agent can never answer from the wrong number by accident. It also reads (chats, contacts, messages, search, read-only SQL over the index), replies, edits, deletes, reacts, stars, downloads attachments, answers, places and rejects voice calls (the call window always opens on the PC) and manages numbers. [The full reference is below.](#the-command-line)

### The lease: a lot of power, with enough safety

WhatsappFx uses the *lease* idea of [leasegate](https://github.com/leasegate), the small gates that sit between agents and the things they should not hold for ever. An agent never gets standing power. It gets a **lease**, granted by you, for one thing, on one number, for a short time:

- **Every program is named.** The first command a program runs makes the app show a window naming that program, the programs above it (the terminal, the agent) and exactly what it asks. The caller is identified by the operating system's own socket table, not by anything the program claims.
- **You decide with one key.** F2 approves, Esc refuses; the command waits for your answer.
- **Four tiers, smallest first.** LIST (names of chats and contacts), READ (messages), SEND (to one chat) and CONTROL (stop the app, link, unlink, change policy). A lease for reading one chat does not read another.
- **Leases end by themselves.** When the program closes, or on a timer (sending to one person: 30 minutes and 20 messages; to yourself, 4 hours; reading one chat 4 hours, every chat 1 hour). `whatsappcli lock` revokes all of them at once.
- **A group is a different question.** Sending to a group, channel or broadcast list is approved separately, in plainer words, because many people read it. `--draft` lets an agent prepare a message and leaves the sending to your own hand.
- **Nothing is hidden.** Every allowed request is one line in `run/access.log` (never the message text), and every send, edit and delete raises a notice. A lease is for one number, so using a second number asks again.
- **The key stays with you.** The agent never sees the session key or the recovery code, and it cannot approve itself: the approval is a window on your screen, not a flag.

<p align="center">
  <img src="docs/screenshots/approval-read.png" width="32%" alt="Approval window, violet number: a program asks to read messages in one chat">
  <img src="docs/screenshots/approval-send.png" width="32%" alt="Approval window, green number: a program asks to send in one chat, at most 20 messages">
  <img src="docs/screenshots/approval-group.png" width="32%" alt="Approval window, amber number: a program asks to send to a group, in red, because many people see it">
</p>
<p align="center"><i>The approval window, in the colour of the number it is about. Left: read one chat. Middle: send to one person (at most 20 messages, then it asks again). Right: send to a group, said in red because everyone in it sees it. Pick how far up the process tree the lease reaches and for how long; F2 approves, Esc denies.</i></p>

A deliberate switch exists for people who want it quiet, *wallet open*, which skips the window for up to four hours; it is logged and announced and it is yours to turn on, not the agent's.

## Staying on the right side of WhatsApp

WhatsApp does not allow unofficial clients and can restrict or ban numbers that use them. WhatsappFx tries to behave like a quiet linked device, but no software can promise you will not be banned. Please:

- use it with numbers you can afford to lose; do not link the one number your business or your family depends on;
- keep a person in the loop: let agents *prepare* messages (`--draft`) and send them yourself for anything that matters;
- never send bulk, repeated or unsolicited messages, never message people who have not asked to hear from you, and keep automated replies slow and rare;
- do not script rapid loops of sends, joins or group actions; a lease caps how many messages a program may send (20 per half hour to one person), so do not look for ways round it;
- leave the app running (it keeps the link alive); a computer that stays off for about two weeks is unlinked by WhatsApp.

## Get it

**Windows.** Download the one program and run it with `install`. In PowerShell (`curl.exe` ships with Windows 10 and 11):

    curl.exe -fLo whatsappfx.exe https://github.com/chatsgate/whatsappfx/releases/latest/download/whatsappfx.exe
    .\whatsappfx.exe install

It copies itself to `%LOCALAPPDATA%\Programs\whatsappfx` with the `whatsappcli.exe` of the same release beside it, puts that folder on your `PATH` and WhatsappFx in the Start Menu; no administrator rights. Then start WhatsappFx from the Start Menu.

The first run of each program fetches its jar from the release and checks it against the SHA-256 baked in, and, if the machine has no Java 25, offers to download one (a Temurin JDK, into your own profile). The app opens a window with a QR code; scan it from the phone (WhatsApp, Settings, Linked devices, Link a device). `whatsappcli` only works while the app is running (with the app closed it answers "WhatsappFx is not running"); the two are one build, and the command line says so if it ever meets an app of another build. Run `whatsappcli autostart --set on` so the app starts at logon (leave it running: a computer that stays off for about two weeks is unlinked by WhatsApp).

These lines fetch the latest stable release. Update both from the tray menu's "Check for updates" or Settings, About (**F5**), which say first which version you have, or with `whatsappfx update`, which updates both. The exes follow the `stable` channel of the update files in [`update/`](update): 0.3.0 is offered 0.3.1. A copy of 0.2.0-beta.1 or 0.3.0-beta.1 follows the `beta` channel and is offered 0.3.1 all the same, as every beta is offered a stable release that is newer than it; after that update it is on the stable channel. Each release page lists the SHA-256 of every file in `SHA256SUMS`. To build it yourself see *Building* (JDK 25); `release.ps1` is how the release is made.

**macOS (Apple silicon), a preview.** Download the one program and run it with `install`:

    curl -fLo /tmp/whatsappfx https://github.com/chatsgate/whatsappfx/releases/latest/download/whatsappfx-macos-arm64 && chmod +x /tmp/whatsappfx && /tmp/whatsappfx install

Then `open -a WhatsappFx`. This puts `WhatsappFx.app` in `~/Applications` and the commands `whatsappfx` and `whatsappcli` in `~/.local/bin`; no sudo. **If you have the earlier Mac preview, run the same line:** it asks a running app to quit (F2 allows it), replaces what the preview installed, and points start at logon at the new program; your messages, link and settings in `~/chatsgate/whatsappfx` stay. Remove it with `whatsappfx uninstall` (your data stays). Update later with `whatsappfx update`, the menu bar's "Check for updates" or Settings, About. Download with `curl`, not a browser, so macOS does not put its quarantine flag on the files: the programs are signed ad hoc, not notarised. The F-keys are media keys on a Mac laptop: hold **Fn**, or tick "Use F1, F2, etc. keys as standard function keys" in System Settings, Keyboard.

**What has been tried on a Mac, and what has not.** On GitHub's Apple-silicon runner (macOS 26.7.2, a virtual machine with software rendering, two invented numbers) the app starts and stays up, each number ran its own connector (before 0.4.0), `whatsappcli` is identified by the real caller check and answers, the chat windows in the new look, Settings, the link window with its QR, a notification card, the "which number" chooser and a recolour all show, start at logon writes a valid LaunchAgent, and quit stops the app. Install (also over the earlier preview), the app's signature and Dock name, an update from one version to the next with the app running, and uninstall are checked there too; in one hand-driven session the Dock and menu-bar icons, the menu-bar menu, Settings keys and typing in the search box worked. **Not tried on a Mac at all:** calls (answering, placing, the call window, recording, the transcript), the microphone (calls, voice messages, dictation; whether and how macOS asks for access to it has not been seen), colour emoji and the emoji picker, writing and formatting in the reply box and **F3** dictation, WebP pictures, the speech key manager, the dark theme and switching themes, contact names from Google, sounds, and real messages (the runner has no WhatsApp account). On a Mac the chat window draws its three window buttons at the top right, in the Windows order, not at the left as macOS does.

> **Mac testing is poor, and we say so.** The Mac build is tested on a CI runner (GitHub's Apple-silicon machines) and, as 0.1.0, was tried **once on one person's real MacBook, where it did not go smoothly**: windows may open behind others or on another desktop until you click its Dock icon. The `.app`, its Dock tile and Finder icon, and the microphone prompt have not been seen by a person. Treat the Mac version as a preview, expect rough edges, and please open an issue with what you see.

**Add another number** at any time: Settings, This number, **F4** (or General, **F6**), or `whatsappcli account-add --title "Shop"`. A new window opens with a QR for that phone.

## Credits and licences

- **[Cobalt](https://github.com/Auties00/Cobalt)** by Alessandro Autiero (MIT): the Java library that speaks the WhatsApp protocol, messages and calls. The app is built on [our own copy](https://github.com/chatsgate/cobalt) of it, with changes he has not seen and does not support; please bring problems to us, not to him.
- **[whatsmeow](https://github.com/tulir/whatsmeow)** by Tulir Asokan and contributors (MPL-2.0): up to 0.3.16 the app was built on it, and it is still what we compare every behaviour with. Without it this project would not exist. WhatsApp's description of its messages in the app is taken from it.
- **WhatsApp** and its design are the work of WhatsApp LLC / Meta. The look here is our own interpretation; WhatsApp's own artwork, icon font and sounds are not copied or shipped.
- **[leasegate](https://github.com/leasegate)** for the approval windows, window frame and the lease idea.
- ArcadeDB for the index, JavaFX for the windows, picocli for the command line, Material Design icons (Apache-2.0) and Roboto (Apache-2.0).
- **[Noto Emoji](https://github.com/googlefonts/noto-emoji)** by Google (Apache-2.0) for the colour emoji, through the sprite sheet and data of [emoji-data](https://github.com/iamcal/emoji-data) by Cal Henderson (MIT).
- **[Concentus](https://github.com/lostromb/concentus)** (BSD-3-Clause), a pure Java Opus encoder, for voice messages; **[TwelveMonkeys ImageIO](https://github.com/haraldk/TwelveMonkeys)** (BSD-3-Clause) for WebP stickers and pictures.
- **[Deepgram](https://deepgram.com)** and **[Groq](https://groq.com)** (Whisper) are the speech services the call transcript uses, with your own keys.
- The app is Apache-2.0. See *Licence* below.

WhatsappFx is **not affiliated with, authorised by or endorsed by WhatsApp, Meta, or the authors of Cobalt or whatsmeow**. Product names belong to their owners and are used only to say what this works with.

---

# Reference

## Under the hood

One process. `connector-cobalt` speaks WhatsApp (via [Cobalt]) and nothing else; the rest holds the index, the policy, the windows and the write gate. The two talk in lines of JSON, as they did when the connector was a program of its own, so either can be tested alone: a number that hangs is given up and opened again without touching the others.

Calls use a sound codec in pure Java. Only when WhatsApp tells a call to use the older one (not seen here yet) does Cobalt fetch its native library, once, from its author's repository, checked by SHA-256, into `~/.cobalt`.

[Cobalt]: https://github.com/chatsgate/cobalt
[whatsmeow]: https://github.com/tulir/whatsmeow

## Running it

`whatsappfx` must be running for the CLI to work — it is the process that holds everything. It lives
in the tray; Esc hides the window, the tray icon brings it back.

First run, pair the device: type the phone number in full international form and press **F2** for a
pairing code, or **F3** for a QR. On the phone: Linked Devices, Link a Device.

**F10** forgets the linked device, so this machine can be paired again. It first asks, naming the number, its colour and its window title (focus starts on Cancel), because it ends a link only the phone can restore. The involuntary case needs nothing from anybody:
see *When the link breaks* below.

## Several numbers


One WhatsappFx holds several phone numbers, each like another e-mail account: its own window, its own name and colour, its own
linked device, journal and files, and one tray icon for all. Settings (F1), section "This number": **F2** names it, **F3** or a
click on a swatch gives it one of eight colours (no two numbers share one), **F4** adds another number, **F10** takes one off
the list; its messages and files stay on disk. A new number opens its Link window, and is linked from that phone like the first.

The window of a number wears its colour on its accent, its outgoing bubbles, its title bar and edge, and its taskbar icon (the icon
is tinted once there are two or more numbers); its notices carry its name and colour on their edge. A click on the tray icon opens the
chats, or, with several numbers, asks which one to open, or all. The right-click menu has an entry per number.

The command line is for one number at a time: `whatsappcli --account <key|name|end of its phone number> ...` (or the variable
`WHATSAPPFX_ACCOUNT`); without it, the first number. `whatsappcli accounts` lists them; two windows linked to the SAME phone number work (WhatsApp allows several linked devices) but are only for testing: the app warns, `accounts` shows `sameNumberAs`, and the command line then needs `--account <key>` to tell them apart; `account-add`, `account-set` and
`account-remove` change the list. An approval is for one number, so using a second number from a program asks again, and the
access log names the number on every line. A chat id and a message id belong to one number.

There is ONE session key per PC, not one per number: each number has its own encrypted session store under `accounts<key>session`,
and the one recovery code (`whatsappcli key --recovery-code`) restores the key of all of them. Adding a number makes no new code.

All numbers run in the one app and share the one index, so another number adds its own data, not a second app.

## Importing a phone's backup

A phone's whole WhatsApp history can be read in from its backup, and from then on it is read and searched like any other number: `chats`, `messages`, `search`, `query`, `media` and the chats window.

**What it reads:** an **Android** WhatsApp or WhatsApp Business backup that is **decrypted**: `msgstore.db` (the messages), and beside it, when they are there, `wa.db` (saved contact names) and the `Media` folder (the attachments, in WhatsApp's own layout). The usual layouts are found by themselves: a folder holding `msgstore.db`, or holding `db\` or `Databases\` with it. An encrypted backup (`msgstore.db.crypt14` or `.crypt15`, as WhatsApp writes it) is refused by name: decrypt it first with the 64-digit key of the backup's end-to-end encryption; this app does not decrypt. An iPhone backup and the "Export chat" text files are not read.

**Import into an archive**, a number that is never linked to WhatsApp, so another phone's history never mixes with a linked number's:

    whatsappcli account-add --archive --title "Old phone" --number 1555xxxxxxx
    whatsappcli --account "Old phone" import-backup D:\backups\old-phone --dry-run --wait
    whatsappcli --account "Old phone" import-backup D:\backups\old-phone --wait

The dry run reads the backup and counts what it would bring, writing nothing. The import is a job: `--wait` follows it, and `whatsappcli job <id>` shows it later, with a `note` that says what was read, written and skipped. It needs a CONTROL approval. An archive shows in the app as one more number, in its own colour, marked "archive"; it can be read and searched, and nothing can be sent from it.

**What comes in, as the phone had it:** every chat (a person under the phone number when the backup knows it, a group with its subject), every message with its WhatsApp id, its time, who wrote it, the message it replies to, its forwarded mark and its star; reactions; edits (the text as it reads now, marked edited); deletes for everyone, by the sender or by a group admin; contact cards, locations and polls; calls, from the phone's call log (voice or video, answered and for how long, missed), and a call line whose call-log entry the phone no longer kept says only that a call happened; and the names people gave themselves. Every row carries `source` = `import`, so an agent can tell history from what arrived live. Nothing is announced, no chat is counted unread, nothing goes to WhatsApp and nothing goes over the network: the connector reads the database as a one-off reader (`wa-connector import-android`) and the app files what it prints like a history sync.

**Attachments:** `--media copy` (the default) copies each file the backup holds into the attachments folder, under the archive's folder, named like every attachment (time, message id, original name), with its SHA-256 recorded; `--media link` points at the file where it lies in the backup and copies nothing (the backup must then stay where it is); `--media none` files none. An attachment the backup holds is `done`; one it does not hold (the phone deleted it or never downloaded it) is `expired`: an archive has no link, so nothing can fetch it.

**Not imported:** system lines (joined, left, subject changed, security code changed, and the like), rows of kinds that carry neither text nor a file, link previews and thumbnails, and the status updates' files the phone no longer had.

**Labels (WhatsApp Business):** when the backup holds them, each chat keeps its labels: shown before its last line in the chat list, found by the search box and by `chats --contains <label>`, and queryable (`query "select jid, name, labels from WaChat where labels is not null"`). Labels on single messages are not imported.

**How large:** tried with a made-up backup of 40,000 chats and 500,000 messages: the import took about 11 minutes on a busy PC, the index about 220 MB, and searching a word across all of it about a second.

**On a Mac** a shared drive is under `~/Library/CloudStorage/GoogleDrive-<your account>/Shared drives/<drive name>/`. Quote the path (it has spaces) and write `"$HOME/Library/..."`, not `"~/..."`. Read the database through once before importing: `cat "<backup folder>/db/msgstore.db" > /dev/null`. If macOS asks whether WhatsappFx may access files of Google Drive, allow it. With `--media link` the drive must stay connected for attachments to open.

**Running it again writes nothing twice:** a message already imported keeps its journal line and a file already copied is not copied again, so an interrupted import is finished by running it again. `--since YYYY-MM-DD` imports only from that day on.

**Into a linked number** only with `--into-linked`, and only a backup of that same number (to add history older than the linked device's sync brought): a message the sync already filed keeps its line. The backup files a person's chat under the phone number when it knows it, so a chat the sync filed under a linked-device id (`@lid`) can show twice.

**From a cloud-synced folder** (Google Drive for desktop and the like): SQLite reads a database in small pieces, and a file not yet on this PC is fetched piece by piece, very slowly. Read the file through once first (or make the folder available offline), then import.

## The command line

    whatsappcli status
    whatsappcli chats --contains alice
    whatsappcli messages --chat 1555xxxxxxx@s.whatsapp.net --limit 100
    whatsappcli search "invoice"
    whatsappcli media --state expired
    whatsappcli policy --chat 1555xxxxxxx@s.whatsapp.net --set on
    whatsappcli fetch --chat 1555xxxxxxx@s.whatsapp.net --id 3EB0...
    whatsappcli history --chat 1555xxxxxxx@s.whatsapp.net --count 50

Listings print TSV by default and JSON with `--json`, so a result goes into a spreadsheet or another
tool without a parser in between. To put a chat into a spreadsheet, redirect the TSV and open the file in a spreadsheet tool.

**A person approves every program that uses `whatsappcli`.** The first command a program runs makes the
app show a green window (the same approval window the leasegate gates use) that names the program, the
programs above it (the terminal, the agent that started it) and what it asks for. There are four tiers:
**list** (names of chats and contacts, status), **read** (messages: one chat, or every chat), **send**
(new messages and reactions, and edit and delete of your own messages, in one chat; it also reads there)
and **control** (stop the app, link or unlink this PC, change what it does). **F2** approves, **Esc**
refuses, and the command waits for the answer. The kernel names the program behind each connection, so
a command cannot claim to be someone else. An approval is for one linked number and one chat (or every chat,
for reading), ends when that program (the process it was given to) closes or at its time (sending to one
person 30 minutes and at most 20 messages, to yourself 4 hours, to a group 4 hours; reading one chat 4 hours,
every chat 1 hour; all in `Caps.java`), and stays valid when Windows is locked. Approving a program asks for no
password. `whatsappcli lock`, the tray menu and the settings window (**F5** lists approvals, **F6** revokes
them all) take approvals back. The app's own windows (chats, notification cards, settings) ask nothing: the
person is already there. A headless daemon has no window to ask in and refuses every command that needs an
approval; only `ping`, `show` and `notify-test` answer. Every allowed request is one line in `run/access.log`
(program, command, chat id and name, never the message text; a new file each day, 14 days kept, 2 MB at most
per file), and each send, edit and delete raises a notification.

**Groups, channels, status and broadcast lists are approved separately from a single chat**, in plainer words
("to MANY people at once"), because everyone in them sees what is sent; nothing is refused outright and no code
is needed. **Wallet open** (tray, Command-line access, F6) is the other way: for up to four hours every request of
every kind, groups included, passes with no green window; it is still written to `run/access.log` and every message
sent shows as a notice, the tray says it is on, and it can only be switched on in the app's own window.

`whatsappcli send --chat <jid> --text "..." --draft` sends nothing to that chat. It puts WhatsApp's own
click-to-chat link in your own chat (`https://wa.me/<number>?text=...`); tapping it on the phone opens that
person's chat with the text in the write box, to read, change and send by hand. A group has no number, so its link
is `https://wa.me/?text=...`, which opens WhatsApp with the text ready and lets you pick the chat (see
[How to use click to chat](https://whatsapp.com/faq/en/general/26000030)). The text is also written out in the
message and put in the write box of that chat in the app's window, unsent.

An unlock-code mechanism (a code the developer issues for one number and a written reason, checked by an Ed25519
signature) is built and tested, and is switched off here (`Unlocks.REQUIRED`).

The password file `write.pass` of earlier versions is no longer read; it can be deleted.

    whatsappcli react --chat <jid> --id <msgid>              # the configured bot emoji
    whatsappcli reply --chat <jid> --id <msgid> --text "..."  # quotes that message
    whatsappcli star  --chat <jid> --id <msgid>

For all three, the chat and the message id are the whole address: who sent it and whether it was
yours are read off the message row. That matters because an addressing mistake here is silent —
WhatsApp accepts a key for a message that does not exist and nothing appears in the chat. A reaction
is written back onto the message row, so *which bills have been marked* is a query, not a scroll
through the phone.

## Housekeeping

    whatsappcli autostart --set on    # a shortcut in the Startup folder
    whatsappcli reindex               # rebuild the index from the journal
    whatsappcli connect               # reconnect without restarting the app
    whatsappcli logout                # forget the linked device so this machine can pair again
    whatsappcli quit                  # stop cleanly

`autostart` is the one that matters: a linked device left offline for about a fortnight is
deregistered, and re-pairing costs another full history sync. It needs no administrator — a logon
task does, which is why this is a Startup shortcut, and Windows lists it under Settings → Startup
Apps like any other.

## Attachments

Off for every chat by default, because the destination may well be a shared or synced drive. Name
the chats you want with `policy --set on`, or list a name fragment under `mediaAllow` in `whatsappfx_settings.toml`.

The attachments folder is set in the settings window (**F9** picks a folder) or as `mediaFolder` in
`whatsappfx_settings.toml`; blank means `~\chatsgate\whatsappfx\media`.

Files land in `<attachments folder>\<account>\<chat>\<year>\` as
`<yyyymmdd_HHMM>_<last 8 of the message id>_<original name>`. Names are truncated to survive the
Windows path limit; the message id is never truncated, so a file on disk names exactly one message.

Each attachment carries a state: `none` not fetched, `queued` in the download queue right now, `done`
filed, `expired` gone from WhatsApp's servers, `failed` worth retrying, `toolarge` over
`maxAttachmentMb`. Only `queued` means work is pending — an attachment in a chat whose policy is off
sits at `none`, and a row left `queued` by a killed process is reset to `none` on the next start.

WhatsApp drops media from its servers after a short window. Past it, `media --state expired` lists
what could not be fetched — those can only come back from the phone, and only while the phone still
holds the file. Expiry is remembered once discovered, because it is learned by trying and no replay
of the journal can know it.

## Sounds

Out of the box there are two sounds, both made in code while the app runs: the new-message chime (two marimba notes) and the ringtone of an incoming call. This repository ships no sound file, and nothing of WhatsApp's. Settings, Notifications turns message cards, tray balloons and sounds off (all numbers or one), and chooses what an incoming call does: card and ring, card only, or nothing. The tray menu has "Notifications: on/off" and "Incoming calls". The choices are kept.

**The sounds of your own WhatsApp Desktop**, if you want them, are a choice on your own machine: nothing is downloaded or redistributed. `whatsappcli sounds list` shows the sound files it finds in an installed WhatsApp Desktop (from the Microsoft Store) and the event it guesses for each, and `whatsappcli sounds import` copies them (a `.wav`) or converts them (anything else, with `ffmpeg` on the `PATH`) into your own `<home>\sounds` folder as `<event>.wav`; Settings, General, **F8** does the same import. `--from <folder-or-file>` looks somewhere else, `--map event=file` overrides a guess, and `whatsappcli sounds reset` deletes the imported files, which brings the built-in chimes back. None of it needs the app running, and the next sound uses the new file without a restart.

The events are `message-in` (a new message), `call-ring` (an incoming call), `message-sent` (a text, voice message or forward sent from the chats window), `call-end` (the ringing call card goes: answered, declined or missed), and `call-ringback` and `notification`, which can be imported but are not played yet. Only `message-in` and `call-ring` have a built-in sound; the others play only when they have a file.

For each event the app plays the first of these that exists: the file named for it in a `[sounds]` table of `whatsappfx_settings.toml` (`message-in = 'C:\sounds\ding.wav'`, a WAV file), the imported `<home>\sounds\<event>.wav`, then, for the chime and the ringtone only, `sound.wav` or `ring.wav` in the app's home (the way of earlier versions, still read), and otherwise the built-in sound.

## Where things live

`~\chatsgate\whatsappfx\` (or `%WHATSAPPFX_HOME%`) — `whatsappfx_settings.toml`, `accounts.json` (the numbers: key, name, colour; a home from before there were several has one, `default`, where its data already is), `accounts\<key>\` (each number's session database, per-chat NDJSON journals and spool), the
ArcadeDB index and `wa.log`. Nothing goes in a Drive-synced folder except
attachments: the sync client rewrites files underneath an open database.

The journal is the truth and the index is a rebuildable view over it. A corrupted database is a
`reindex`, not a data loss, and the journal is greppable without any of this code.

Two things are not in the journal and so do not come back from a reindex: per-chat attachment policy
and chat names. Re-state them with `policy --set on` and `names`.

## What is protected on disk

- **The linked device's keys are encrypted.** The session store (the folder `accounts\<id>\session\whatsmeow.db.cobalt`) holds the device's identity and Signal keys: a plain copy of it could act as your linked device. Its files are encrypted (AES). The key is 256 random bits kept by your operating system: Windows DPAPI for your user account (`session.key` in the home), or your macOS login Keychain. A copy of the folder is useless on another machine or under another account.
- **Write down the recovery code.** `whatsappcli key --recovery-code` prints the key as 56 characters. A Windows password reset that does not know the old password, a new computer or a lost Keychain loses the key, and then the device has to be linked again. `whatsappcli key --restore <code>` puts it back.
- **Messages are not encrypted by the app.** The journals and the index are plain files, so they stay searchable and the index can always be rebuilt. If you want them encrypted at rest too, use your system's disk encryption where it has one. Attachments in the attachments folder are ordinary files too.
- **Not protected against** a program that runs as your own user while you are logged in: it can do whatever whatsappfx can. That is true of every desktop program.

**Files of earlier versions.** Up to 0.3.16 the login was in `whatsmeow.enc.db`. After it was taken over it is kept beside the new one as `whatsmeow.enc.db.at-cobalt`, still encrypted. It is out of date as soon as the new version has received a message, so never rename it back: both versions with one login break its encryption. `whatsappfx give-back` uses it; if you do not mean to go back you can delete it.

## Going back to 0.3.16

1. Quit the app (`whatsappcli quit`).
2. Fetch `session-bridge` for your system from the release page of 0.4.0. It is a small program that writes the login the way the earlier version keeps it.
3. `whatsappfx give-back <path of session-bridge>`: each number is given back without linking again.
4. Install 0.3.16 from its release page. If you start 0.4.0 again instead, it takes the logins over once more.

## Reading the index directly

The listing verbs are built on SQL, and the limit is applied in Java on the way out, never inside the
statement. That began in August 2026, when ArcadeDB's native `Select` (which the typed query builder
uses) handed the result limit to the index candidate scan, so the cap was spent before the other
conditions and the ordering: `messages --chat` returned 0 rows of 371, `search "the"` returned 11 of
662, and `chats` reported a last-message timestamp ten days stale. It was filed as
[ArcadeData/arcadedb#6565](https://github.com/ArcadeData/arcadedb/issues/6565) and **closed as fixed on
2026-08-22**; the first release with the fix is 26.9.1 (this project is on 26.7.3 and has not moved).

Re-measured on 2026-11-04 on a copy of a real index (21,736 messages, 798 chats), counts only: the
typed builder now returns the same as SQL for paging (`limit`, `skip`), for the newest timestamp of a
chat, for `IS NOT NULL` without a limit, and for the `ilike` search, on ArcadeDB 26.7.3 and on 26.10.2,
with `datapotter-arcadedbhelper` 1.7. That helper also refuses `IS NULL` / `IS NOT NULL` combined with a
limit or skip instead of silently returning fewer rows. So the SQL path is no longer a workaround for a
live engine bug; it stays because it is written and tested that way, and moving the listing verbs back
to the builder is a cleanup, not a fix. If you extend this, either path is fine, but keep the limit
out of an SQL statement and bound the result in Java.

The index is opened embedded, through `DatabaseFactory`. It used to be an `ArcadeDBServer`, which
nothing here ever queried over the wire and which cost two listening sockets — an HTTP one from
2480-2489 and an HTTPS one from 2490-2499, so which port a WhatsApp archive answered on depended on
what else on this machine had already taken 2480 — plus thirteen threads, a plugin manager, a
security realm needing a root password invented for it, and about a second of startup. Measured: 23
threads and 1535 ms with the server, 10 threads and 603 ms without. If you ever want ArcadeDB Studio
against this index, stop the app and point a standalone server at
`~\chatsgate\whatsappfx\index\databases\wa_index` — the embedded lock is single-writer either way.

## Memory

The launcher sets `-Xmx384m` and it has to. With no `-Xmx` the JVM takes a quarter of physical RAM
as its maximum heap — 3.84 GB here — G1 expands into that whenever allocation is brisk, and by
default it never gives any of it back. This app was seen holding 2 GB over a 24 MB index for exactly
that reason. ArcadeDB compounds it: it derives its page-cache ceiling from `-Xmx` and, unbounded,
asked for 983 MB.

`vm.args` in `whatsappfx.jrc` also carries `-XX:G1PeriodicGCInterval=300000` with
`-XX:-G1PeriodicGCInvokesConcurrent`, which is what returns memory to the OS while the app sits idle.
The non-concurrent form matters: a periodic *concurrent* cycle reclaims the garbage without resizing,
so the heap stayed committed at 256 MB with 42 MB live in it. Measured with the full collection
instead: 304 MB committed down to 107 MB, RSS 336 MB down to 207 MB.

The other half was the cause rather than the ceiling. `Hub.status()` carries the attachment tally,
which is a grouped count over every message row — no index covers it, so it is a full scan — and the
window rebuilt its status block every two seconds and asked for it twice per rebuild. An idle app was
allocating about 13 MB/s and collecting 28 times a minute. The tally is now cached and invalidated by
the writes that move it, and the window stops refreshing while it is hidden, which for a tray app is
nearly always: 39 KB/s and twice a minute after.

If you add anything to `Hub.status()`, that is the constraint to respect — it is on a two-second loop
whenever somebody has the window open.

## Keeping the link alive

WhatsApp deregisters a linked device left offline for roughly a fortnight. The status pane shows how
long since WhatsApp last spoke to us and warns before that matters; running the app once a week is
enough.

## When the link breaks

WhatsApp ends a link when the account is banned, when somebody unlinks the device from the phone, or
after that fortnight offline. Recovery is automatic on this side and needs one thing from a person:

    whatsappcli status                          # loggedIn false, needsPairing true, and why
    whatsappcli pair --phone 1555xxxxxxx       # then enter the code on the phone

Nothing has to be reset by hand for that to work, and this is the whole reason the feature exists.
(The rest of this section is about the connector up to 0.3.16; today's does the same.) When WhatsApp removes a device, whatsmeow deletes it locally itself: `Store.Delete` nils the JID,
sets `Deleted`, and swaps every sub-store for one that answers `ErrDeviceDeleted`. The `Client` built
at startup keeps pointing at that corpse, `Connect` refuses on the flag before doing anything, and
pairing — the one command that has to work in exactly this situation — fails with *invalid use of
deleted device* for the life of the process. Measured here: the app sat in that state for two days
and only killing it cleared it.

There is no reviving a deleted device, so the connector builds a fresh one. It holds its client
behind an atomic pointer for that reason, and on `events.LoggedOut` it disconnects the old client,
drops the dead device and swaps in a new one without being asked — there is nothing left to protect
by then, and every command fails until a fresh device exists. `pair` re-arms on the way in too, so
that command can never be the one blocked by this.

`whatsappcli logout` is the deliberate version, for dropping a link that still works. It tries the
server unlink first and forgets the device locally whether or not the server answers, because
refusing to forget because a banned account will not reply is how a session gets stuck in the first
place. It needs a write approval, and `--local` skips the server call outright.

The window says all of this in words: the status pane reads `NOT PAIRED — <reason>, <how long> ago`,
a banner appears, and the tray says it once when it happens — the window is hidden nearly all the
time, which is how two days passed without anyone noticing.

Two things a re-pair does **not** cost. The journal and the index are a separate store and survive
it untouched. And the full history sync that follows does not rewrite the journal: a message already
recorded keeps its existing line and offset, so a relogin no longer doubles the truth-store.

## Building

    bash ci/build-cobalt.sh           # our copy of Cobalt, from the commit in connector-cobalt/cobalt.commit; once, ten minutes or more
    mvn package -DskipTests           # the app and the command line

JDK 25 and Maven; on Windows the first line runs in Git Bash.

`connector/` is the connector in Go that the app had up to 0.3.16. It is kept to compare with and is not part of the app.

## On a Mac

**Status, said plainly: Mac testing is poor.** It runs on GitHub's Apple-silicon CI runner (macOS 26 since 0.3.0; macOS 14 before) and 0.1.0 was installed once on a real MacBook (macOS 26), where windows did not come to the front by themselves. It is a preview; what has not been tried on a Mac is listed under *Get it*. `release.ps1` builds the Mac programs on Windows with the rest of the release; the "Mac" workflow (Actions tab, manual) only tests. It builds them on GitHub's Apple-silicon runner, installs over a copy of what the earlier preview left, starts the installed app on a scratch home, and checks the caller check, two numbers, the windows, start at logon, an update from one version to the next, a reinstall over the running app and a start as an app bundle; screenshots are kept with the run. What only a person at a Mac can tell: see "First things a Mac user meets" below.

What differs from Windows:

- Start at logon is a LaunchAgent, `~/Library/LaunchAgents/io.github.chatsgate.whatsappfx.plist`, which runs the
  installed program with `--background`. Turning it on writes the file and launchd reads it at the next login;
  it is listed under System Settings, General, Login Items.
- The program behind a `whatsappcli` connection is found by walking the macOS process table for the socket,
  as on Windows by the TCP table; macOS only lets a process look at its own user's, which is the case here.
  If it ever cannot be found, the command is refused rather than allowed.
- `daemon.json`, which holds the loopback token, is written readable by its owner only.
- The official WhatsApp app is opened with `open whatsapp://` and ended through its process, as
  `/Applications/WhatsApp.app/Contents/MacOS/WhatsApp`. Where its sound files are on a Mac was not checked, so
  the Sounds section above has no Mac recipe yet; your own `sound.wav` and `ring.wav` work the same.

To build the Mac programs from any machine (Maven downloads the native bundle, so the build machine's own system
does not matter):

    mvn clean package -DskipTests -Pmac-aarch64 -Djrexe

`ui/target/jr/macos/` and `cli/target/jr/macos/` then hold the programs. Intel Macs are not built.


not part of this change.

## Long-running work: jobs

Anything that can take a while — the attachment backfill today, more later — returns a job id straight
away rather than holding the connection open:

    whatsappcli fetch                       -> {"job":"media-backfill-...","queued":123,"total":123}
    whatsappcli job media-backfill-...      -> state, done/total, failed, skipped, bytes, eta
    whatsappcli job media-backfill-... --wait
    whatsappcli jobs

`--wait` polls and draws a progress line on **stderr**, so stdout still pipes clean JSON. The job record
lives in the index, not in memory: a dropped call or a restarted app does not lose it, and a job left
running by a killed process is marked `interrupted` on the next start rather than lying about being
alive. ETA is reported only where the total is genuinely known.

## Read-only SQL

    whatsappcli query "select mediaState, count(*) as n from WaMessage where mediaKind is not null group by mediaState"

SELECT and MATCH only. The typed verbs are the contract and stay the normal route; this is for the
questions they do not anticipate.

### The listing verbs do not print the stored column names

    whatsappcli columns                 # every type: what is stored, what is renamed, what is derived
    whatsappcli columns --type WaChat

A listing returns a presentation view and `query` returns storage, and until this was fixed nothing
said so. The message id is stored as `msgId` and every listing prints it as `id`, so a header copied
out of `messages` into SQL asked for a property that does not exist — and a missing property is
answered with a **column of nulls, not an error**. Measured before the fix: `select id, ts, text from
WaMessage` gave three rows with an empty id, and `where id = '<a real id>'` gave none at all, which
reads as *the message is not there*. That is not an engine bug and has nothing to do with
`arcadedb#6565`; documents are sparse and a missing field has to be legal.

`query` now resolves a printed name to the stored one before running, hands the column back under the
name you asked for, and says on stderr what it did. `WaJob.id` is a real stored property, so the
substitution is gated on the types the statement actually names and never fires there. Quoted text is
stepped over, so a search for a message containing the word *id* is untouched.

Where a printed column is derived rather than renamed there is nothing to rewrite, and the note
carries the query that produces it instead. The traps, all of which `columns` lists:

- `id` → stored as `msgId`; also the `--id` of `react`, `star`, `reply`, `fetch`
- `unread` → stored as `unreadCount`
- `name` on `WaContact` → not stored at all; the first non-blank of `fullName`, `businessName`, `pushName`, `firstName`
- `lastMsgTs` and `msgCount` on `WaChat` → stored, and **0 and empty on every row**, so they look like
  an answer. `chats` derives both from the messages: `select chat, max(ts), count(*) from WaMessage group by chat`

`ALIASES` in `Columns` is the single definition of the rename: `Queries` reads the same table when it
builds a listing, so the output and the map of it cannot drift. Every field name in that table comes
from the generated `$` constants — `WaMessage.$msgId`, `WaChat.$unreadCount` — so renaming a field in
the model is a compile error rather than a catalogue that quietly starts lying.

## Licence

- **The app and the command line**: Apache-2.0, see `LICENSE`.
- **Cobalt**, inside the app: MIT, Copyright (c) 2021 Alessandro Autiero, as are his libraries it uses. This and the other notices of that part are in the app as `connector-cobalt/src/main/resources/chatsgate/whatsappfx/cobalt/LICENSES.txt`.
- **`connector/`**, no longer part of the app: GPL-3.0, see `connector/LICENSE`. **`session-bridge`**, a separate download only for going back: built with whatsmeow (MPL-2.0) and go.mau.fi/libsignal (GPL-3.0), so it is distributed under the GPL-3.0; its source is `tools/session-bridge` in [our copy of Cobalt](https://github.com/chatsgate/cobalt).
- **Fonts**: the app bundles Roboto (Regular, Bold, Italic and Bold Italic, unchanged), Apache-2.0, from github.com/googlefonts/roboto-3-classic; see `ui/src/main/resources/chatsgate/whatsappfx/ui/fonts/ROBOTO-LICENSE.txt`.
- **Emoji**: `emoji-32.png` is the 32 px sheet of Noto Emoji images by Google, unchanged, Apache-2.0; `emoji.tsv` is made from emoji-data by Cal Henderson, MIT. See `ui/src/main/resources/chatsgate/whatsappfx/ui/emoji/EMOJI-LICENSE.txt`.
- **WebP pictures** are read with TwelveMonkeys ImageIO (`com.twelvemonkeys.imageio:imageio-webp`), BSD-3-Clause.
- **Voice messages** are encoded with Concentus (`com.plasmoverse:concentus`), a pure Java port of the Opus codec (libopus 1.1.2), BSD-3-Clause; see `ui/src/main/resources/chatsgate/whatsappfx/ui/voice/CONCENTUS-LICENSE.txt`.
- **App icon**: the handset in the icon is the "whatsapp" glyph of Font Awesome Free 6.5.2 (fontawesome.com), licensed CC BY 4.0, Copyright 2024 Fonticons, Inc.; the ring around it is redrawn as a plain circle. `ui/icons/MakeIcons.java` draws every size and every account colour. The icon is not WhatsApp's logo, and this project is not affiliated with WhatsApp.

## Sending files and pictures

In a chat, **F6** (or the paperclip) chooses files; you can also **paste** a screenshot or copied files (Ctrl+V, Cmd+V on a Mac), or **drop** files on the chat. A small card above the write box shows what will go: a thumbnail for one picture, the names otherwise. **Enter** sends, **Esc** cancels, and whatever is in the write box goes as the caption of the first. Pictures go as pictures, everything else as a document. The phone icon in the chat header places a voice call (see "Voice calls on the PC" above); the video button stays struck through.

**Voice messages.** When the write box is empty, its right end is a microphone: click it (or press **Shift+F3**) and speak. The microphone opens only then (the one set for calls, else the system default); the box shows a red dot, the time and the level. **Enter** (or the send arrow) sends it as a WhatsApp voice message, with its length and the bars WhatsApp draws, as a reply when you were replying; **Esc** (or the bin) deletes it. Under a second is not sent; at 15 minutes it stops and waits. If it cannot be sent it stays on the box: Enter tries again, Esc deletes it. The recording is kept only until it is sent or deleted. Opening another chat or closing the window deletes it. This is not the writer's **F3** dictation, which types what you say into the box.

### First things a Mac user meets

- **F-keys are media keys on a Mac laptop.** The whole window is driven by F1 to F12; hold **Fn**, or turn on System Settings, Keyboard, "Use F1, F2, etc. keys as standard function keys". Every key on the bottom row is also a button you can click.
- **Install with curl, not a browser.** A file downloaded in a browser carries a quarantine flag and Gatekeeper refuses to open it ("cannot be opened because the developer cannot be verified"). `curl -L -o <file> <url>` leaves no flag. The app is signed ad hoc, not notarised.
- **Notifications.** New messages show as WhatsappFx's own cards (windows on top of the others), which need no permission. They do not appear over a full-screen app. The few system notifications (link lost) come through macOS's notification centre and need notifications allowed for WhatsappFx in System Settings, Notifications.
- **No menu-bar icon?** On a Mac with a notch the menu bar can hide it. Click the Dock icon: it asks which number to open. The app keeps running with no window open; quit it with Cmd+Q, the tray menu, or `whatsappcli quit`.
- **Software rendering in a VM.** In a virtual machine without a Metal GPU, JavaFX can crash at start with `NSInvalidArgumentException ... newArgumentEncoderWithLayout`; start with `-Dprism.order=sw`.

## Contact names from Google

WhatsappFx can show the names from your Google address books instead of bare numbers. It is not a registered Google app, so you bring your own OAuth client; it is free and takes about five minutes:

1. In the Google Cloud console (console.cloud.google.com), create a project (any name).
2. APIs and Services, Library: enable the **People API**.
3. APIs and Services, OAuth consent screen: External; fill in the app name and your address; leave it in Testing and add every Google account you will connect under Test users.
4. Data access (scopes): add `.../auth/contacts.readonly` and `.../auth/userinfo.email`, and `.../auth/contacts.other.readonly` if you also want people you only emailed.
5. Credentials, Create credentials, OAuth client ID, application type **Desktop app**; download its JSON.
6. In WhatsappFx: Settings, Google contacts, **F2** chooses that file (a copy is kept in the app's folder), **F4** adds an account: the browser opens, you approve, and the tab says "Connected".

In Testing, Google shows an "unverified app" warning (Advanced, continue) and ends the sign-in after 7 days, so add the account again then; moving the consent screen to "In production" (still unverified, for your own use) avoids that. Several accounts can be added; the first one added wins when two have the same number, and saved contacts beat "other contacts". Numbers saved without a country code need your calling code (**F9**). A name is chosen in this order: Google, your WhatsApp saved name, the person's own name (shown with `~`), the number. The sign-in is kept sealed with the app's session key (Windows data protection, the macOS Keychain) and never logged; removing an account deletes its cached contacts.
