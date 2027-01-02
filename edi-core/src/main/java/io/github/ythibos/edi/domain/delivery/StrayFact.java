package io.github.ythibos.edi.domain.delivery;

import java.util.Locale;
import java.util.regex.Pattern;

final class StrayFact {

    private static final Pattern BETWEEN_WORDS = Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final Pattern WORDS_OF_THE_MARKER = Pattern.compile("(?<![^ ])met ?once(?![^ ])");

    private StrayFact() {
    }

    static boolean isWrittenIn(String text) {
        return holdsTheWordsOfTheMarker(text) || holdsAFactInACodeSpan(text);
    }

    private static boolean holdsTheWordsOfTheMarker(String text) {
        return WORDS_OF_THE_MARKER.matcher(wordsOf(text)).find();
    }

    private static String wordsOf(String text) {
        return BETWEEN_WORDS.matcher(text).replaceAll(" ").toLowerCase(Locale.ROOT);
    }

    private static boolean holdsAFactInACodeSpan(String text) {
        return CodeSpans.contentsIn(text).stream().anyMatch(code -> StepFact.written(code).isPresent());
    }
}
