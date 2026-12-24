# meowcaller, patched copy

A copy of github.com/purpshell/meowcaller at 27a3c6b18657 (v0.0.0-20260811012811), MIT, see LICENSE: the last version on upstream whatsmeow. `connector/go.mod` points at it with `replace`. Left out: the command lines, examples, diagnostics extension, data sheets, and the tests of the parts that are not touched here with their data.

Copied from upstream, in this order:

- 06804111 relay: the media channel is unordered and nothing is sent again
- c6f4ce28 late and double audio packets are dropped before decoding
- 365da858 a sequence number far behind is a restarted stream, not a late packet (corrects c6f4ce28)
- e56e5b73 the encoder's tables are built once (same output)
- f7da354f a call whose media loop dies is ended and the other side told (its test is adapted: no socket hook here)

Ours, not upstream:

- audio_stats.go and its test, `Call.AudioStats`, with the lines that feed it in engine_media.go, audio_playout.go and livecall.go
- send_pace.go and its test, used by the send loop in engine_media.go: a beat missed on a busy PC is made up for, where a ticker skips it
- loss_path_test.go: two engines over a line that loses packets

To move to a newer upstream version: copy it over, apply what is ours, and look at the whatsmeow it wants.
