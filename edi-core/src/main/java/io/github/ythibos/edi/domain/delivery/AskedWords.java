package io.github.ythibos.edi.domain.delivery;

import java.util.regex.Pattern;

final class AskedWords {

    static final String SENTENCE_START = "(?:^|[.;:,]\\s+)";
    static final String ACT_START = "(?:^|[.;:,]\\s+|\\b(?:and|then)\\s+)";

    private static final int A_LONG_SENTENCE = 200;
    private static final String A_MACHINE = "(?:desktop|laptop|machine|server|computer|terminal|shell|prompt|session)s?";
    private static final String TELLING = "says?|said|shows?|prints?|tells?|names?|marks?|explains?|describes?|mentions?|offers?";
    private static final String LOOKING = "see|watch|check|confirm|look|read|judge|press|click|choose|compare";
    private static final String OPENING_A_PAGE = "(?<=^|[.;:,]\\s|\\band\\s|\\bthen\\s)(?:open|find|visit|hover)(?!\\s+(?:[\\w'-]+\\s+){0,2}" + A_MACHINE + "\\b)";
    private static final String DEPENDING = "that|which|whether|how|why|where|(?<=\\w\\s)when|if|so|before|until|unless";
    private static final String GRANTING = "give|grant\\w*|permit\\w*|authori[sz]\\w*|allow\\w*|enable|entitle|able|sudoers|sudo\\s+line|(?:rights?|permission|access|token)\\s+(?:to|for)"
            + "|let(?!\\s+(?:`|(?:the|each|every|both)\\s+(?:\\w+\\s+)?" + A_MACHINE + "\\b))";

    static final String PLAIN_WORDS = wordsWithout(TELLING + "|" + LOOKING + "|" + OPENING_A_PAGE + "|" + DEPENDING + "|" + GRANTING);

    private AskedWords() {
    }

    static String wordsWithout(String shut) {
        return "(?:(?!\\b(?:" + shut + ")(?!\\w)|[.;:,]\\s)[^\\n]){0," + A_LONG_SENTENCE + "}?";
    }

    static Pattern anyOf(String... wordings) {
        return Pattern.compile(String.join("|", wordings), Pattern.CASE_INSENSITIVE | Pattern.MULTILINE);
    }
}
