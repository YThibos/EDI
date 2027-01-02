package io.github.ythibos.edi.domain.validation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.testing.ValidationFixtures;

class FindingsMessageTest {

    private static final Validation VALIDATION = ValidationFixtures.reviewing(new TaskId("fit-lamp"), 12, "2222");

    @ParameterizedTest
    @EnumSource(names = {"REVIEW", "VERIFY"})
    void saysThatARepairStartsWithTheTestThatFailsWithoutItOrSaysWhyNoTestCanShowIt(StageName stage) {
        assertThat(messageOfAFindingRaisedBy(stage).lines())
                .contains("A repair starts with the test that fails without it, or its commit message says why no test can show it.");
    }

    @ParameterizedTest
    @EnumSource(names = {"REVIEW", "VERIFY"})
    void asksForTheOtherPlacesThatHoldTheSameRuleAndWhetherEachWasChangedOrChecked(StageName stage) {
        assertThat(messageOfAFindingRaisedBy(stage).lines())
                .contains("Name in the repair's commit message the other places that hold the same rule, and for each whether you changed or checked it.");
    }

    private static String messageOfAFindingRaisedBy(StageName stage) {
        ValidationStage raised = VALIDATION.stage(stage).orElseThrow()
                .reviewed(List.of(Finding.raised(FindingSeverity.ERROR, "lamp.txt", 1, "The lamp is fitted upside down.", FindingAction.FIX)));
        FindingsMessage message = new FindingsMessage(VALIDATION.withStage(raised), stage);
        assertThat(message.isDue()).isTrue();
        return message.text();
    }
}
