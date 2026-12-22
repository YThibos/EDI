package io.github.ythibos.edi.adapter.pipeline;

import java.util.HashMap;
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
        UnitWordReader.wordsOf(written).forEach(this::assign);
    }

    private void assign(String assignment) {
        int equals = assignment.indexOf('=');
        if (equals > 0) {
            variables.put(assignment.substring(0, equals), assignment.substring(equals + 1));
        }
    }
}
