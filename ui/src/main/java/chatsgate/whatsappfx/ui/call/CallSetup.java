package chatsgate.whatsappfx.ui.call;

import chatsgate.whatsappfx.core.Config;
import chatsgate.whatsappfx.daemon.CallVocabulary;
import chatsgate.whatsappfx.daemon.Hub;
import chatsgate.whatsappfx.daemon.call.CallSession;
import chatsgate.whatsappfx.daemon.call.QuietTest;
import chatsgate.whatsappfx.daemon.transcribe.CallTranscription;
import chatsgate.whatsappfx.daemon.transcribe.TranscriptLine;
import chatsgate.whatsappfx.ui.chat.ChatWindow;
import chatsgate.whatsappfx.ui.chat.Portrait;
import javafx.scene.Node;
import javafx.scene.paint.Color;

import module java.base;

/**
 * What a call window is made from, apart from the call itself: who, the number's colour, the faces, the transcription feed (made
 * with the window's line sink), the recorded audio, and whether correcting the transcript is allowed. The app fills it from a
 * number ({@link CallWindow#show(chatsgate.whatsappfx.daemon.Hub, String, chatsgate.whatsappfx.daemon.call.CallSession)}); previews
 * fill it with stand-ins. {@link LiveFeed} is the one line that connects the transcription pipeline.
 */
final class CallSetup {

    /** {@code who} is the name as the window draws it (no emoji, see {@link Names}); {@code full} is the contact's name as saved. */
    final String who, full, colour;
    Supplier<String> title;
    Runnable openChat = () -> {};
    DoubleFunction<Node> face;
    BiFunction<Boolean, Double, Node> avatars;
    Function<Consumer<TranscriptLine>, TranscriptFeed> feeds;
    CallAudio audio = CallAudio.NONE;
    boolean allowEdit;
    /** A quiet test call (PRP 002Q): no ringing tone, should a person open its window. */
    BooleanSupplier quiet = () -> false;
    /** Null in previews with no number behind them: files then open with the system's program. */
    Config config;

    CallSetup(String who, String colour) {
        this.full = who;
        this.who = Names.plain(who);
        this.colour = colour;
        title = () -> full + "  ·  call";
        face = s -> Faces.initial(this.who, Faces.THEM, s);
        avatars = (me, s) -> me ? Faces.initial("Me", Color.web(colour), s) : Faces.initial(this.who, Faces.THEM, s);
    }

    /** The real thing for a call of a number: its colour and title, the profile picture, Deepgram and Groq, the recorded audio. */
    static CallSetup of(Hub hub, String who, CallSession s, boolean edit) {
        return new CallSetup(who, hub.colour()).quiet(() -> QuietTest.covers(hub, s.peer()) || QuietTest.covers(hub, s.chat()))
                .chat(() -> ChatWindow.show(hub, s.chat()))
                .title(() -> who + "  ·  call  ·  " + hub.title())
                .faces(size -> Portrait.of(hub, s.chat(), size), (me, size) -> me ? Faces.initial("Me", Color.web(hub.colour()), size) : Portrait.of(hub, s.chat(), size))
                .feeds(sink -> new LiveFeed(new CallTranscription(hub.config, s, who, sink, CallVocabulary.frequent(hub))))
                .audio(new RecordedAudio(hub, s)).edit(edit).config(hub.config);
    }

    CallSetup chat(Runnable r) { openChat = r; return this; }
    CallSetup title(Supplier<String> t) { title = t; return this; }
    CallSetup faces(DoubleFunction<Node> big, BiFunction<Boolean, Double, Node> small) { face = big; avatars = small; return this; }
    CallSetup feeds(Function<Consumer<TranscriptLine>, TranscriptFeed> f) { feeds = f; return this; }
    CallSetup audio(CallAudio a) { audio = a; return this; }
    CallSetup config(Config c) { config = c; return this; }
    CallSetup quiet(BooleanSupplier q) { quiet = q; return this; }
    CallSetup edit(boolean on) { allowEdit = on; return this; }
}
