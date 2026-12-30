package io.github.ythibos.edi.domain.delivery;

import java.util.regex.Pattern;

final class ActOpening {

    private static final String LEAD_IN = "(?:(?:please|remember\\s+to|then|after\\s+(?:the|this)\\s+merge,?)\\s+)?";
    private static final String SENTENCE = "(?:^\\s*|[.;:,]\\s+)" + LEAD_IN;
    private static final String ACT = "(?:^\\s*|[.;:,]\\s+|\\b(?:and|then)\\s+)" + LEAD_IN;
    private static final String THE_COMMAND = "`?(?:[^`\\n]{0,40}(?:&&|;)\\s*)?(?:\\./)?(?:edi\\s+(?:update|up)|ops/install\\.sh)\\b";
    private static final String A_LATER_SLICE = "(?:later|next|following)\\s+slices?\\b";
    private static final String A_PIECE_OF_WORK = "(?:(?:the\\s+)?next\\s+task|(?:slice\\s+)?S\\d+(?:['\u2019]s\\s+work)?|[A-Z]{2,}-\\d+|(?:the\\s+)?work(?:\\s+on\\s+[^.;:,\\n]{1,60})?)";
    private static final String STARTS_BY_A_CLICK = "\\s+(?:may|can)\\s+(?:now\\s+)?(?:start|begin)\\s+(?:with|by|from)\\s+(?:one|an?|its|hand)\\b";

    private static final String RUN_THE_COMMAND = ACT + "(?:run|rerun|start|enter|type|execute)\\s+" + THE_COMMAND;
    private static final String UPDATE_EDI = ACT + "(?:update|upgrade|reinstall)\\s+(?:the\\s+)?(?:installed\\s+(?:build|core|edi)\\b|edi\\b(?!['\u2019]))";
    private static final String PUSH_THE_STORY = ACT + "(?:push|sync|synchronise)\\s+(?:(?:the|a|each|every|all|its|new|updated)\\s+){0,3}stor(?:y|ies)\\b";
    private static final String A_LATER_SLICE_WILL = SENTENCE + "(?:(?:the|a)\\s+)?" + A_LATER_SLICE + "(?!" + STARTS_BY_A_CLICK + ")\\s+(?:may|can|will|builds?|adds?|brings?)\\b";
    private static final String THE_WORK_MAY_START = SENTENCE + A_PIECE_OF_WORK + "(?!" + STARTS_BY_A_CLICK + ")\\s+(?:may|can)\\s+(?:now\\s+)?(?:start|begin)\\b";
    private static final String START_A_LATER_SLICE = ACT + "(?:start|plan|build)\\s+(?:the|a)\\s+" + A_LATER_SLICE;
    private static final String LEAVE_IT_FOR_A_LATER_SLICE = ACT + "leave\\s+[^.;:,\\n]{1,60}\\s(?:for|to)\\s+(?:the|a)\\s+" + A_LATER_SLICE;
    private static final String DECIDE_IT = "^\\s*(?:decide|settle)\\b";
    private static final String SAY_WHAT_SHOULD_BE = "^\\s*say\\s+(?:whether|which)\\b[^.;:,\\n]*\\b(?:should|(?:is|are)\\s+to)\\s+(?:stay|go|be|stand|remain|keep|say)\\b";
    private static final String CHOOSE_AND_NO_MORE = "^\\s*choose\\s+(?:between|whether|the\\s+wording)\\b"
            + "(?:(?!\\bmust\\b|\\b(?:and|then)\\s+(?:see|check|look|read|watch|confirm|compare|judge)\\b)[^.;:,\\n])*\\.?\\s*$";

    static final Pattern OF_AN_UPDATE = anyOf(RUN_THE_COMMAND, UPDATE_EDI);
    static final Pattern OF_A_CHOICE = anyOf(DECIDE_IT, SAY_WHAT_SHOULD_BE, CHOOSE_AND_NO_MORE);
    static final Pattern OF_A_STORY_PUSH = anyOf(PUSH_THE_STORY);
    static final Pattern OF_LATER_WORK = anyOf(A_LATER_SLICE_WILL, THE_WORK_MAY_START, START_A_LATER_SLICE, LEAVE_IT_FOR_A_LATER_SLICE);

    private ActOpening() {
    }

    private static Pattern anyOf(String... openings) {
        return Pattern.compile(String.join("|", openings), Pattern.CASE_INSENSITIVE | Pattern.MULTILINE);
    }
}
