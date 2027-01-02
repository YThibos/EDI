package io.github.ythibos.edi.domain.delivery;

import java.util.List;
import java.util.regex.Pattern;

final class CodeFence {

    private static final Pattern FENCE = Pattern.compile("^\\s*(?:```|~~~).*$");
    private static final int SHUT = -1;

    private int openingIndentation = SHUT;

    static boolean isAFence(String line) {
        return FENCE.matcher(line).matches();
    }

    static int indentationOf(String line) {
        return line.length() - line.stripLeading().length();
    }

    static List<String> outsideFences(List<String> lines) {
        CodeFence fence = new CodeFence();
        return lines.stream().filter(line -> fence.read(line) == Line.TEXT).toList();
    }

    Line read(String line) {
        if (isAFence(line)) {
            return passTheFence(line);
        }
        if (isOpen() && endsTheFenceEarly(line)) {
            openingIndentation = SHUT;
        }
        return isOpen() ? Line.CODE : Line.TEXT;
    }

    private Line passTheFence(String line) {
        if (isOpen()) {
            openingIndentation = SHUT;
            return Line.CLOSES_THE_FENCE;
        }
        openingIndentation = indentationOf(line);
        return Line.OPENS_A_FENCE;
    }

    private boolean isOpen() {
        return openingIndentation != SHUT;
    }

    private boolean endsTheFenceEarly(String line) {
        return !line.isBlank() && indentationOf(line) < openingIndentation;
    }

    enum Line {
        OPENS_A_FENCE, CLOSES_THE_FENCE, CODE, TEXT
    }
}
