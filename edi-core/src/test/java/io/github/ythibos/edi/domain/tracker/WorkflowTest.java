package io.github.ythibos.edi.domain.tracker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.List;

import org.junit.jupiter.api.Test;

class WorkflowTest {

    private static final Workflow WORKFLOW = new Workflow(List.of("To Do", "In Progress", "In Review", "Testing", "Done"));
    @Test
    void isAtAStatusWhateverItsCaseOrSpacing() {
        assertThat(WORKFLOW.isAt(" in review ", "In Review")).isTrue();
        assertThat(WORKFLOW.isAt("Testing", "In Review")).isFalse();
    }

    @Test
    void hasReachedATargetAtItOrBeyondItButNotFromAStatusOutsideTheWorkflow() {
        assertThat(WORKFLOW.hasReached("testing", "Testing")).isTrue();
        assertThat(WORKFLOW.hasReached("Done", "Testing")).isTrue();
        assertThat(WORKFLOW.hasReached("In Review", "Testing")).isFalse();
        assertThat(WORKFLOW.hasReached("Blocked", "Testing")).isFalse();
    }

    @Test
    void refusesAWorkflowWithoutStatusesOrWithARepeatedOne() {
        assertThatIllegalArgumentException().isThrownBy(() -> new Workflow(List.of())).withMessageContaining("in their forward order");
        assertThatIllegalArgumentException().isThrownBy(() -> new Workflow(List.of("To Do", "to do"))).withMessageContaining("each status once");
        assertThatIllegalArgumentException().isThrownBy(() -> WORKFLOW.requireStatus("Released")).withMessageContaining("not a status of the workflow");
    }
}
