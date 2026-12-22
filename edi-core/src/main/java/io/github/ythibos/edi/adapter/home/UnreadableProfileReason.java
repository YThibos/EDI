package io.github.ythibos.edi.adapter.home;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.ythibos.edi.domain.validation.ProxyCredentials;
import tools.jackson.core.JacksonException;

final class UnreadableProfileReason {

    private static final Pattern QUOTED_VALUE = Pattern.compile("(?<=String value \\(').*(?='\\))", Pattern.DOTALL);
    private static final Pattern QUOTED_LINES = Pattern.compile(":(\\R {4}.*)+");

    private UnreadableProfileReason() {
    }

    static String of(JacksonException unreadable) {
        return withoutQuotedLines(withMaskedValue(unreadable.getOriginalMessage())).strip();
    }

    private static String withMaskedValue(String reason) {
        return QUOTED_VALUE.matcher(reason).replaceFirst(value -> Matcher.quoteReplacement(ProxyCredentials.maskedIn(value.group())));
    }

    private static String withoutQuotedLines(String reason) {
        return QUOTED_LINES.matcher(reason).replaceAll("");
    }
}
