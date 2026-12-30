package io.github.ythibos.edi.domain.validation;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.domain.delivery.PipelineIntent;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.TaskId;

class RequestDescriptionTest {

    private static final Instant START = Instant.parse("2026-12-04T09:00:00Z");
    private static final CommandEvidence QUICK_CHECKS =
            CommandEvidence.planned(new VerifyCommand(VerifyCheck.QUICK_CHECKS, "./mvnw -B -ntp test -Pfast"), "/logs/quick-checks.log");
    private static final CommandEvidence PUBLISH_CHECK =
            CommandEvidence.planned(new VerifyCommand(VerifyCheck.PUBLISH_CHECK, "edi publish-check --range 1111..2222"), "/logs/publish-check.log");
    private static final String NOTES = """
            Fit the brass lamp to the bow; the brief says to ask before drilling.

            ## Acceptance criteria

            - The lamp hangs the right way up.
            - The lamp is lit at dusk.

            ### Measured

            - It shows from a mile off.

            ## How to verify

            Look at it from the shore.
            """;

    @Test
    void holdsTheAcceptanceCriteriaEachVerifyCommandWithItsResultAndTheDeliveryNote() {
        RequestDescription description = new RequestDescription(AcceptanceCriteria.inTheTasksRecord(NOTES, ""), verified(),
                Optional.of("Fitted and lit.\n"));

        assertThat(description.text()).isEqualTo("""
                ## Acceptance criteria

                - The lamp hangs the right way up.
                - The lamp is lit at dusk.

                ### Measured

                - It shows from a mile off.

                ## Verification

                These checks ran on the head commit 2222:

                - the project's quick checks: passed in 3m 20s
                - the scan for secrets and private details: passed in 4s

                ## Delivery note

                Fitted and lit.""");
    }

    @Test
    void namesNoCommandOfTheHarnessNoCommitRangeAndNoNameOfTheHarness() {
        String text = new RequestDescription(Optional.empty(), verified(), Optional.empty()).text();

        assertThat(text).doesNotContainPattern("(?i)\\bedi\\b").doesNotContain("publish-check", "1111", "..", "`");
    }

    @Test
    void carriesWhatTheDeliveryAddedBeyondTheItemWithItsNote() {
        String note = "Fitted and lit.\n\n## After the merge\n\nNothing.\n\n## Added beyond the item\n\n- D212: a dimmer on the hall switch\n";

        String text = new RequestDescription(Optional.empty(), verified(), Optional.of(note)).text();

        assertThat(text).endsWith("## Delivery note\n\nFitted and lit.\n\n## After the merge\n\nNothing.\n\n## Added beyond the item\n\n"
                + "- D212: a dimmer on the hall switch");
    }

    @Test
    void leavesOutWhatTheTasksRecordDoesNotHoldAndNeverTheWorkersInstructions() {
        RequestDescription description = new RequestDescription(AcceptanceCriteria.inTheTasksRecord("Fit the lamp.", "Drill two holes."), verified(),
                Optional.of("  \n"));

        assertThat(description.text()).startsWith("## Verification\n\nThese checks ran on the head commit 2222:")
                .doesNotContain("Delivery note", "Acceptance criteria", "Fit the lamp.", "Drill two holes.");
    }

    @Test
    void takesTheAcceptanceCriteriaFromTheSpecWhenTheNotesHoldNone() {
        assertThat(AcceptanceCriteria.inTheTasksRecord("Fit the lamp.", "# Spec\n\n## Acceptance criteria ##\n\nIt is lit.\n\n# Next"))
                .contains(new AcceptanceCriteria("It is lit."));
        assertThat(AcceptanceCriteria.inTheTasksRecord("## Acceptance criteria\n\n## Context\n\nNone.", null)).isEmpty();
    }

    @Test
    void keepsAFencedExampleWhoseLinesLookLikeHeadingsInsideTheAcceptanceCriteria() {
        String spec = """
                ## Acceptance criteria

                - The core starts with the lamp lit:

                ```sh
                # start the core
                edi start
                ```

                - The lamp stays lit.

                ## How to verify

                Look at it.
                """;

        assertThat(AcceptanceCriteria.inTheTasksRecord(spec)).map(AcceptanceCriteria::text).contains("""
                - The core starts with the lamp lit:

                ```sh
                # start the core
                edi start
                ```

                - The lamp stays lit.""");
    }

    private static Validation verified() {
        ValidationStage verify = ValidationStage.verifying(List.of(QUICK_CHECKS, PUBLISH_CHECK), false)
                .withEvidence(QUICK_CHECKS.startedAt(START).exitedWith(0, START.plusSeconds(200)))
                .withEvidence(PUBLISH_CHECK.startedAt(START).exitedWith(0, START.plusSeconds(4)));
        return new Validation(new ValidationId(7), new TaskId("fit-lamp"), "2222", new BaseBranch("main"), "1111", new PipelineIntent("Fit the lamp."),
                ValidationRole.RECORD, true, Validation.FIRST_ROUND, ReviewScope.WHOLE_CHANGE, List.of(verify.finished()), ValidationOutcome.RUNNING, START);
    }
}
