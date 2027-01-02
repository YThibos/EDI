package io.github.ythibos.edi.domain.delivery;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.testing.DeliveryNotes;

class WalkThroughRewriteTest {

    private static final StepAfterLanding HOOK = stop(1, StepKind.LOOK, "looks", "See the hook hold the lamp.");
    private static final StepAfterLanding BEAM = stop(2, StepKind.TEST, null, "See the beam sweep the quay.");

    @Test
    void accountsForAStopTheNoteRepeatsAndForOneItLeavesOutWithAReason() {
        WalkThroughRewrite rewrite = rewriteOf("""
                ## After the merge

                1. Look (looks): See the hook hold the lamp.

                ## Stops left out

                - `step:hang-lamp:2`: a test of the beam proves it
                """);

        assertThat(rewrite.gaps()).isEmpty();
        assertThat(rewrite.replacedStops()).containsExactly(HOOK, BEAM);
        assertThat(rewrite.reasonToLeaveOut(HOOK)).isEmpty();
        assertThat(rewrite.reasonToLeaveOut(BEAM)).contains("a test of the beam proves it");
    }

    @Test
    void keepsAStopWrittenAsATestBeforeAStepSaidWhomItNeeds() {
        assertThat(rewriteOf("## After the merge\n\n1. Look (own device): See the beam sweep the quay.\n2. Look (looks): See the hook hold the lamp.\n").gaps()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "\n## Stops left out\n\n- `step:hang-lamp:2`:\n", "\n## Stops left out\n\n- `step:hang-lamp:2`: -\n", "\n## Stops left out\n\n- `step:hang-lamp:3`: gone\n"})
    void namesTheStopLeftOutWithoutAReasonAndKeepsItOnTheList(String leftOut) {
        WalkThroughRewrite rewrite = rewriteOf("## After the merge\n\n1. Look (looks): See the hook hold the lamp.\n" + leftOut);

        assertThat(rewrite.gaps()).containsExactly("the note leaves out the open stop `step:hang-lamp:2` of the ticket's walk-through, \"Test: See the beam sweep the quay.\","
                + " without a reason, so repeat it word for word as a `Look` under `## After the merge` when it still needs the captain's eyes, or say why it does not"
                + " under `## Stops left out`, as in \"- `step:hang-lamp:2`: step 2 shows the same screen\"");
        assertThat(rewrite.replacedStops()).containsExactly(HOOK);
    }

    @Test
    void replacesNothingFromANoteWhoseStepsCannotBeRead() {
        assertThat(rewriteOf("## After the merge\n\nSee the lamp.\n\n## Stops left out\n\n- `step:hang-lamp:1`: gone\n").replacedStops()).isEmpty();
        assertThat(rewriteOf("# Delivery note\n").replacedStops()).isEmpty();
    }

    private static WalkThroughRewrite rewriteOf(String note) {
        return new WalkThroughRewrite(DeliveryNotes.read(note), List.of(HOOK, BEAM));
    }

    private static StepAfterLanding stop(int number, StepKind kind, String reason, String text) {
        return new StepAfterLanding(new TaskId("hang-lamp"), number, new WrittenStep(kind, reason, text, List.of()));
    }
}
