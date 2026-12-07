package chatsgate.whatsappfx.ui.call;

/**
 * How the call window is laid out. CLASSIC: today's small window, no transcript. NORMAL: the transcript fills the window under a slim
 * header. NARROW (under 400 px): one slim line on top, no small faces, buttons without words. WIDE (860 px and more): the person and
 * the buttons in a column on the left, the transcript at a comfortable reading width beside it.
 */
enum LayoutMode {
    CLASSIC, NORMAL, NARROW, WIDE;

    static final double NARROW_BELOW = 400, WIDE_FROM = 860;

    static LayoutMode of(boolean transcript, double width) {
        if (!transcript) return CLASSIC;
        return width < NARROW_BELOW ? NARROW : width >= WIDE_FROM ? WIDE : NORMAL;
    }
}
