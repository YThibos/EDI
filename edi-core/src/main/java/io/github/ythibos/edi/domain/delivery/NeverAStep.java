package io.github.ythibos.edi.domain.delivery;

import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

enum NeverAStep {
    UPDATE("asks for an update of EDI, which is never a step",
            "drop it, and say what the update brings under `## " + DeliveryNote.GOOD_TO_KNOW_HEADING + "`",
            AskedWords.IN_A_PLAIN_ACT + "\\b(?:run|rerun|start|enter|type|execute|use|launch|call|do|with|via)\\s+(?:(?:the|an?|command|both|again)\\s+){0,2}" + AskedWords.EDI_UPDATE
                    + "|\\bafter\\s+(?:an?\\s+|the\\s+)?" + AskedWords.EDI_UPDATE
                    + "|\\b(?:once|after|when)\\s+(?:you\\s+(?:have\\s+)?)?(?:run|ran|running)\\s+" + AskedWords.EDI_UPDATE
                    + "|^(?:(?:after|once|when)\\b[^,\\n]*,\\s+)?" + AskedWords.EDI_UPDATE
                    + "|" + AskedWords.IN_A_PLAIN_ACT
                    + "\\b(?:updat|upgrad|reinstall)(?:e|ing)?\\s+(?:the\\s+)?(?:installed\\s+(?:build|core|edi)\\b|edi\\b(?!['\u2019]))"),
    CHOICE("asks for a choice, which is a decision and never a step",
            "raise it before the done with `edi status needs-decision` and drop it here",
            "^(?:decide|settle|say\\s+(?:whether|which))\\b|^choose\\b(?!.*\\b(?:and|then)\\s+(?:see|check|look|read)\\b)"),
    STORY_PUSH("asks for a story to be pushed, which happens on its own when the merge is recorded",
            "drop it",
            AskedWords.IN_A_PLAIN_ACT + "\\b(?:push|sync|synchronise)\\s+(?:(?!(?:on|beside|of|in|so|that|which|button|badge|service)\\b)[\\w'\u2019-]+\\s+){0,4}" + AskedWords.STORY
                    + "|" + AskedWords.IN_A_PLAIN_ACT + "\\b(?:push|sync|synchronise)\\b[^.;:,\\n]*" + AskedWords.STORY
                    + "\\s+to\\s+(?:the\\s+|its\\s+)?(?:tracker|jira|ticket|issue)\\b"
                    + "|" + AskedWords.IN_A_PLAIN_ACT + "\\b(?:run|rerun|start|do)\\s+(?:the\\s+|an?\\s+)?story\\s+(?:push|sync)\\b"
                    + "|\\b(?:let|see\\s+to\\s+it|make\\s+sure|ensure)\\b[^.;:\\n]{0,40}" + AskedWords.STORY + "\\s+(?:(?:is|are|be|gets?)\\s+)?(?:push|sync)\\w*"
                    + "|" + AskedWords.IN_A_PLAIN_SENTENCE + AskedWords.STORY + "\\s+(?:must|should|has\\s+to|needs?\\s+to)\\s+(?:be\\s+)?(?:push|sync)\\w*"),
    LATER_WORK("names later work, which asks nothing now",
            "write it as a bullet under `## " + DeliveryNote.GOOD_TO_KNOW_HEADING + "`",
            AskedWords.IN_A_PLAIN_SENTENCE + "\\b(?:work|tasks?|slices?|S\\d+|[A-Z]{2,}-\\d+)\\b" + AskedWords.PLAIN_WORDS
                    + "\\b(?:may|can)\\s+(?:now\\s+)?(?:start|begin)\\b(?!\\s+(?:with|by|from)\\s+(?:one|an?|its)\\b)"
                    + "|" + AskedWords.IN_A_PLAIN_SENTENCE + "(?:" + AskedWords.LATER_SLICE + "|\\bS\\d+)\\s+(?:will|shall|may|can|must|needs?|builds?|adds?|brings?|starts?|comes?)\\b"
                    + "|" + AskedWords.IN_A_PLAIN_ACT + "\\b(?:leave|plan|build|start|begin)\\b" + AskedWords.PLAIN_WORDS + AskedWords.LATER_SLICE
                    + "|(?:^|[.;:,]\\s+)(?:which\\s+)?" + AskedWords.PLAIN_WORDS
                    + "\\b(?:comes?|follows?|waits?|left|built|planned)\\s+(?:in|for|to|with|by|until)\\s+(?:a|the)\\s+" + AskedWords.LATER_SLICE);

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
