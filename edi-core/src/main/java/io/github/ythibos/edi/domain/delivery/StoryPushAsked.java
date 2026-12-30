package io.github.ythibos.edi.domain.delivery;

import java.util.regex.Pattern;

final class StoryPushAsked {

    private static final String STORY = "\\bstor(?:y|ies)\\b(?:\\s+files?\\b)?";
    private static final String TO_THE_TRACKER = "\\s+to\\s+(?:the\\s+|its\\s+)?(?:tracker|jira|ticket|issue)\\b";
    private static final String PUSH = "\\b(?:push|sync|synchronise)\\b";
    private static final String UP_TO_FOUR_WORDS_ON_IT = "\\s+(?:(?!(?:on|beside|of|in|so|that|which|button|badge|service)\\b)[\\w'\u2019-]+\\s+){0,4}";
    private static final String WORDS_ON_NO_PAGE = AskedWords.wordsWithout(AskedWords.OPENING_A_PAGE);
    private static final String AN_ACT = AskedWords.ACT_START + "(?=" + WORDS_ON_NO_PAGE + PUSH + ")" + AskedWords.PLAIN_WORDS;

    private static final String PUSH_THE_STORY = AN_ACT + PUSH + UP_TO_FOUR_WORDS_ON_IT + STORY;
    private static final String PUSH_IT_TO_THE_TRACKER = AN_ACT + PUSH + "(?:(?![.;:,]\\s)[^\\n])*" + STORY + TO_THE_TRACKER;
    private static final String TAKE_THE_STORY_AND_PUSH_IT = STORY + "[^\\n]*\\b(?:and|then)\\s+" + PUSH + "\\s+(?:it|them)" + TO_THE_TRACKER;
    private static final String RUN_THE_STORY_PUSH = AskedWords.ACT_START + AskedWords.PLAIN_WORDS + "\\b(?:run|rerun|start|do)\\s+(?:the\\s+|an?\\s+)?story\\s+(?:push|sync)\\b";
    private static final String SEE_THAT_THE_STORY_IS_PUSHED = "\\b(?:let|see\\s+to\\s+it|make\\s+sure|ensure)\\b[^.;:\\n]{0,40}" + STORY
            + "\\s+(?:(?:is|are|be|gets?)\\s+)?(?:push|sync)\\w*";
    private static final String THE_STORY_MUST_BE_PUSHED = AskedWords.SENTENCE_START + AskedWords.PLAIN_WORDS + STORY
            + "\\s+(?:must|should|has\\s+to|needs?\\s+to)\\s+(?:be\\s+)?(?:push|sync)\\w*";

    static final Pattern WORDINGS = AskedWords.anyOf(PUSH_THE_STORY, PUSH_IT_TO_THE_TRACKER, TAKE_THE_STORY_AND_PUSH_IT, RUN_THE_STORY_PUSH, SEE_THAT_THE_STORY_IS_PUSHED,
            THE_STORY_MUST_BE_PUSHED);

    private StoryPushAsked() {
    }
}
