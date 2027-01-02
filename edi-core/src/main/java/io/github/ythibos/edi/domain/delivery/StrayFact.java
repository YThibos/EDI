package io.github.ythibos.edi.domain.delivery;

import java.util.regex.Pattern;

final class StrayFact {

    private static final String SPAN = "`";
    private static final Pattern MISWRITTEN_MARKER = Pattern.compile("\\bmet\\s+once\\s?[:" + SPAN + "]", Pattern.CASE_INSENSITIVE);

    private StrayFact() {
    }

    static boolean isWrittenIn(String text) {
        return MISWRITTEN_MARKER.matcher(CodeSpans.replacedIn(text, SPAN)).find()
                || CodeSpans.contentsIn(text).stream().anyMatch(code -> StepFact.written(code).isPresent());
    }
}
