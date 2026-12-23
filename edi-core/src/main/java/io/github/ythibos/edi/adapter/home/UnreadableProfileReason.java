package io.github.ythibos.edi.adapter.home;

import java.util.ArrayList;
import java.util.List;

import io.github.ythibos.edi.domain.validation.ProxyCredentials;
import tools.jackson.core.JacksonException;

final class UnreadableProfileReason {

    private static final String QUOTED_VALUE_START = "String value ('";
    private static final String QUOTED_VALUE_END = "')";
    private static final String QUOTED_LINE_INDENT = "    ";
    private static final String LINE_CAUSE_END = ":";

    private UnreadableProfileReason() {
    }

    static String of(JacksonException unreadable) {
        return withoutQuotedLines(withMaskedValue(unreadable.getOriginalMessage())).strip();
    }

    private static String withMaskedValue(String reason) {
        int start = reason.indexOf(QUOTED_VALUE_START);
        int end = reason.lastIndexOf(QUOTED_VALUE_END);
        if (start < 0 || end < start + QUOTED_VALUE_START.length()) {
            return reason;
        }
        int valueStart = start + QUOTED_VALUE_START.length();
        return reason.substring(0, valueStart) + ProxyCredentials.maskedIn(reason.substring(valueStart, end)) + reason.substring(end);
    }

    private static String withoutQuotedLines(String reason) {
        List<String> kept = new ArrayList<>();
        for (String line : reason.lines().toList()) {
            if (line.startsWith(QUOTED_LINE_INDENT) && !kept.isEmpty()) {
                kept.set(kept.size() - 1, withoutLineCauseEnd(kept.getLast()));
            } else {
                kept.add(line);
            }
        }
        return String.join("\n", kept);
    }

    private static String withoutLineCauseEnd(String line) {
        return line.endsWith(LINE_CAUSE_END) ? line.substring(0, line.length() - LINE_CAUSE_END.length()) : line;
    }
}
