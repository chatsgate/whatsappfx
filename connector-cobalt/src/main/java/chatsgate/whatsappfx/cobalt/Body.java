package chatsgate.whatsappfx.cobalt;

import com.google.gson.*;
import com.google.protobuf.*;
import com.google.protobuf.DescriptorProtos.FileDescriptorSet;
import com.google.protobuf.Descriptors.*;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.*;

/**
 * WhatsApp's messages as JSON under their original names, as the Go connector writes them. Made from WhatsApp's own description
 * (messages.desc), so nothing depends on the classes of a library.
 */
final class Body {
    private static final Map<String, Descriptor> TYPES = types();
    private static final Descriptor MESSAGE = TYPES.get("WAWebProtobufsE2E.Message"), SETTING = TYPES.get("WAWebProtobufSyncAction.SyncActionValue"),
            HISTORY = TYPES.get("WAWebProtobufsHistorySync.HistorySync"), CHAT = TYPES.get("WAWebProtobufsHistorySync.Conversation");
    private static final int CHATS = HISTORY.findFieldByName("conversations").getNumber() << 3 | WireFormat.WIRETYPE_LENGTH_DELIMITED;

    /** A part of the history: its chats still as they came, and all the rest. */
    record Part(JsonObject about, List<ByteString> chats) {}

    private Body() {}

    private static Map<String, Descriptor> types() {
        try (var in = Body.class.getResourceAsStream("messages.desc")) {
            var files = new HashMap<String, FileDescriptor>();
            var types = new HashMap<String, Descriptor>();
            for (var file : FileDescriptorSet.parseFrom(in).getFileList()) { // each file comes after those it needs
                var needs = file.getDependencyList().stream().map(files::get).toArray(FileDescriptor[]::new);
                var built = FileDescriptor.buildFrom(file, needs);
                files.put(file.getName(), built);
                built.getMessageTypes().forEach(type -> types.put(type.getFullName(), type));
            }
            return types;
        } catch (Exception e) {
            throw new IllegalStateException("messages.desc", e);
        }
    }

    static JsonObject read(byte[] message) throws InvalidProtocolBufferException {
        return json(DynamicMessage.parseFrom(MESSAGE, message));
    }

    static Part readHistory(byte[] history) throws IOException {
        var in = CodedInputStream.newInstance(history);
        in.enableAliasing(true); // the chats stay where they are, no second copy
        var chats = new ArrayList<ByteString>();
        var rest = new ByteArrayOutputStream();
        var out = CodedOutputStream.newInstance(rest);
        for (int tag; (tag = in.readTag()) != 0; ) {
            if (tag == CHATS) chats.add(in.readBytes());
            else in.skipField(tag, out);
        }
        out.flush();
        return new Part(json(DynamicMessage.parseFrom(HISTORY, rest.toByteArray())), chats);
    }

    static JsonObject readChat(ByteString chat) throws InvalidProtocolBufferException { return json(DynamicMessage.parseFrom(CHAT, chat)); }

    static JsonObject readSetting(byte[] value) throws InvalidProtocolBufferException { return json(DynamicMessage.parseFrom(SETTING, value)); }

    static byte[] writeSetting(JsonObject value) { return message(SETTING, value).toByteArray(); }

    static byte[] write(JsonObject message) { return message(MESSAGE, message).toByteArray(); }

    private static JsonObject json(Message message) {
        var object = new JsonObject();
        message.getAllFields().forEach((field, value) -> object.add(field.getName(), field.isMapField() ? map(field, (List<?>) value)
                : field.isRepeated() ? array(field, (List<?>) value) : json(field, value)));
        return object;
    }

    private static JsonArray array(FieldDescriptor field, List<?> values) {
        var array = new JsonArray();
        values.forEach(value -> array.add(json(field, value)));
        return array;
    }

    private static JsonObject map(FieldDescriptor field, List<?> entries) {
        var key = field.getMessageType().findFieldByNumber(1);
        var value = field.getMessageType().findFieldByNumber(2);
        var object = new JsonObject();
        entries.forEach(each -> object.add(String.valueOf(((Message) each).getField(key)), json(value, ((Message) each).getField(value))));
        return object;
    }

    private static JsonElement json(FieldDescriptor field, Object value) {
        return switch (field.getType()) {
            case MESSAGE, GROUP -> json((Message) value);
            case BYTES -> new JsonPrimitive(Base64.getEncoder().encodeToString(((ByteString) value).toByteArray()));
            case ENUM -> {
                var constant = (EnumValueDescriptor) value;
                yield constant.getIndex() < 0 ? new JsonPrimitive(constant.getNumber()) : new JsonPrimitive(constant.getName());
            }
            case BOOL -> new JsonPrimitive((Boolean) value);
            case STRING -> new JsonPrimitive((String) value);
            case UINT32, FIXED32 -> new JsonPrimitive(Integer.toUnsignedLong((Integer) value));
            case INT64, SINT64, SFIXED64 -> new JsonPrimitive(value.toString());
            case UINT64, FIXED64 -> new JsonPrimitive(Long.toUnsignedString((Long) value));
            default -> new JsonPrimitive((Number) value);
        };
    }

    private static DynamicMessage message(Descriptor type, JsonObject json) {
        var builder = DynamicMessage.newBuilder(type);
        json.entrySet().forEach(each -> {
            var field = field(type, each.getKey());
            var value = each.getValue();
            if (value.isJsonNull()) return;
            if (field.isMapField()) {
                value.getAsJsonObject().entrySet().forEach(entry -> {
                    var pair = field.getMessageType();
                    builder.addRepeatedField(field, DynamicMessage.newBuilder(pair)
                            .setField(pair.findFieldByNumber(1), value(pair.findFieldByNumber(1), new JsonPrimitive(entry.getKey())))
                            .setField(pair.findFieldByNumber(2), value(pair.findFieldByNumber(2), entry.getValue())).build());
                });
            } else if (field.isRepeated()) {
                value.getAsJsonArray().forEach(item -> builder.addRepeatedField(field, value(field, item)));
            } else {
                builder.setField(field, value(field, value));
            }
        });
        return builder.build();
    }

    private static FieldDescriptor field(Descriptor type, String name) {
        var field = type.findFieldByName(name);
        if (field != null) return field;
        return type.getFields().stream().filter(each -> each.getJsonName().equals(name)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("unknown field " + name + " in " + type.getName()));
    }

    private static Object value(FieldDescriptor field, JsonElement json) {
        return switch (field.getType()) {
            case MESSAGE, GROUP -> message(field.getMessageType(), json.getAsJsonObject());
            case BYTES -> ByteString.copyFrom(Base64.getDecoder().decode(json.getAsString().replace('-', '+').replace('_', '/')));
            case ENUM -> json.getAsJsonPrimitive().isNumber() ? field.getEnumType().findValueByNumberCreatingIfUnknown(json.getAsInt())
                    : Objects.requireNonNull(field.getEnumType().findValueByName(json.getAsString()), () -> "unknown value " + json + " of " + field.getName());
            case BOOL -> json.getAsBoolean();
            case STRING -> json.getAsString();
            case UINT32, FIXED32 -> Integer.parseUnsignedInt(json.getAsString());
            case INT32, SINT32, SFIXED32 -> Integer.parseInt(json.getAsString());
            case UINT64, FIXED64 -> Long.parseUnsignedLong(json.getAsString());
            case INT64, SINT64, SFIXED64 -> Long.parseLong(json.getAsString());
            case FLOAT -> json.getAsFloat();
            case DOUBLE -> json.getAsDouble();
        };
    }
}
