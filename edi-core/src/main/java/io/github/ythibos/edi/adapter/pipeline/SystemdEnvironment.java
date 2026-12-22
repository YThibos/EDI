package io.github.ythibos.edi.adapter.pipeline;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class SystemdEnvironment {

    private static final String SETTING = "Environment=";
    private static final String SERVICE_SECTION = "[Service]";

    private final Map<String, String> variables = new HashMap<>();

    SystemdEnvironment applying(String definition) {
        boolean inTheServiceSection = false;
        for (String line : definition.lines().map(String::strip).toList()) {
            if (line.startsWith("[")) {
                inTheServiceSection = line.equals(SERVICE_SECTION);
            } else if (inTheServiceSection && line.startsWith(SETTING)) {
                assigned(line.substring(SETTING.length()));
            }
        }
        return this;
    }

    Map<String, String> variables() {
        return Map.copyOf(variables);
    }

    private void assigned(String written) {
        if (written.isBlank()) {
            variables.clear();
        }
        words(written).forEach(this::assign);
    }

    private void assign(String assignment) {
        int equals = assignment.indexOf('=');
        if (equals > 0) {
            variables.put(assignment.substring(0, equals), assignment.substring(equals + 1));
        }
    }

    private static List<String> words(String written) {
        List<String> words = new ArrayList<>();
        StringBuilder word = new StringBuilder();
        char quote = 0;
        boolean escaped = false;
        for (char next : written.toCharArray()) {
            if (escaped) {
                word.append(next);
                escaped = false;
            } else if (next == '\\') {
                escaped = true;
            } else if (quote != 0) {
                if (next == quote) {
                    quote = 0;
                } else {
                    word.append(next);
                }
            } else if (next == '"' || next == '\'') {
                quote = next;
            } else if (Character.isWhitespace(next)) {
                flushed(words, word);
            } else {
                word.append(next);
            }
        }
        flushed(words, word);
        return words;
    }

    private static void flushed(List<String> words, StringBuilder word) {
        if (!word.isEmpty()) {
            words.add(word.toString());
            word.setLength(0);
        }
    }
}
