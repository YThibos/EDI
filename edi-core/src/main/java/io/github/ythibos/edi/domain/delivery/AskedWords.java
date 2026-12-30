package io.github.ythibos.edi.domain.delivery;

import java.util.regex.Pattern;

final class AskedWords {

    static final String TELLING = "says?|said|shows?|prints?|tells?|names?|marks?|explains?|describes?|mentions?|notice|message";
    static final String OPENING_A_PAGE = "open|find|visit|hover|go\\s+to";
    static final String SENTENCE_START = "(?:^|[.;:,]\\s+)";
    static final String ACT_START = "(?:^|[.;:,]\\s+|\\b(?:and|then)\\s+)";

    private static final int A_LONG_SENTENCE = 200;
    private static final String LOOKING = "see|watch|check|confirm|look|read|judge|press|click|choose|compare";
    private static final String DEPENDING = "that|which|whether|how|why|where|(?<=\\w\\s)when|if|so|before|until|unless";
    private static final String GRANTING = "rights?|permission|access|token|password|sudoers|sudo\\s+line|allow\\w*|grant\\w*|able|let\\s+(?!`)";

    static final String PLAIN_WORDS = wordsWithout(TELLING + "|" + LOOKING + "|" + DEPENDING + "|" + GRANTING);

    private AskedWords() {
    }

    static String wordsWithout(String shut) {
        return "(?:(?!\\b(?:" + shut + ")\\b|[.;:,]\\s)[^\\n]){0," + A_LONG_SENTENCE + "}?";
    }

    static Pattern anyOf(String... wordings) {
        return Pattern.compile(String.join("|", wordings), Pattern.CASE_INSENSITIVE | Pattern.MULTILINE);
    }
}
