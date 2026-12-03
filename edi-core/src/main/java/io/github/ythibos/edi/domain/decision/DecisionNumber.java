package io.github.ythibos.edi.domain.decision;

import java.util.List;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;

import io.github.ythibos.edi.domain.AsciiCharacters;

public record DecisionNumber(int value) {

    private static final char PREFIX = 'D';
    private static final int MOST_DIGITS = 9;
    private static final Pattern WRITTEN_IN_TEXT = Pattern.compile("(?<![A-Za-z0-9])D(\\d{1," + MOST_DIGITS + "})(?![A-Za-z0-9])");

    public DecisionNumber {
        if (value < 1) {
            throw new IllegalArgumentException("Decision numbers start at D1: " + value);
        }
    }

    public static boolean isWritten(String text) {
        return text.length() > 1 && text.charAt(0) == PREFIX && isNumber(text.substring(1));
    }

    public static DecisionNumber parse(String text) {
        if (!isWritten(text)) {
            throw new IllegalArgumentException("A decision number is D followed by digits, such as D58: " + text);
        }
        return new DecisionNumber(Integer.parseInt(text.substring(1)));
    }

    public static List<DecisionNumber> namedIn(String text) {
        return WRITTEN_IN_TEXT.matcher(text).results()
                .map(DecisionNumber::numberIn)
                .filter(number -> number > 0)
                .distinct()
                .map(DecisionNumber::new)
                .toList();
    }

    @Override
    public String toString() {
        return PREFIX + Integer.toString(value);
    }

    private static int numberIn(MatchResult written) {
        return Integer.parseInt(written.group(1));
    }

    private static boolean isNumber(String digits) {
        return digits.length() <= MOST_DIGITS && AsciiCharacters.isDigits(digits);
    }
}
