package io.github.ythibos.edi.domain.guard;

record HereDocumentDelimiter(String text, boolean quoted, int end) {

    private static final String WORD_BREAKS = " \t\n;&|()<>";
    private static final String READ_IN_SEVERAL_WAYS = "$`}";
    private static final String READ_IN_SEVERAL_WAYS_IN_DOUBLE_QUOTES = "$`\\\n";

    static HereDocumentDelimiter writtenAt(String script, int start) {
        StringBuilder text = new StringBuilder();
        boolean quoted = false;
        int at = start;
        while (at < script.length() && WORD_BREAKS.indexOf(script.charAt(at)) < 0) {
            String part = partAt(script, at);
            boolean plain = part.length() == 1;
            text.append(plain ? part : withoutItsQuotes(part));
            quoted |= !plain;
            at += part.length();
        }
        if (at < script.length() && script.charAt(at) == '(') {
            throw unreadable();
        }
        return new HereDocumentDelimiter(text.toString(), quoted, at);
    }

    private static String partAt(String script, int at) {
        char character = script.charAt(at);
        if (READ_IN_SEVERAL_WAYS.indexOf(character) >= 0) {
            throw unreadable();
        }
        return switch (character) {
            case '\'' -> quotedPartAt(script, at, "\n");
            case '"' -> quotedPartAt(script, at, READ_IN_SEVERAL_WAYS_IN_DOUBLE_QUOTES);
            case '\\' -> escapedPartAt(script, at);
            default -> String.valueOf(character);
        };
    }

    private static String quotedPartAt(String script, int open, String unreadableInside) {
        int close = script.indexOf(script.charAt(open), open + 1);
        if (close < 0 || script.substring(open, close).chars().anyMatch(character -> unreadableInside.indexOf(character) >= 0)) {
            throw unreadable();
        }
        return script.substring(open, close + 1);
    }

    private static String escapedPartAt(String script, int escape) {
        if (escape + 1 >= script.length() || script.charAt(escape + 1) == '\n') {
            throw unreadable();
        }
        return script.substring(escape, escape + 2);
    }

    private static String withoutItsQuotes(String part) {
        return part.charAt(0) == '\\' ? part.substring(1) : part.substring(1, part.length() - 1);
    }

    private static UnreadableCommand unreadable() {
        return new UnreadableCommand("The command writes the end mark of a here-document in a way shells read differently, so the guard cannot tell where the"
                + " here-document ends.");
    }
}
