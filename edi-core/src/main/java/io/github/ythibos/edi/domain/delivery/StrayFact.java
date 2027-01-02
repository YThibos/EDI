package io.github.ythibos.edi.domain.delivery;

import java.util.regex.Pattern;

final class StrayFact {

    private static final Pattern WORDS_OF_THE_MARKER = Pattern.compile("\\bmet\\W+once\\b", Pattern.CASE_INSENSITIVE);

    private StrayFact() {
    }

    static boolean isWrittenIn(String text) {
        return WORDS_OF_THE_MARKER.matcher(CodeSpans.removedFrom(text)).find()
                || CodeSpans.contentsIn(text).stream().anyMatch(code -> StepFact.written(code).isPresent());
    }
}
