package io.github.ythibos.edi.domain.delivery;

import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

enum NeverAStep {
    UPDATE("asks for an update of EDI, which is never a step",
            "drop it, and say what the update brings under `## " + DeliveryNote.GOOD_TO_KNOW_HEADING + "`",
            "\\bedi\\s+(?:update|up)\\b(?!\\s+and\\s+running)|\\bops/install\\.sh\\b"
                    + "|\\b(?:updat|upgrad|reinstall)\\w*\\s+(?:the\\s+)?(?:installed\\s+(?:build|core|edi)\\b|edi\\b(?!['\u2019]))"),
    CHOICE("asks for a choice, which is a decision and never a step",
            "raise it before the done with `edi status needs-decision` and drop it here",
            "^(?:decide|settle|say\\s+(?:whether|which))\\b|^choose\\b(?!.*\\b(?:and|then)\\s+(?:see|check|look|read)\\b)"),
    STORY_PUSH("asks for a story to be pushed, which happens on its own when the merge is recorded",
            "drop it",
            "\\b(?:push|sync)\\w*\\b.*\\bstor(?:y|ies)\\b|\\bstor(?:y|ies)\\b.*\\b(?:push|sync)\\w*\\b"),
    LATER_WORK("names later work, which asks nothing now",
            "write it as a bullet under `## " + DeliveryNote.GOOD_TO_KNOW_HEADING + "`",
            "\\b(?:later|next|following)\\s+slices?\\b|\\bmay\\s+(?:now\\s+)?start\\b");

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
