package io.github.ythibos.edi.domain.personality;

import java.util.regex.Pattern;

record TypedWord(String text, boolean opensOrEndsItsLine) {

    private static final Pattern CLOSING_BRACKET = Pattern.compile("\\)(?=[.,!?]*$)");

    TypedWord withoutClosingBracket() {
        return new TypedWord(CLOSING_BRACKET.matcher(text).replaceFirst(""), opensOrEndsItsLine);
    }
}
