package io.github.ythibos.edi.domain.delivery;

import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

enum NeverAStep {
    UPDATE("asks for an update of EDI, which is never a step",
            "drop it, and say what the update brings under `## " + DeliveryNote.GOOD_TO_KNOW_HEADING + "`",
            "(?<!\\b(?:names?|says?|shows?|mentions?|about|reads?|offers?|lists?|explains?|describes?|suggests?|how|why)\\s(?:the\\scommand\\s)?`{0,2}(?:\\./)?)"
                    + "\\b(?:edi\\s+(?:update|up)\\b(?!\\s+and\\s+running)|ops/install\\.sh\\b)"
                    + "|\\b(?:updat|upgrad|reinstall)(?:e|ing)?\\s+(?:the\\s+)?(?:installed\\s+(?:build|core|edi)\\b|edi\\b(?!['\u2019]))"),
    CHOICE("asks for a choice, which is a decision and never a step",
            "raise it before the done with `edi status needs-decision` and drop it here",
            "^(?:decide|settle|say\\s+(?:whether|which))\\b|^choose\\b(?!.*\\b(?:and|then)\\s+(?:see|check|look|read)\\b)"),
    STORY_PUSH("asks for a story to be pushed, which happens on its own when the merge is recorded",
            "drop it",
            "\\b(?:push|sync|synchronis)(?:e|es|s|ing)?\\s+(?!(?:button|badge|icon|mark|state|line|count)s?\\b)(?:(?:the|each|every|all|its)\\s+)?(?:[\\w'-]+\\s+){0,2}stor(?:y|ies)\\b"
                    + "|\\bstor(?:y|ies)(?:\\s+files?)?\\s+(?:is|are|be|to\\s+be|get|gets)\\s+(?:push|sync)\\w*"
                    + "|\\b(?:push|sync)\\w*\\b[^\\n]*\\bstor(?:y|ies)\\b[^\\n]*\\bto\\s+(?:the\\s+|its\\s+)?(?:tracker|jira|ticket|issue)\\b"
                    + "|\\bstor(?:y|ies)\\b[^\\n]*\\b(?:push|sync)\\w*\\s+to\\s+(?:the\\s+|its\\s+)?(?:tracker|jira|ticket|issue)\\b"),
    LATER_WORK("names later work, which asks nothing now",
            "write it as a bullet under `## " + DeliveryNote.GOOD_TO_KNOW_HEADING + "`",
            "\\bmay\\s+now\\s+(?:start|begin)\\b"
                    + "|(?:^|[,;.]\\s+)(?!(?:see|open|look|check|read|press|watch|choose)\\b)(?:[\\w-]+\\s+){1,6}(?:may|can)\\s+(?:now\\s+)?(?:start|begin)\\b"
                    + "|(?:^|[,;.]\\s+)(?:(?:the|a)\\s+)?(?:later|next|following)\\s+slices?\\s+\\w"
                    + "|^(?:start|begin|plan|leave|build)\\b[^\\n]*\\b(?:later|next|following)\\s+slices?\\b"
                    + "|\\b(?:comes?|left|built|follows?)\\s+(?:in|for|to|with|by)\\s+(?:a|the)\\s+(?:later|next|following)\\s+slice\\b");

    private final String breaks;
    private final String rewrite;
    private final Pattern words;

    NeverAStep(String breaks, String rewrite, String words) {
        this.breaks = breaks;
        this.rewrite = rewrite;
        this.words = Pattern.compile(words, Pattern.CASE_INSENSITIVE | Pattern.MULTILINE);
    }

    static List<StepGap> gapsOf(int number, String asked) {
        return Arrays.stream(values())
                .filter(never -> never.words.matcher(asked).find())
                .map(never -> new StepGap(number, never.breaks, never.rewrite))
                .toList();
    }
}
