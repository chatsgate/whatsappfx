package chatsgate.whatsappfx.core.ai;

/** One message as it goes out: "Me", "Them" or "Person 2", and its text. */
public record AiLine(String from, String text) {}
