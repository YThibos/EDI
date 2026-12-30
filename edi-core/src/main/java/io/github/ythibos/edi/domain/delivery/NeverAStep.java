package io.github.ythibos.edi.domain.delivery;

import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

enum NeverAStep {
    UPDATE("asks for an update of EDI, which is never a step",
            "drop it, and say what the update brings under `## " + DeliveryNote.GOOD_TO_KNOW_HEADING + "`",
            UpdateAsked.WORDINGS),
    CHOICE("asks for a choice, which is a decision and never a step",
            "raise it before the done with `edi status needs-decision` and drop it here",
            AskedWords.anyOf("^(?:decide|settle|say\\s+(?:whether|which))\\b|^choose\\b(?!.*\\b(?:and|then)\\s+(?:see|check|look|read)\\b)")),
    STORY_PUSH("asks for a story to be pushed, which happens on its own when the merge is recorded",
            "drop it",
            StoryPushAsked.WORDINGS),
    LATER_WORK("names later work, which asks nothing now",
            "write it as a bullet under `## " + DeliveryNote.GOOD_TO_KNOW_HEADING + "`",
            LaterWorkStated.WORDINGS);

    private final String breaks;
    private final String rewrite;
    private final Pattern wordings;

    NeverAStep(String breaks, String rewrite, Pattern wordings) {
        this.breaks = breaks;
        this.rewrite = rewrite;
        this.wordings = wordings;
    }

    static List<StepGap> gapsOf(int number, String asked) {
        return Arrays.stream(values())
                .filter(never -> never.wordings.matcher(asked).find())
                .map(never -> new StepGap(number, never.breaks, never.rewrite))
                .toList();
    }
}
