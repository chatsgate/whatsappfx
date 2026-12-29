package chatsgate.whatsappfx.ui.call;

import chatsgate.whatsappfx.ui.Tips;
import chatsgate.whatsappfx.ui.Keys;
import chatsgate.whatsappfx.daemon.transcribe.KeyFiles;
import chatsgate.whatsappfx.ui.KeyHelp;
import chatsgate.whatsappfx.core.Log;
import chatsgate.whatsappfx.daemon.Hub;
import chatsgate.whatsappfx.daemon.call.*;
import chatsgate.whatsappfx.daemon.transcribe.TranscriptLine;
import chatsgate.whatsappfx.ui.Look;
import chatsgate.whatsappfx.ui.Sound;
import javafx.animation.*;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.util.Duration;

import module java.base;

/**
 * The window of a call answered or placed here. With transcription it is the transcript of both people, live (layout B: one stream,
 * a bracket round talking at once), under a slim header with the privacy indicator; without it, WhatsApp's small call window. F2
 * mutes, F4 hangs up, F6 turns the transcript off or on, F5 opens the chat, Esc minimises; closing it hangs up. After the call it
 * stays open while it holds a transcript (where it is saved, a count, open, copy, edit, delete the audio), otherwise it closes.
 */
public final class CallWindow {

    static final Map<String, CallWindow> OPEN = new ConcurrentHashMap<>();
    static final double CLOSE_AFTER_S = 3, W = 460, H = 720, CLASSIC_W = 360, CLASSIC_H = 540;

    static String key(CallSession s) { return s.callId() + "|" + s.chat(); }

    final CallSession session;
    private final java.util.function.Consumer<CallSession> changed = x -> Platform.runLater(this::refresh);
    final CallSetup setup;
    final Stage stage = new Stage();
    final TranscriptModel model;
    final StreamContext ctx;
    final StreamView view = new StreamView();
    final CallHeader header;
    final CallLayout layout;
    final CallButtons buttons;
    final CallKeys keys = new CallKeys();
    final Banner banner = new Banner();
    final EmptyState empty;
    final Toast toast = new Toast();
    final PrivacyPop pop = new PrivacyPop();
    final EndedPanel endedPanel = new EndedPanel();
    final EditMode edit;
    final FindBar find;
    final Corrections corrections = new Corrections();
    final Timeline tick = new Timeline(new KeyFrame(Duration.seconds(1), e -> refresh()));
    final Timeline meters = new Timeline(new KeyFrame(Duration.millis(100), e -> drawMeters()));
    final Queue<TranscriptLine> incoming = new ConcurrentLinkedQueue<>();
    final AtomicBoolean drawing = new AtomicBoolean();
    final CallTrack track = new CallTrack(this);
    final CallEnd end = new CallEnd(this);
    final CallActions act = new CallActions(this);
    final PcmTap levels;
    TranscriptFeed feed;
    boolean transcriptLayout;
    /** The window is gone. Nothing is drawn after that: an animation started now would run for ever, and JavaFX keeps whatever a running one draws on. */
    boolean closed;
    Indicator indicator = Indicator.NONE;
    final long opened = System.currentTimeMillis();

    /** This number's window for the call, opened or brought forward. FX thread. */
    public static CallWindow show(Hub hub, String who, CallSession s) {
        var w = OPEN.get(key(s));
        if (w == null) {
            w = new CallWindow(CallSetup.of(hub, who, s, hub.config.transcriptCorrections()), s);
            Look.dress(hub, w.stage, w.stage.getScene().getRoot(), w::title, true);
        }
        w.present();
        Log.info("call " + s.callId() + " (" + hub.account + "): call window shown, " + s.phase().name().toLowerCase(Locale.ROOT));
        return w;
    }

    /** As above with no number behind it: previews and tests give the colour, and no transcription. FX thread. */
    public static CallWindow show(String who, String colour, CallSession s, Runnable openChat) { return open(new CallSetup(who, colour).chat(openChat), s); }

    /** A window made from {@code setup}: previews give a scripted feed. FX thread. */
    static CallWindow open(CallSetup setup, CallSession s) {
        var w = OPEN.get(key(s));
        if (w == null) {
            w = new CallWindow(setup, s);
            w.stage.getScene().getRoot().setStyle(chatsgate.whatsappfx.ui.theme.Theme.css(setup.colour));
            w.stage.setTitle(w.title());
        }
        w.present();
        return w;
    }

    CallWindow(CallSetup setup, CallSession s) {
        this.setup = setup;
        session = s;
        OPEN.put(key(s), this);
        model = new TranscriptModel(setup.who);
        ctx = new StreamContext(setup.who, setup.avatars);
        header = new CallHeader(setup.who, setup.face);
        layout = new CallLayout(header, setup.face);
        empty = new EmptyState(setup.who, setup.avatars);
        empty.keys.setOnAction(e -> manageKeys());
        buttons = new CallButtons(act::mute, act::transcription, s::hangup);
        edit = new EditMode(setup.allowEdit, model, view, ctx, this::draw, id -> act.corrected());
        find = new FindBar(model, ctx, view, this::draw, act::copy);
        view.clicks = (id, word) -> { if (setup.allowEdit) edit.open(id, word); };
        header.transcribing.node.setOnMouseClicked(e -> act.pop());
        layout.transcribing.node.setOnMouseClicked(e -> act.pop());
        StackPane.setAlignment(view.follow.pill, Pos.BOTTOM_CENTER);
        StackPane.setAlignment(toast.node, Pos.BOTTOM_CENTER);
        StackPane.setAlignment(pop.node, Pos.TOP_RIGHT);
        StackPane.setMargin(view.follow.pill, new javafx.geometry.Insets(0, 0, 12, 0));
        StackPane.setMargin(toast.node, new javafx.geometry.Insets(0, 0, 58, 0));
        StackPane.setMargin(pop.node, new javafx.geometry.Insets(8, 10, 0, 10));
        CallWindowKeys.bind(this);
        feed = setup.feeds == null ? null : setup.feeds.apply(this::incoming);
        levels = (id, dir, pcm, t) -> (dir == PcmDirection.LOCAL ? empty.me : empty.them).level(LevelMeter.rms(pcm));
        s.addTap(levels);
        if (s.video()) model.note(0, "Video comes later: this window shows the sound and the transcript only", true);
        var on = feed != null && feed.on();
        transcriptLayout = on;
        var scene = new Scene(Look.bar(stage, layout.root, false), on ? CallActions.SIZE[0] : CLASSIC_W, (on ? CallActions.SIZE[1] : CLASSIC_H) + 12);
        scene.getStylesheets().setAll(chatsgate.whatsappfx.ui.theme.Scale.sheets("call/call.css"));
        scene.addEventFilter(KeyEvent.KEY_PRESSED, e -> CallWindowKeys.key(this, e));
        Keys.watch(stage, () -> { Keys.sweep(scene.getRoot()); refresh(); });
        scene.widthProperty().addListener((o, was, now) -> arrange());
        stage.setScene(scene);
        stage.setMinWidth(320);
        stage.setMinHeight(440);
        stage.widthProperty().addListener((o, was, now) -> act.remember());
        stage.heightProperty().addListener((o, was, now) -> act.remember());
        stage.setOnCloseRequest(e -> { if (s.phase().live()) s.hangup(); });
        stage.setOnHidden(e -> {
            closed = true;
            tick.stop();
            ringback(false);
            meters.stop();
            end.closed();
            toast.hide.stop();
            view.bubbles.values().forEach(Bubble::stop);
            header.transcribing.pulse.stop();
            layout.transcribing.pulse.stop();
            s.removeTap(levels);
            s.offChange(changed);
            OPEN.remove(key(s), this);
        });
        tick.setCycleCount(Animation.INDEFINITE);
        meters.setCycleCount(Animation.INDEFINITE);
        s.onChange(changed);
        arrange();
        refresh();
    }

    void drawMeters() { empty.draw(); }

    void manageKeys() { KeyHelp.manage(stage, KeyFiles.folder(chatsgate.whatsappfx.core.Config.load()), () -> {}); }

    void present() {
        stage.show();
        stage.setIconified(false);
        stage.toFront();
    }

    String title() { return (indicator.live ? "● Transcribing  ·  " : "") + setup.title.get(); }

    /** Any thread: a line of the transcript, new or changed. */
    void incoming(TranscriptLine l) {
        incoming.add(l);
        if (drawing.compareAndSet(false, true)) Platform.runLater(this::drain);
    }

    void drain() {
        drawing.set(false);
        var now = System.currentTimeMillis();
        for (TranscriptLine l; (l = incoming.poll()) != null; ) model.apply(l, now);
        if (!model.lines.isEmpty()) session.removeTap(levels);
        if (!model.lines.isEmpty() && !transcriptLayout) refresh();
        draw();
    }

    long zero() { return session.activeSince() > 0 ? session.activeSince() : opened; }

    /** FX thread: the stream drawn again from the model. */
    void draw() {
        if (closed) return;
        var now = System.currentTimeMillis();
        ctx.nowMs = now;
        ctx.zeroMs = zero();
        ctx.now = ((end.at > 0 ? end.at : now) - ctx.zeroMs) / 1000.0;
        ctx.enhancing = feed != null && feed.enhancing();
        ctx.narrow = layout.mode == LayoutMode.NARROW;
        ctx.wide = layout.mode == LayoutMode.WIDE;
        view.render(model, ctx);
        var text = !model.lines.isEmpty() || !model.notes.isEmpty();
        var main = text ? view.pane : empty.node;
        if (layout.center.getChildren().isEmpty() || layout.center.getChildren().getFirst() != main)
            layout.center.getChildren().setAll(main, view.follow.pill, toast.node, pop.node);
        if (text && meters.getStatus() == Animation.Status.RUNNING) meters.stop();
    }

    private Sound.Ring ringback;

    /** Heard only while the called person's phone rings: gone the moment they pick up, decline, or the call ends. */
    private void ringback(boolean on) {
        if (on == (ringback != null)) return;
        if (on) ringback = Sound.ringback();
        else { ringback.stop(); ringback = null; }
    }

    /** FX thread: everything that follows the call's state; also every second while it lasts. */
    void refresh() {
        if (closed) return;
        var phase = session.phase();
        ringback(phase == CallPhase.RINGING && stage.isShowing() && !setup.quiet.getAsBoolean());
        if (phase == CallPhase.ENDED && end.at == 0) end.ended();
        var on = feed != null && feed.on() && phase.live();
        track.follow(phase, on);
        if (on || !model.lines.isEmpty()) transcriptLayout = true;
        header.status.setText(CallStatus.of(session, phase == CallPhase.ENDED ? end.at : System.currentTimeMillis()));
        buttons.show(session.muted(), on, feed != null && phase.live());
        indicator = WindowState.indicator(phase, feed, on, !model.lines.isEmpty());
        var narrow = layout.mode == LayoutMode.NARROW;
        for (var p : new Pill[]{header.transcribing, layout.transcribing})
            p.set(indicator.text(setup.who, narrow), indicator.style, indicator.dot, indicator.dot && phase.live());
        var audio = setup.audio.recording() && phase == CallPhase.ACTIVE;
        CallHeader.audio(header.transcribing, header.audio, audio, narrow);
        CallHeader.audio(layout.transcribing, layout.audio, audio, false);
        banner.show(on && phase == CallPhase.ACTIVE, on ? feed.engine() : LiveEngine.CLOUD, on ? feed.trouble() : null, on && feed.enhancing(), setup.audio.recording());
        emptyState(phase, on);
        arrange();
        CallWindowKeys.row(this, phase, on);
        stage.setTitle(title());
        if (phase == CallPhase.ENDED) end.show();
        if (phase == CallPhase.ACTIVE && tick.getStatus() != Animation.Status.RUNNING) tick.play();
        if (model.lines.values().stream().anyMatch(l -> l.partial() || l.finalAt > System.currentTimeMillis() - 13_000 || l.changedUntil > System.currentTimeMillis() - 1500)) draw();
    }

    void emptyState(CallPhase phase, boolean on) {
        var kind = feed != null && !on && feed.problem() != null ? EmptyKind.UNAVAILABLE : !on ? EmptyKind.OFF
                : switch (phase) { case CALLING, RINGING -> EmptyKind.RINGING; case CONNECTING -> EmptyKind.CONNECTING; default -> EmptyKind.LISTENING; };
        if (kind != empty.kind) empty.show(kind, setup.who, feed == null ? null : feed.problem());
        var listen = kind == EmptyKind.LISTENING && model.lines.isEmpty() && phase == CallPhase.ACTIVE;
        if (listen && meters.getStatus() != Animation.Status.RUNNING) meters.play();
        if (!listen) meters.stop();
    }

    /** Lays the window out for its width and state; a call that starts being transcribed grows to the transcript size. */
    void arrange() {
        var scene = stage.getScene();
        if (scene == null) return;
        var mode = LayoutMode.of(transcriptLayout, scene.getWidth());
        var ended = end.showing;
        if (mode == layout.mode && ended == layout.ended) return;
        var was = layout.mode;
        var tools = CallWindowKeys.tools(this);
        var top = mode == LayoutMode.WIDE ? new javafx.scene.Node[]{tools, banner.node, edit.strip, find.node} : new javafx.scene.Node[]{banner.node, edit.strip, find.node};
        layout.arrange(mode, ended, top, ended ? endedPanel.actions : buttons.node, keys.bar, endedPanel.summary);
        buttons.arrange(mode == LayoutMode.CLASSIC ? 56 : mode == LayoutMode.NARROW ? 40 : 46, mode != LayoutMode.NARROW, mode == LayoutMode.WIDE);
        if (was == LayoutMode.CLASSIC && mode != LayoutMode.CLASSIC) {
            if (stage.getWidth() < CallActions.SIZE[0]) stage.setWidth(CallActions.SIZE[0]);
            if (stage.getHeight() < CallActions.SIZE[1]) stage.setHeight(CallActions.SIZE[1]);
        }
        draw();
        if (stage.isShowing()) refresh();
    }
}
