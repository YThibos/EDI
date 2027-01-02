package io.github.ythibos.edi.adapter.forge;

import java.util.regex.Pattern;

final class JobLog {

    private static final Pattern TERMINAL_CODES = Pattern.compile("section_(?:start|end):\\d+:[^\\r\\n]*\\r|\\u001B\\[[0-9;?]*[A-Za-z]|\\r(?=\\n)");

    private JobLog() {
    }

    static String readable(String log) {
        return TERMINAL_CODES.matcher(log).replaceAll("").strip();
    }
}
