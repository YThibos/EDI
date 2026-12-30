package io.github.ythibos.edi.domain.delivery;

final class AskedWords {

    static final String LATER_SLICE = "\\b(?:later|next|following)\\s+slices?\\b";
    static final String STORY = "\\bstor(?:y|ies)\\b(?:\\s+files?\\b)?";
    static final String EDI_UPDATE = "[`'\"]*(?:[^`\\n]{0,40}(?:&&|;)\\s*)?(?:sudo\\s+)?(?:\\./)?(?:edi\\s+(?:update|up)\\b(?!\\s+and\\s+running)|ops/install\\.sh\\b)";

    private static final String SHOWN_OR_SUBORDINATE = "\\b(?:see|watch|check|confirm|look|read|press|click|choose|compare|says?|shows?|tells|names?|marks?"
            + "|explains?|that|which|whether|how|why|if|so|before|until|unless|rights?|permission|access|token|allow\\w*|able)\\b";

    static final String PLAIN_WORDS = "(?:(?!" + SHOWN_OR_SUBORDINATE + ")[^.;:,\\n])*?";
    static final String IN_A_PLAIN_SENTENCE = "(?:^|[.;:,]\\s+)" + PLAIN_WORDS;
    static final String IN_A_PLAIN_ACT = "(?:^|[.;:,]\\s+|\\b(?:and|then)\\s+)" + PLAIN_WORDS;

    private AskedWords() {
    }
}
