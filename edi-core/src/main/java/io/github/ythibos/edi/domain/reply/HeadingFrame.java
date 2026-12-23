package io.github.ythibos.edi.domain.reply;

public final class HeadingFrame {

    public static final int INNER_COLUMNS = 62;
    public static final String TOP = "╔" + "═".repeat(INNER_COLUMNS) + "╗";
    public static final String SIDE = "║";
    public static final String BOTTOM = "╚" + "═".repeat(INNER_COLUMNS) + "╝";

    private HeadingFrame() {
    }
}
