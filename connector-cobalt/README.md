# A connector in Java, on Cobalt (experiment, not in any release)

It reads the same commands and writes the same lines as the Go connector in `connector/`, so that one can take the other's place. The app starts it only for a number whose session was moved to it by hand (`Move`), and only where it was installed by hand. No release carries it. It needs a patched build of Cobalt that is not published.

- `src/main/resources/.../messages.desc`: WhatsApp's description of its messages, taken from the generated code of whatsmeow (MPL-2.0). With it `message.body` is the same JSON as the Go connector's.
- Tests (`TryBoth`, `TryHistory`, `TryDrops`, `TryLinks`, `TryMedia`, `TryRestart`, `TryMove`, `TrySend`) run both connectors against a small invented WhatsApp on this PC, with invented people, and compare their lines.
- `TrySend` compares what the server sees of a message (address, tokens, questions asked for it); `TrySize` measures memory and start.
- `Move` hands the linked device of a number from the Go connector to this one and back, without linking again; `TryMove` rehearses it.
- Done: linking by code or by phone number, logout, a link removed by the phone, lost connections, bans, a refused version number, messages (private, group), text, reply, reaction, edit, delete, receipts, groups and members, contacts, pins, read marks, stars, lists, contact names, history (at linking and on request), files (fetch, send, asked for again), forward, profile pictures, calls between two people by voice (`Talks`, `Talk`, `CallSound`), with `--calls=live` only. Missing: video, group calls.
- `TryRetry`: messages that could not be read (a lost session, a sudden stop right after calls) arrive in the end, and only the device that asked is sent them again. `TryTogether` measures two numbers in one Java.
- `TryCalls` compares what the app hears of calls. `TryTalk` lets two connectors phone each other over the invented WhatsApp and a relay on this PC (Go with Go, then each way with Java, then Java with Java) and measures what each side hears; `TrySound` tests the way of the sound alone.
