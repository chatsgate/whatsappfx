package chatsgate.whatsappfx.ui;

import java.util.function.IntFunction;

/** Only for the native try: a native image cannot define a class while it runs, so every number gets the shipped icon instead of one in its colour. */
final class RuntimeIcons {
    RuntimeIcons(IntFunction<byte[]> png) { }

    Class<?> owner() { return IconOwner.class; }
}
