package chatsgate.whatsappfx.cli;

import com.google.gson.JsonObject;
import jarrunner.jr.apputils.Updater;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;
import chatsgate.whatsappfx.wire.DaemonClient;
import chatsgate.whatsappfx.wire.SoundImport;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static chatsgate.whatsappfx.cli.Out.call;
import static chatsgate.whatsappfx.cli.Out.emit;

/**
 * Agentic access to WhatsApp. Every command needs a person to approve the calling program once, in the app's window.
 *
 * <p>Every listing prints TSV by default and JSON on request, so a result pipes into a spreadsheet
 * or into another tool without an intermediate parser.
 */
@Command(name = "whatsappcli", mixinStandardHelpOptions = true, versionProvider = WaCli.Ver.class,
        usageHelpWidth = 100,
        header = {
                "Read and act on WhatsApp through the running WhatsappFx app.",
                ""
        },
        description = {
                "The WhatsappFx app must be running: it holds the index, the WhatsApp session and the",
                "approval window. Start it with 'whatsappfx', check with 'status', stop it with 'quit'.",
                "",
                "ADDRESSING. Every chat is named by a JID, and there are three shapes:",
                "  1555xxxxxxx@s.whatsapp.net   a person, by phone number",
                "  12345678901234@lid            the same person, by linked-device id",
                "  1203634xxxxxxxxxxx@g.us       a group",
                "One person can have BOTH a @lid and an @s.whatsapp.net jid. 'chats' lists them as ONE row:",
                "'jid' is the @lid, 'also' the other address, and its figures are of both. Either address may",
                "be given to any command: it reads both, and acts on a message under the address it is stored",
                "under. In 'messages' and 'media' the 'chat' column is that address, so it can differ by row.",
                "'query' reads the stored rows, which stay as they came, each under its own address.",
                "Find a jid with: chats --contains <part of a name>",
                "",
                "SEVERAL NUMBERS. WhatsappFx can hold several linked phone numbers, each with its own window, name and colour.",
                "Every command is for ONE of them: --account <short name|name|phone number> (or the variable",
                "WHATSAPPFX_ACCOUNT). With one number the flag is optional; with several, a command without it is refused and the reply lists them, like cdpg and its profiles. 'accounts' lists them (no approval); 'account-add', 'account-set' and",
                "'account-remove' change the list. 'account-add --archive' adds an IMPORTED ARCHIVE: a number never linked,",
                "holding another phone's history read from its backup with 'import-backup' (read and search it like any",
                "number; nothing can be sent from it). A chat id (JID) and a message id belong to one number: the same person",
                "is a different chat under each number. An approval is for one number: using a second asks again.",
                "",
                "TWO RESPONSE SHAPES, so nothing has to be guessed:",
                "  most verbs answer immediately with their result;",
                "  'fetch' and 'reindex' return {\"job\":\"...\"} at once — poll it with 'job <id>',",
                "  or block and watch progress with 'job <id> --wait' (progress on stderr, so stdout",
                "  still pipes clean).",
                "",
                "OUTPUT. Listings print TSV with a header row by default and JSON with --json, so a",
                "result goes into a spreadsheet or another tool without a parser. When a listing returns",
                "exactly as many rows as its --limit, it says so on stderr — that is a truncated answer,",
                "not a complete one. Raise --limit or narrow the query.",
                "",
                "APPROVAL. The first command a program runs makes the app show a green window naming that program, the",
                "programs above it (the terminal, the agent) and what it asks. There are four tiers: LIST (names of chats",
                "and contacts, status), READ (messages, one chat or every chat), SEND (new messages and reactions, and",
                "edit and delete of your own messages, in ONE chat; it also reads there) and CONTROL (stop the app, link or",
                "unlink, policy.set). A person approves with F2 or refuses with Esc, and the command waits for the answer.",
                "An approval is for one linked number, ends when that program closes or at its time (a SEND to one person",
                "30 minutes and 20 messages, to yourself 4 hours, a group 4 hours; reading one chat 4 hours, every chat 1 hour),",
                "and survives Windows being locked. 'lock' revokes every approval.",
                "",
                "A group, a channel, status or a broadcast list is approved separately from a single chat, in plainer words,",
                "because many people see what is sent there. DRAFTS: `send --chat <jid> --text ... --draft` sends nothing to that",
                "chat: it puts a WhatsApp link in your own chat that opens that chat with the text ready (for a group, or a chat",
                "with no known number, the link opens WhatsApp and you pick the chat), and you send it by hand on the phone. The",
                "text is also written out in that message and put in the chat window's write box.",
                "The tray's Command-line access window has WALLET OPEN: up to four hours with no green window for any request,",
                "still logged and announced. Every allowed request is one line in run/access.log (never the text), and each",
                "send, edit and delete raises a notice.",
                ""
        },
        footer = {
                "",
                "MARKING AND ANSWERING A MESSAGE",
                "  react --chat <jid> --id <msgid>              the configured bot emoji, or --emoji X",
                "  reply --chat <jid> --id <msgid> --text ...   posts a reply quoting that message",
                "  star  --chat <jid> --id <msgid>              private to your own devices",
                "  forward --chat <jid> --id <msgid> [--id ..] --to <jid> [--to ..]   to up to five chats",
                "The chat and the id are the whole address. Who sent it and whether it was yours are read",
                "off the message row, so do NOT pass --sender: getting it wrong does not fail, it builds a",
                "key for a message that does not exist and nothing appears in the chat. Message ids are the",
                "'id' column of 'messages' and 'media'. A reaction is written back onto the row, so",
                "\"which of these have I marked\" is a query.",
                "",
                "A CHAT AS A WHOLE",
                "  chat-state --chat <jid>                      pinned, unread, archived, labels",
                "  pin | unpin | mark-read | mark-unread --chat <jid>",
                "  labels                                       the lists and Business labels",
                "  label-add | label-remove --chat <jid> --label <id|name>",
                "The changes need the SEND approval for that chat. Use the jid that 'chats' shows.",
                "",
                "CALLS",
                "Every call event (offer, accept, terminate, reject) is a message row of type 'call', id",
                "call-<callId>-<state>. An incoming offer raises a tray notification. One-to-one voice calls can",
                "be answered and placed on this PC (on by default; calls = \"off\" in the settings turns it off),",
                "and every such call opens the call window there. Group and video calls: on the phone.",
                "  call-reject --chat <jid> --id <callId|row id>   declines a ringing call (a write)",
                "  call-answer --chat <jid> --id <callId|row id>   answers it here: opens the microphone",
                "  call-place  --chat <jid>                        voice-calls a one-to-one chat (a send)",
                "  call-mute   --chat <jid> --id <callId> [--off]  call-hangup --chat <jid> --id <callId>",
                "  call-audio list | delete ...                    the recordings (transcripts are kept)",
                "  contact-save --chat <jid> --name <name>         save or rename a person on the phone (a write)",
                "  group-info --chat <jid>                         the members of a group and who is an admin",
                "  group-add --chat <jid> <number>...              add people (a write: SEND approval, a notice)",
                "  group-remove --chat <jid> <memberjid>...        remove people (a write: SEND approval, a notice)",
                "  group-create --name <name> <number>...          a new group (CONTROL approval)",
                "  group-leave --chat <jid>                        leave it (SEND approval, a notice)",
                "--own-only on call-answer / call-place refuses unless the other side is another number linked",
                "in this app: for tests between your own numbers.",
                "",
                "SENDING FILES",
                "  send  --chat <jid> --file a.pdf                     one file",
                "  send  --chat <jid> --file a.jpg --file b.jpg ...    each --file is its own message;",
                "                                                      --caption (same option as --text)",
                "                                                      lands on the first file only",
                "  reply --chat <jid> --id <msgid> --file a.pdf        a media reply, quoting that message",
                "A local path is resolved relative to where you run the command, not the daemon. --as",
                "image|video|audio|voice|document|sticker overrides what the file extension suggests;",
                "voice notes and stickers are reachable only through it. Image, video and audio are capped",
                "at WhatsApp's own 16 MB — over that, the error names the size and says to add --as document,",
                "which has no such cap. A jpeg/png/gif gets a thumbnail and dimensions so the bubble and the",
                "chat-list preview render before the file has downloaded; a webp image sends without either,",
                "because nothing in this tool can decode webp. A sent file is filed onto the shared drive",
                "and recorded 'done' immediately, regardless of that chat's attachment policy — see media",
                "'state' below, which then covers outbound files as well as inbound ones.",
                "",
                "ATTACHMENTS are off for every chat by default, because the destination is a shared drive.",
                "  policy --chat <jid> --set on     then:  fetch --chat <jid>      (backfills the history)",
                "Each attachment carries a state:",
                "  none      not fetched — the normal state in a chat whose policy is off",
                "  queued    in the download queue right now; the only state that means work is pending",
                "  done      filed; localPath says where — a file this account sent is filed at once",
                "  expired   gone from WhatsApp's servers, recoverable only from the phone",
                "  failed    worth retrying              toolarge  over maxAttachmentMb in whatsappfx_settings.toml",
                "'fetch --chat X --id Y' downloads one file and ignores the size cap.",
                "Files land under the attachments folder (settings window, F9; default ~\\chatsgate\\whatsappfx\\media)\\<account>\\<chat>\\<year>\\.",
                "",
                "QUERYING BEYOND THE VERBS",
                "  query \"select mediaState, count(*) as n from WaMessage where mediaKind is not null",
                "         group by mediaState\"",
                "SELECT and MATCH only. Types: WaMessage, WaChat, WaContact, WaJob. Put no LIMIT in the",
                "SQL text — use --limit, which is applied on the way out. A LIMIT inside the statement is",
                "answered wrongly by the engine (ArcadeData/arcadedb#6565), which is also why every verb",
                "here is built on SQL rather than on the typed query builder.",
                "",
                "THE LISTING VERBS DO NOT PRINT THE STORED COLUMN NAMES, so a header copied into SQL can",
                "ask for a field that does not exist — and a missing field is answered with a column of",
                "nulls, not with an error. Run 'columns' for the whole map. The ones that bite:",
                "  id           printed by messages/search/media; STORED AS msgId. query rewrites it for",
                "               you and says so, so 'select id, text from WaMessage' now works.",
                "  unread       printed by chats; stored as unreadCount.",
                "  name         printed by contacts; WaContact stores no name — it is the first non-blank",
                "               of fullName, businessName, pushName, firstName.",
                "  lastMsgTs    WaChat.lastMsgTs is real and is 0 on every row, so it looks like an answer",
                "  msgCount     and is not. chats derives both from the messages:",
                "               select chat, max(ts), count(*) from WaMessage group by chat",
                "",
                "FIELDS WORTH KNOWING on WaMessage: account, chat, chatPn, sender, senderPn, msgId,",
                "fromMe, ts (unix seconds), pushName, text, source (live|sent|history|import), mediaKind,",
                "mimetype, filename, size, mediaState, localPath, localSha256, reaction, starred, joff.",
                "  'search' and 'messages --contains' match the text field only.",
                "  'type' is empty on most rows — whatsmeow fills it for live messages only. Do not filter",
                "  on it; use mediaKind for media and text for content. 'protocol' means encryption",
                "  housekeeping, not something a person said.",
                "",
                "EXAMPLES",
                "  whatsappcli chats --contains anna",
                "  whatsappcli messages --chat 1555xxxxxxx@s.whatsapp.net --limit 200 > chat.tsv",
                "  whatsappcli media --state done --json | ...",
                "  whatsappcli fetch --chat <jid> && whatsappcli job <id> --wait",
                "",
                "WHEN THE LINK BREAKS. WhatsApp removes a linked device when the account is banned, when",
                "somebody unlinks it from the phone, or after about a fortnight offline. Nothing has to be",
                "repaired by hand for that: the connector throws the dead device away by itself and",
                "'status' then reports needsPairing true, with logoutReason and logoutAt saying what",
                "happened and when. All that is left is the half only a person can do:",
                "  whatsappcli pair --phone 1555xxxxxxx      then enter the code on the phone",
                "'logout' is the deliberate version of the same thing, for dropping a link that still works.",
                "It needs a write approval; '--local' skips the unlink request for an account that is banned",
                "or offline. A re-pair costs a full history sync, and the journal and index survive it.",
                "",
                "The app can be offline for about a fortnight before WhatsApp deregisters it, so keep",
                "'autostart --set on'. 'status' reports secondsSinceLastEvent for exactly this."
        },
        subcommands = {CommandLine.HelpCommand.class, ImportBackup.class})
public final class WaCli {

    /** The version shown by --version: the release this jar was built as (see wire.Version). */
    public static final class Ver implements CommandLine.IVersionProvider {
        @Override public String[] getVersion() { return new String[] {"whatsappcli " + chatsgate.whatsappfx.wire.Version.current()}; }
    }

    @Option(names = "--json", scope = CommandLine.ScopeType.INHERIT, description = "JSON instead of TSV")
    boolean json;

    /** Which linked number a command is for; without it, the first one (the only one until another is added). Also WHATSAPPFX_ACCOUNT. */
    @Option(names = "--account", scope = CommandLine.ScopeType.INHERIT, paramLabel = "<number>",
            description = "which linked number: its short name, the name you gave it, or its phone number (all of it, or the last 4+ digits); see 'accounts'. Optional with one number; with several, a command without it is refused and told what exists")
    void account(String key) {
        DaemonClient.account = key;
    }

    public static void main(String[] given) {
        var args = WindowsArgs.of(given);
        DaemonClient.callerDir = System.getProperty("user.dir");
        DaemonClient.callerCommand = "whatsappcli " + String.join(" ", args);
        DaemonClient.account = System.getenv("WHATSAPPFX_ACCOUNT");
        // A stack trace is noise to the agent reading this and to the person reading the terminal;
        // the message is the whole answer.
        System.exit(new CommandLine(new WaCli())
                .setCaseInsensitiveEnumValuesAllowed(true)
                .setExecutionExceptionHandler((e, cmd, parse) -> {
                    cmd.getErr().println(e.getMessage() == null ? e.toString() : e.getMessage());
                    return 1;
                })
                .execute(args));
    }

    @Command(name = "status", description = "Connection, pairing and backlog state.")
    int status() throws Exception {
        emit(call("status", Map.of()), true);
        return 0;
    }

    @Command(name = "free-memory", description = "Make the running app give memory back, and say how much: what was really released, and what was only moved out of RAM (Windows).")
    int freeMemory() throws Exception {
        emit(call("free-memory", Map.of()), true);
        return 0;
    }

    @Command(name = "show", description = "Bring up a WhatsappFx chats window (maximized), optionally on one chat. With several numbers and none named, the app asks which.")
    int show(@Option(names = "--chat", paramLabel = "<jid>", description = "open this chat") String chat,
             @Option(names = "--window", paramLabel = "<settings>", description = "open that window instead: settings") String window,
             @Option(names = "--all", description = "open the window of every number") boolean all) throws Exception {
        emit(call("show", all ? Map.of("all", true) : window != null ? Map.of("window", window) : chat == null ? Map.of() : Map.of("chat", chat)), true);
        return 0;
    }

    @Command(name = "accounts", description = "The linked numbers: key, name, colour, phone number and whether each is linked and online. Name one with --account.")
    int accounts() throws Exception {
        emit(call("accounts", Map.of()), true);
        return 0;
    }

    @Command(name = "account-add", description = "Add another number: it opens in its own window, unlinked, ready for 'pair' (or the QR in its window). A new number needs your phone to link it. With --archive, an imported archive instead: never linked, filled by 'import-backup'.")
    int accountAdd(@Option(names = "--title", paramLabel = "<name>", description = "what you call it (its window and tray entry)") String title,
                   @Option(names = "--colour", paramLabel = "<name|#rrggbb>", description = "green, blue, red, amber, violet, cyan, pink or orange; default the first one no number wears") String colour,
                   @Option(names = "--archive", description = "an imported archive: the history of another phone read from its backup, kept apart from your linked numbers; it can be read and searched, nothing sent from it") boolean archive,
                   @Option(names = "--number", paramLabel = "<digits>", description = "with --archive: the phone number the backup is of (then --account takes its last digits too)") String number) throws Exception {
        var m = new LinkedHashMap<String, Object>();
        if (title != null) m.put("title", title);
        if (colour != null) m.put("colour", colour);
        if (archive) m.put("archive", true);
        if (number != null) m.put("number", number);
        emit(call("account.add", m), true);
        return 0;
    }

    @Command(name = "account-set", description = "Rename the number given by --account, or change its colour. Its key and data never change.")
    int accountSet(@Option(names = "--title", paramLabel = "<name>", description = "the new name") String title,
                   @Option(names = "--short", paramLabel = "<name>", description = "its short name for --account: 1 to 16 lower-case letters, digits or dashes") String shortName,
                   @Option(names = "--colour", paramLabel = "<name|#rrggbb>", description = "the new colour; one no other number wears") String colour) throws Exception {
        var m = new LinkedHashMap<String, Object>();
        if (shortName != null) m.put("short", shortName);
        if (title != null) m.put("title", title);
        if (colour != null) m.put("colour", colour);
        emit(call("account.set", m), true);
        return 0;
    }

    @Command(name = "account-remove", description = "Stop the number given by --account and take it off the list. Its folder and messages stay on disk; adding the same key back finds them.")
    int accountRemove() throws Exception {
        emit(call("account.remove", Map.of()), true);
        return 0;
    }

    @Command(name = "who", description = "Who a number is: a LID or phone number (digits, @digits or a full jid) to its phone number and the name saved in your contacts (else the name they show). Groups mention people by LID.")
    int who(@picocli.CommandLine.Parameters(arity = "1..*", paramLabel = "<number|jid>") java.util.List<String> ids) throws Exception {
        emit(call("who", Map.of("ids", ids)), true);
        return 0;
    }

    @Command(name = "notify-test", description = "Show a test notification card in WhatsappFx: a message, or a ringing call (no chat behind it, nothing is sent).")
    int notifyTest(@Option(names = "--call", description = "a ringing call card instead of a message card") boolean call) throws Exception {
        emit(call("notify-test", Map.of("kind", call ? "call" : "message")), true);
        return 0;
    }

    @Command(name = "pair", description = "Link this machine to the phone. Works even after WhatsApp removed the last device.")
    int pair(@Option(names = "--phone", paramLabel = "<digits>", description = "full international number, digits only") String phone,
             @Option(names = "--qr", description = "print QR payloads instead of a pairing code") boolean qr) throws Exception {
        if (qr || phone == null) {
            emit(call("pair.qr", Map.of()), true);
            Out.STDOUT.println("Watch 'whatsappcli status' for pendingQr, or use the app window.");
        } else {
            emit(call("pair.code", Map.of("phone", phone)), true);
        }
        return 0;
    }

    @Command(name = "logout", description = "Forget the linked device so this machine can pair again.")
    int logout(@Option(names = "--local", description = "skip the unlink request and forget it here only — use when the account is banned or offline") boolean local) throws Exception {
        emit(call("logout", args("local", local ? true : null)), true);
        Out.STDOUT.println("Pair again with: whatsappcli pair --phone <digits>");
        return 0;
    }

    @Command(name = "connect", description = "Reconnect to WhatsApp without restarting the app.")
    int connect() throws Exception {
        emit(call("connect", Map.of()), true);
        return 0;
    }

    @Command(name = "disconnect", description = "Drop the WhatsApp connection, staying paired.")
    int disconnect() throws Exception {
        emit(call("disconnect", Map.of()), true);
        return 0;
    }

    @Command(name = "chats", description = "Conversations, most recent first, one row per person or group. 'also' is the person's other address, when messages are stored under both; counts, unread and labels are of both together (a message stored under both is counted twice).")
    int chats(@Option(names = "--contains", paramLabel = "<text>", description = "case-insensitive substring") String contains,
              @Option(names = "--limit", defaultValue = "100", paramLabel = "<n>", description = "max rows; a full page is reported on stderr") int limit) throws Exception {
        emit(call("chats", args("contains", contains, "limit", limit)), json, limit);
        return 0;
    }

    @Command(name = "messages", description = "Messages in one chat, newest first, as the chats window shows them: reactions listed on their message, edits applied (edited: true), a message deleted for everyone without its content (deleted: true; the journal keeps it), one row per call.")
    int messages(@Option(names = "--chat", paramLabel = "<jid>", description = "chat JID; find it with: chats --contains <name>") String chat,
                 @Option(names = "--contains", paramLabel = "<text>", description = "case-insensitive substring") String contains,
                 @Option(names = "--before", paramLabel = "<unixSeconds>", description = "only messages older than this") Long before,
                 @Option(names = "--limit", defaultValue = "50", paramLabel = "<n>", description = "max rows; a full page is reported on stderr") int limit) throws Exception {
        emit(call("messages", args("chat", chat, "contains", contains, "before", before, "limit", limit)), json, limit);
        return 0;
    }

    @Command(name = "search", description = "Full-text search across every chat.")
    int search(@Parameters(index = "0", paramLabel = "<text>", description = "matches the message text only") String text,
               @Option(names = "--limit", defaultValue = "50", paramLabel = "<n>", description = "max rows; a full page is reported on stderr") int limit) throws Exception {
        emit(call("messages", args("contains", text, "limit", limit)), json, limit);
        return 0;
    }

    @Command(name = "query", description = "Read-only SQL against the index. SELECT only.")
    int query(@Parameters(index = "0", paramLabel = "<sql>", description = "SELECT or MATCH over WaMessage, WaChat, WaContact, WaJob. No LIMIT in the text — use --limit. Column names: 'columns'.") String sql,
              @Option(names = "--limit", defaultValue = "500", paramLabel = "<n>", description = "max rows; a full page is reported on stderr") int limit) throws Exception {
        var reply = DaemonClient.GSON.fromJson(call("query", args("sql", sql, "limit", limit)), JsonObject.class);
        // Stderr, so a note about a column name never lands in the middle of the data being piped.
        for (var note : reply.getAsJsonArray("notes")) Out.STDERR.println("note: " + note.getAsString());
        emit(DaemonClient.GSON.toJson(reply.get("rows")), json, limit);
        return 0;
    }

    @Command(name = "columns", description = "The real column names: what is stored, what a listing renames, what it derives.")
    int columns(@Option(names = "--type", paramLabel = "<WaMessage|WaChat|WaContact|WaJob>", description = "one type; every type by default") String type) throws Exception {
        emit(call("columns", args("type", type)), json);
        return 0;
    }

    @Command(name = "names", description = "Pull contact names and resolve chats stored under a LID.")
    int names() throws Exception {
        emit(call("names.sync", Map.of()), true);
        return 0;
    }

    @Command(name = "contacts", description = "Known names.")
    int contacts(@Option(names = "--contains", paramLabel = "<text>", description = "case-insensitive substring") String contains,
                 @Option(names = "--limit", defaultValue = "200", paramLabel = "<n>", description = "max rows; a full page is reported on stderr") int limit) throws Exception {
        emit(call("contacts", args("contains", contains, "limit", limit)), json, limit);
        return 0;
    }

    @Command(name = "media", description = "Attachments and where they landed.")
    int media(@Option(names = "--chat", paramLabel = "<jid>", description = "chat JID; find it with: chats --contains <name>") String chat,
              @Option(names = "--state", paramLabel = "<state>", description = "none, queued, done, expired, failed or toolarge; only queued means pending") String state,
              @Option(names = "--limit", defaultValue = "200", paramLabel = "<n>", description = "max rows; a full page is reported on stderr") int limit) throws Exception {
        emit(call("media", args("chat", chat, "state", state, "limit", limit)), json, limit);
        return 0;
    }

    @Command(name = "fetch", description = "Download one attachment to the shared drive now.")
    int fetch(@Option(names = "--chat", paramLabel = "<jid>", description = "one chat; omit for every chat with policy on") String chat,
              @Option(names = "--id", paramLabel = "<msgid>", description = "one message; omit to backfill the chat, ignores the size cap") String id) throws Exception {
        emit(call("media.fetch", args("chat", chat, "id", id)), true);
        return 0;
    }

    @Command(name = "job", description = "Progress of one long-running job.")
    int job(@Parameters(index = "0", paramLabel = "<jobId>", description = "the id fetch or reindex returned") String id,
            @Option(names = "--wait", description = "poll until it finishes") boolean wait) throws Exception {
        while (true) {
            var json = call("job", Map.of("id", id));
            var state = DaemonClient.GSON.fromJson(json, com.google.gson.JsonObject.class).get("state").getAsString();
            if (!wait) {
                emit(json, true);
                return 0;
            }
            Out.STDERR.print((char) 13 + Out.progress(json) + "   ");
            if (!"running".equals(state)) {
                Out.STDERR.println();
                emit(json, true);
                return "done".equals(state) ? 0 : 1;
            }
            Thread.sleep(1000);
        }
    }

    @Command(name = "jobs", description = "Recent jobs, newest first.")
    int jobs(@Option(names = "--limit", defaultValue = "20", paramLabel = "<n>", description = "max rows; a full page is reported on stderr") int limit) throws Exception {
        emit(call("jobs", args("limit", limit)), json, limit);
        return 0;
    }

    @Command(name = "policy", description = "Whether a chat's attachments are downloaded.")
    int policy(@Option(names = "--chat", required = true, paramLabel = "<jid>", description = "chat JID; find it with: chats --contains <name>") String chat,
               @Option(names = "--set", required = true, paramLabel = "<on|off|inherit>", description = "applies to every address of the conversation") String value) throws Exception {
        emit(call("policy.set", args("chat", chat, "policy", value)), true);
        return 0;
    }

    @Command(name = "history", description = "Ask the phone for older messages in a chat.")
    int history(@Option(names = "--chat", required = true, paramLabel = "<jid>", description = "chat JID; find it with: chats --contains <name>") String chat,
                @Option(names = "--id", paramLabel = "<msgid>", description = "oldest message id already held") String id,
                @Option(names = "--ts", paramLabel = "<unixSeconds>", description = "its timestamp") Long ts,
                @Option(names = "--count", defaultValue = "50", paramLabel = "<n>", description = "how many older messages to ask for") int count) throws Exception {
        emit(call("history.more", args("chat", chat, "id", id, "ts", ts, "count", count)), true);
        return 0;
    }

    @Command(name = "lock", description = "Revoke every approval of a program and end wallet open; the next command asks again.")
    int lock() throws Exception {
        emit(call("lock", Map.of()), true);
        return 0;
    }

    @Command(name = "chat-state", description = "One chat's pinned, unread, archived and labels, as this PC has them.")
    int chatState(@Option(names = "--chat", required = true, paramLabel = "<jid>", description = "chat JID; find it with: chats --contains <name>") String chat) throws Exception {
        emit(call("chat.state", args("chat", chat)), true);
        return 0;
    }

    @Command(name = "pin", description = "Pin a chat, here and on the phone (WhatsApp allows three).")
    int pin(@Option(names = "--chat", required = true, paramLabel = "<jid>", description = "chat JID; find it with: chats --contains <name>") String chat) throws Exception {
        emit(call("chat.pin", args("chat", chat, "pinned", true)), true);
        return 0;
    }

    @Command(name = "unpin", description = "Unpin a chat.")
    int unpin(@Option(names = "--chat", required = true, paramLabel = "<jid>", description = "chat JID; find it with: chats --contains <name>") String chat) throws Exception {
        emit(call("chat.pin", args("chat", chat, "pinned", false)), true);
        return 0;
    }

    @Command(name = "mark-read", description = "Mark a chat read, here and on the phone. No read receipt goes to the other side.")
    int markRead(@Option(names = "--chat", required = true, paramLabel = "<jid>", description = "chat JID; find it with: chats --contains <name>") String chat) throws Exception {
        emit(call("chat.mark", args("chat", chat, "read", true)), true);
        return 0;
    }

    @Command(name = "mark-unread", description = "Mark a chat unread, here and on the phone.")
    int markUnread(@Option(names = "--chat", required = true, paramLabel = "<jid>", description = "chat JID; find it with: chats --contains <name>") String chat) throws Exception {
        emit(call("chat.mark", args("chat", chat, "read", false)), true);
        return 0;
    }

    @Command(name = "labels", description = "WhatsApp's lists and Business labels, with the chats on each.")
    int labels() throws Exception {
        emit(call("lists", Map.of()), json);
        return 0;
    }

    @Command(name = "label-add", description = "Put a chat on a label or list.")
    int labelAdd(@Option(names = "--chat", required = true, paramLabel = "<jid>", description = "chat JID; find it with: chats --contains <name>") String chat,
                 @Option(names = "--label", required = true, paramLabel = "<id|name>", description = "a label or list: see labels") String label) throws Exception {
        emit(call("list.set", args("chat", chat, "label", label, "on", true)), true);
        return 0;
    }

    @Command(name = "label-remove", description = "Take a chat off a label or list.")
    int labelRemove(@Option(names = "--chat", required = true, paramLabel = "<jid>", description = "chat JID; find it with: chats --contains <name>") String chat,
                    @Option(names = "--label", required = true, paramLabel = "<id|name>", description = "a label or list: see labels") String label) throws Exception {
        emit(call("list.set", args("chat", chat, "label", label, "on", false)), true);
        return 0;
    }

    @Command(name = "react", description = "React to a message. Defaults to the configured bot emoji.")
    int react(@Option(names = "--chat", required = true, paramLabel = "<jid>", description = "chat JID; find it with: chats --contains <name>") String chat,
              @Option(names = "--id", required = true, paramLabel = "<msgid>", description = "message id — the 'id' column of messages/media") String id,
              @Option(names = "--sender", paramLabel = "<jid>", description = "override, rarely needed: normally resolved from the message row") String sender,
              @Option(names = "--from-me", description = "override, rarely needed: normally resolved from the message row") boolean fromMe,
              @Option(names = "--emoji", paramLabel = "<emoji>", description = "defaults to reactionEmoji in whatsappfx_settings.toml") String emoji) throws Exception {
        emit(call("react", args("chat", chat, "id", id, "sender", sender, "fromMe", fromMe, "emoji", emoji)), true);
        return 0;
    }

    @Command(name = "call-reject", description = "Decline an incoming call.")
    int callReject(@Option(names = "--chat", required = true, paramLabel = "<jid>", description = "chat JID of the call row") String chat,
                   @Option(names = "--id", required = true, paramLabel = "<callId>", description = "the call id, or the row id call-<callId>-offer") String id) throws Exception {
        emit(call("call.reject", args("chat", chat, "id", id)), true);
        return 0;
    }

    @Command(name = "call-place", description = "Voice-call a one-to-one chat from this PC; the call window opens there. Calls are on unless calls = \"off\" in the settings.")
    int callPlace(@Option(names = "--chat", required = true, paramLabel = "<jid>", description = "chat JID; find it with: chats --contains <name>") String chat,
                  @Option(names = "--own-only", description = "refuse unless the chat is another number linked in this app (tests)") boolean ownOnly) throws Exception {
        emit(call("call.place", args("chat", chat, "ownOnly", ownOnly ? true : null)), true);
        return 0;
    }

    @Command(name = "call-answer", description = "Answer a ringing one-to-one voice call on this PC: this opens the PC's microphone. Calls are on unless calls = \"off\".")
    int callAnswer(@Option(names = "--chat", required = true, paramLabel = "<jid>", description = "chat JID of the call row") String chat,
                   @Option(names = "--id", required = true, paramLabel = "<callId>", description = "the call id, or the row id call-<callId>-offer") String id,
                   @Option(names = "--own-only", description = "refuse, sending nothing, unless that call rings here from another number linked in this app (tests)") boolean ownOnly) throws Exception {
        emit(call("call.accept", args("chat", chat, "id", id, "ownOnly", ownOnly ? true : null)), true);
        return 0;
    }

    @Command(name = "call-hangup", description = "End a call that was answered or placed on this PC.")
    int callHangup(@Option(names = "--chat", required = true, paramLabel = "<jid>", description = "chat JID of the call") String chat,
                   @Option(names = "--id", required = true, paramLabel = "<callId>", description = "the call id") String id) throws Exception {
        emit(call("call.hangup", args("chat", chat, "id", id)), true);
        return 0;
    }

    @Command(name = "call-mute", description = "Mute (or with --off unmute) the PC's microphone in a call answered or placed here.")
    int callMute(@Option(names = "--chat", required = true, paramLabel = "<jid>", description = "chat JID of the call") String chat,
                 @Option(names = "--id", required = true, paramLabel = "<callId>", description = "the call id") String id,
                 @Option(names = "--off", description = "unmute instead") boolean off) throws Exception {
        emit(call("call.mute", args("chat", chat, "id", id, "on", !off)), true);
        return 0;
    }

    @Command(name = "call-audio", description = "Recordings of calls answered or placed on this PC. 'call-audio list' shows them; 'call-audio delete' with --call <id>, --older-than <days> or --all shows what would be deleted, and with --yes deletes the audio here and on the drive (needs a control approval). Transcripts are never deleted.")
    int callAudio(@Parameters(index = "0", paramLabel = "<list|delete>", description = "list or delete") String action,
                  @Option(names = "--call", paramLabel = "<callId>", description = "the one call whose audio to delete") String callId,
                  @Option(names = "--older-than", paramLabel = "<days>", description = "the calls started more than this many days ago") Integer days,
                  @Option(names = "--all", description = "every recorded call") boolean all,
                  @Option(names = "--yes", description = "really delete; without it nothing is deleted") boolean yes) throws Exception {
        switch (action) {
            case "list" -> emit(call("call-audio.list", Map.of()), true);
            case "delete" -> emit(call("call-audio.delete", args("call", callId, "olderThanDays", days, "all", all ? true : null, "yes", yes ? true : null)), true);
            default -> throw new IllegalArgumentException("action is list or delete");
        }
        return 0;
    }

    @Command(name = "star", description = "Star or unstar a message. Private to your own devices.")
    int star(@Option(names = "--chat", required = true, paramLabel = "<jid>", description = "chat JID; find it with: chats --contains <name>") String chat,
             @Option(names = "--id", required = true, paramLabel = "<msgid>", description = "message id — the 'id' column of messages/media") String id,
             @Option(names = "--sender", paramLabel = "<jid>", description = "override, rarely needed: normally resolved from the message row") String sender,
             @Option(names = "--from-me", description = "override, rarely needed: normally resolved from the message row") boolean fromMe,
             @Option(names = "--off", description = "unstar instead of star") boolean off) throws Exception {
        emit(call("star", args("chat", chat, "id", id, "sender", sender, "fromMe", fromMe, "starred", !off)), true);
        return 0;
    }

    @Command(name = "reply", description = "Reply quoting a specific message, with text or a file.")
    int reply(@Option(names = "--chat", required = true, paramLabel = "<jid>", description = "chat JID; find it with: chats --contains <name>") String chat,
              @Option(names = "--id", required = true, paramLabel = "<msgid>", description = "the message being replied to") String id,
              @Option(names = {"--text", "--caption"}, paramLabel = "<text>", description = "required unless --file is given; the caption on it when both are given") String text,
              @Option(names = "--file", paramLabel = "<path>", description = "reply with a file instead of a text-only reply") String file,
              @Option(names = "--as", paramLabel = "<kind>", description = "image, video, audio, voice, document or sticker — overrides what the extension suggests; voice and sticker are reachable only through this") String as,
              @Option(names = "--filename", paramLabel = "<name>", description = "the name the recipient sees on a document") String filename,
              @Option(names = "--sender", paramLabel = "<jid>", description = "override, rarely needed: normally resolved from the message row") String sender) throws Exception {
        if (file == null) {
            if (text == null) throw new IllegalArgumentException("--text is required unless --file is given");
            emit(call("reply", args("chat", chat, "id", id, "text", text, "sender", sender)), true);
            return 0;
        }
        var path = Path.of(file).toAbsolutePath().normalize();
        if (!Files.isRegularFile(path)) throw new IllegalArgumentException("no such file: " + path);
        emit(call("send.media", args("chat", chat, "path", path.toString(), "caption", text, "as", as,
                "filename", filename, "quoteId", id, "sender", sender)), true);
        return 0;
    }

    @Command(name = "forward", description = "Forward messages of one chat to up to five chats, as WhatsApp does: in the order they were written, marked as forwarded, attachments without uploading them again while WhatsApp still has them. A message forwarded many times goes to one chat at a time. Each message is one send in the target's approval; reading the chat they are in needs its own.")
    int forward(@Option(names = "--chat", required = true, paramLabel = "<jid>", description = "the chat the messages are in") String chat,
                @Option(names = "--id", required = true, paramLabel = "<msgid>", description = "a message to forward; repeat for more ('id' column of messages)") List<String> ids,
                @Option(names = "--to", required = true, paramLabel = "<jid>", description = "a chat to forward to; repeat for up to five") List<String> to) throws Exception {
        if (to.size() > 5) throw new IllegalArgumentException("WhatsApp forwards to at most five chats at a time");
        var failed = 0L;
        for (var t : to) {
            var reply = call("forward", args("chat", chat, "ids", ids, "to", t));
            var r = chatsgate.whatsappfx.wire.DaemonClient.GSON.fromJson(reply, JsonObject.class);
            failed += r.has("failed") ? r.get("failed").getAsLong() : 0;
            emit(reply, true);
            if (to.size() > 1 && r.has("maxChats") && r.get("maxChats").getAsInt() == 1) {
                Out.STDERR.println("note: a message here was forwarded many times; WhatsApp lets it go to one chat at a time, so the rest were not sent.");
                break;
            }
        }
        return failed == 0 ? 0 : 1;
    }

    @Command(name = "reindex", description = "Rebuild the index from the journal. Additive; returns a job.")
    int reindex() throws Exception {
        emit(call("reindex", Map.of()), true);
        return 0;
    }

    @Command(name = "key", description = "The key that encrypts this PC's linked-device store: show its recovery code, or put a key back from one.")
    int key(@Option(names = "--recovery-code", description = "print the key as 56 characters to write down (a CONTROL approval)") boolean show,
            @Option(names = "--restore", paramLabel = "<code>", description = "put the key back from its recovery code; refuses to replace a different key unless --replace") String code,
            @Option(names = "--replace", description = "with --restore: replace the key that is here") boolean replace) throws Exception {
        if (code != null) emit(call("key.restore", args("code", code, "replace", replace)), true);
        else if (show) emit(call("key.recovery", Map.of()), true);
        else throw new IllegalArgumentException("say --recovery-code or --restore <code>");
        return 0;
    }

    @Command(name = "sounds", description = "Use the sounds of YOUR OWN installed WhatsApp Desktop (or any folder): 'sounds list', 'sounds import', 'sounds reset'. Nothing is shipped with this app; runs without the app.")
    int sounds(@Parameters(index = "0", paramLabel = "<list|import|reset>", description = "list: show candidate files and the guessed event of each; import: copy/convert them into the sounds folder; reset: delete the imported sounds") String action,
               @Option(names = "--from", paramLabel = "<folder-or-file>", description = "where to look; repeat for more than one. Default: the installed WhatsApp Desktop folders") List<String> from,
               @Option(names = "--map", paramLabel = "<event=file>", description = "use this file for an event (events: message-in, message-sent, call-ring, call-ringback, call-end, notification); repeat; overrides the guess") List<String> map) throws Exception {
        switch (action) {
            case "reset" -> {
                Out.STDOUT.println("removed " + SoundImport.reset() + " imported sound(s) from " + SoundImport.dir());
                return 0;
            }
            case "list", "import" -> { }
            default -> throw new IllegalArgumentException("action is list, import or reset");
        }
        var roots = new java.util.ArrayList<Path>();
        if (from != null) for (var f : from) roots.add(Path.of(f).toAbsolutePath().normalize());
        else roots.addAll(SoundImport.defaultRoots());
        if (roots.isEmpty()) throw new IllegalStateException("no WhatsApp Desktop folder found or readable (admin rights may be needed for WindowsApps); point at one with --from");
        var cs = SoundImport.find(roots);
        Out.STDERR.println("searched: " + roots.stream().map(Path::toString).collect(java.util.stream.Collectors.joining("; ")));
        Out.STDOUT.println("event\tfile\tbytes\tseconds");
        for (var c : cs) Out.STDOUT.println((c.guess() == null ? "-" : c.guess()) + "\t" + c.path() + "\t" + c.size() + "\t" + (c.seconds() < 0 ? "?" : String.format(java.util.Locale.ROOT, "%.2f", c.seconds())));
        if (cs.isEmpty()) Out.STDERR.println("no audio files found");
        var m = SoundImport.autoMap(cs);
        if (map != null) for (var kv : map) {
            var i = kv.indexOf('=');
            if (i < 1) throw new IllegalArgumentException("--map wants event=file, got " + kv);
            m.put(kv.substring(0, i), Path.of(kv.substring(i + 1)).toAbsolutePath().normalize());
        }
        Out.STDOUT.println();
        Out.STDOUT.println("mapping" + ("import".equals(action) ? "" : " (nothing written; run 'sounds import')") + ":");
        for (var e : SoundImport.EVENTS) Out.STDOUT.println("  " + e + " = " + (m.get(e) == null ? "(none: built-in chime stays)" : m.get(e)));
        if ("import".equals(action)) {
            Out.STDOUT.println();
            for (var e : m.entrySet()) Out.STDOUT.println(SoundImport.install(e.getKey(), e.getValue()));
            Out.STDOUT.println("sounds folder: " + SoundImport.dir() + " (picked up on the next sound, no restart)");
        }
        return 0;
    }

    @Command(name = "problems", description = "What keeps going wrong on this PC: the warnings and errors of wa.log grouped and counted, with ids, numbers and quoted names taken out. Runs without the app.")
    int problems(@Option(names = "--days", defaultValue = "14", description = "how far back (default ${DEFAULT-VALUE})") int days) throws Exception {
        Out.STDOUT.println("count\tlevel\tfirst\tlast\tversions\twhat");
        for (var p : chatsgate.whatsappfx.wire.Problems.read(java.time.LocalDate.now().minusDays(days))) {
            Out.STDOUT.println(p.count() + "\t" + p.level() + "\t" + p.first() + "\t" + p.last() + "\t" + String.join(",", p.versions()) + "\t" + p.what());
        }
        return 0;
    }

    @Command(name = "quit", description = "Stop the app cleanly — writes the index out and closes the connector. Refused while a call is in progress.")
    int quit(@Option(names = "--force", description = "stop even during a call: the call is ended cleanly, its recording filed and its transcript saved, then the app stops") boolean force) throws Exception {
        emit(call("quit", force ? Map.of("force", true) : Map.of()), true);
        return 0;
    }

    @Command(name = "update", description = "Replace this program with the newest release of its channel; 'whatsappfx update' does both. Needs no running app.")
    int update() {
        var r = Updater.update();
        System.out.println(r.message());
        return r.ok() ? 0 : 1;
    }

    @Command(name = "autostart", description = "Start the app at logon, so the link never lapses.")
    int autostart(@Option(names = "--set", paramLabel = "<on|off|status>", defaultValue = "status", description = "a shortcut in the Startup folder; no administrator needed") String set) throws Exception {
        emit(call("autostart", Map.of("set", set)), true);
        return 0;
    }

    @Command(name = "send", description = "Send a text message, or one or more files.")
    int send(@Option(names = "--chat", required = true, paramLabel = "<jid>", description = "chat JID; find it with: chats --contains <name>") String chat,
             @Option(names = {"--text", "--caption"}, paramLabel = "<text>", description = "required unless --file is given; with --file it captions the first file only") String text,
             @Option(names = "--file", paramLabel = "<path>", description = "a file to send; repeat for more than one, each becomes its own message") List<String> files,
             @Option(names = "--as", paramLabel = "<kind>", description = "image, video, audio, voice, document or sticker — overrides what the extension suggests; voice and sticker are reachable only through this") String as,
             @Option(names = "--filename", paramLabel = "<name>", description = "the name the recipient sees on a document; only with a single --file") String filename,
             @Option(names = "--draft", description = "send nothing to that chat: put the text in YOUR OWN chat as a WhatsApp link that opens that chat with the text ready, to review and send by hand on the phone (a group gets plain text, since WhatsApp has no such link for groups); the text is also put in the chat window's write box") boolean draft) throws Exception {
        if (draft) {
            if (text == null) throw new IllegalArgumentException("--text is required with --draft");
            if (files != null && !files.isEmpty()) throw new IllegalArgumentException("--draft is for text only");
            emit(call("draft", args("chat", chat, "text", text)), true);
            return 0;
        }
        if (files == null || files.isEmpty()) {
            if (text == null) throw new IllegalArgumentException("--text is required when no --file is given");
            emit(call("send.text", args("chat", chat, "text", text)), true);
            return 0;
        }
        if (filename != null && files.size() > 1) {
            throw new IllegalArgumentException("--filename only applies to a single --file");
        }
        if (text != null && files.size() > 1) {
            Out.STDERR.println("note: --caption applies to the first file only; the rest send without one.");
        }
        for (var i = 0; i < files.size(); i++) {
            var path = Path.of(files.get(i)).toAbsolutePath().normalize();
            if (!Files.isRegularFile(path)) throw new IllegalArgumentException("no such file: " + path);
            var caption = i == 0 ? text : null;
            emit(call("send.media", args("chat", chat, "path", path.toString(), "caption", caption,
                    "as", as, "filename", filename)), true);
        }
        return 0;
    }

    @Command(name = "edit", description = "Replace the text of one of your own messages (WhatsApp allows about 15 minutes).")
    int edit(@Option(names = "--chat", required = true, paramLabel = "<jid>", description = "chat JID") String chat,
             @Option(names = "--id", required = true, paramLabel = "<msgid>", description = "your message") String id,
             @Option(names = "--text", required = true, paramLabel = "<text>", description = "the new text") String text) throws Exception {
        emit(call("edit", args("chat", chat, "id", id, "text", text)), true);
        return 0;
    }

    @Command(name = "delete", description = "Delete one of your own messages for everyone.")
    int delete(@Option(names = "--chat", required = true, paramLabel = "<jid>", description = "chat JID") String chat,
               @Option(names = "--id", required = true, paramLabel = "<msgid>", description = "your message") String id) throws Exception {
        emit(call("delete", args("chat", chat, "id", id)), true);
        return 0;
    }

    @Command(name = "group-info", description = "Who is in a group: its name, its members (name, number, admin or not) and whether this number is an admin. Reading it needs the READ approval of that group.")
    int groupInfo(@Option(names = "--chat", required = true, paramLabel = "<jid>", description = "the group's JID (ends in @g.us)") String chat) throws Exception {
        emit(call("group.info", args("chat", chat)), true);
        return 0;
    }

    @Command(name = "contact-save", description = "Save a person as a contact, or give them another name: written to the phone and its address book, as WhatsApp's own apps do. Needs the SEND approval for that chat; raises a notice.")
    int contactSave(@Option(names = "--chat", required = true, paramLabel = "<jid>", description = "the person's JID") String chat,
                    @Option(names = "--name", required = true, paramLabel = "<name>", description = "the name to save") String name) throws Exception {
        emit(call("contact.save", args("chat", chat, "name", name)), true);
        return 0;
    }

    @Command(name = "group-add", description = "Add people to a group by phone number (digits with the country code). Needs this number to be an admin of the group, and the SEND approval for it; raises a notice. A person whose privacy settings need an invitation, or who is not on WhatsApp, is reported, not added.")
    int groupAdd(@Option(names = "--chat", required = true, paramLabel = "<jid>", description = "the group's JID") String chat,
                 @Parameters(arity = "1..*", paramLabel = "<number>", description = "phone numbers to add") List<String> numbers) throws Exception {
        emit(call("group.members", args("chat", chat, "action", "add", "numbers", numbers)), true);
        return 0;
    }

    @Command(name = "group-remove", description = "Remove people from a group, given as the JIDs 'group-info' shows. Needs this number to be an admin of the group, and the SEND approval for it; raises a notice.")
    int groupRemove(@Option(names = "--chat", required = true, paramLabel = "<jid>", description = "the group's JID") String chat,
                    @Parameters(arity = "1..*", paramLabel = "<jid>", description = "member JIDs to remove") List<String> jids) throws Exception {
        emit(call("group.members", args("chat", chat, "action", "remove", "jids", jids)), true);
        return 0;
    }

    @Command(name = "group-create", description = "Make a group with the people given (JIDs, or numbers with the country code); this number is its admin. Needs the CONTROL approval.")
    int groupCreate(@Option(names = "--name", required = true, paramLabel = "<name>", description = "the group's name, at most 25 characters to be safe") String name,
                    @Parameters(arity = "1..*", paramLabel = "<person>", description = "who is in it from the start") List<String> people) throws Exception {
        emit(call("group.create", args("name", name, "jids", people.stream().map(p -> p.contains("@") ? p : p.replaceAll("[^0-9]", "") + "@s.whatsapp.net").toList())), true);
        return 0;
    }

    @Command(name = "group-leave", description = "Leave a group. The others are told by WhatsApp. Needs the SEND approval for it.")
    int groupLeave(@Option(names = "--chat", required = true, paramLabel = "<jid>", description = "the group's JID") String chat) throws Exception {
        emit(call("group.leave", args("chat", chat)), true);
        return 0;
    }

    /** Nulls are dropped rather than sent, so an absent filter never reads as an empty one. */
    private static Map<String, Object> args(Object... kv) {
        var m = new LinkedHashMap<String, Object>();
        for (var i = 0; i < kv.length; i += 2) if (kv[i + 1] != null) m.put((String) kv[i], kv[i + 1]);
        return m;
    }
}
