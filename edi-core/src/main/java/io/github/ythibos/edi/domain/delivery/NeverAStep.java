package io.github.ythibos.edi.domain.delivery;

import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

enum NeverAStep {
    UPDATE("asks for an update of EDI, which is never a step",
            "drop it, and say what the update brings under `## " + DeliveryNote.GOOD_TO_KNOW_HEADING + "`",
            ActOpening.OF_AN_UPDATE),
    CHOICE("asks for a choice, which is a decision and never a step",
            "raise it before the done with `edi status needs-decision` and drop it here",
            ActOpening.OF_A_CHOICE),
    STORY_PUSH("asks for a story to be pushed, which happens on its own when the merge is recorded",
            "drop it",
            ActOpening.OF_A_STORY_PUSH),
    LATER_WORK("names later work, which asks nothing now",
            "write it as a bullet under `## " + DeliveryNote.GOOD_TO_KNOW_HEADING + "`",
            ActOpening.OF_LATER_WORK);

    private final String breaks;
    private final String rewrite;
    private final Pattern opening;

    NeverAStep(String breaks, String rewrite, Pattern opening) {
        this.breaks = breaks;
        this.rewrite = rewrite;
        this.opening = opening;
    }

    static List<StepGap> gapsOf(int number, String asked) {
        return Arrays.stream(values())
                .filter(never -> never.opening.matcher(asked).find())
                .map(never -> new StepGap(number, never.breaks, never.rewrite))
                .toList();
    }
}
