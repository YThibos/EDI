package io.github.ythibos.edi.domain.delivery;

import java.util.regex.Pattern;

final class Links {

    private static final Pattern LINK = Pattern.compile("!?\\[[^\\]]*]\\([^)]*\\)|<[a-zA-Z][\\w+.-]*:[^>\\s]*>|\\b[a-zA-Z][\\w+.-]*://\\S+");

    private Links() {
    }

    static String removedFrom(String text) {
        return LINK.matcher(text).replaceAll(" ");
    }
}
