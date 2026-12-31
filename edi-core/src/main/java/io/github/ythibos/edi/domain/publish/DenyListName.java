package io.github.ythibos.edi.domain.publish;

import java.util.regex.Pattern;

public record DenyListName(String value) {

    private static final Pattern NAME = Pattern.compile("[a-z0-9][a-z0-9-]*");

    public DenyListName {
        if (value == null || !NAME.matcher(value).matches()) {
            throw new IllegalArgumentException("A deny-list is named in lower-case letters, digits and dashes, and " + value + " is not.");
        }
    }

    @Override
    public String toString() {
        return value;
    }
}
