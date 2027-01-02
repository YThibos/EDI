package io.github.ythibos.edi.web.call;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.domain.delivery.StepAfterLanding;
import io.github.ythibos.edi.domain.delivery.WrittenStep;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.StepsAfterLandingListed;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.domain.worker.WorkerId;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;
import io.github.ythibos.edi.web.Confirmation;
import io.github.ythibos.edi.web.access.Caller;
import io.github.ythibos.edi.web.access.NotPermitted;

@Tag("adapter")
class StepCheckControllerTest {

    private static final TaskId LAMP = new TaskId("fit-lamp");
    private static final CheckRequest PASSED = new CheckRequest("gateway health", "it runs", "passed");
    private static final Caller PRIMARY = new Caller.Primary(UUID.randomUUID());
    private static final Caller CAPTAIN = new Caller.Captain();
    private static final Caller WORKER = new Caller.WorkerCaller(new WorkerId(LAMP, 1));

    @TempDir
    private Path directory;

    private TestHome home;
    private StepCheckController controller;

    @BeforeEach
    void listAStepOfAMergedTask() throws IOException {
        home = TestHome.in(directory).registering("projects:\n  - name: harness\n    validation: edi\n    base: main\n");
        home.storing(List.of(WorkerFixtures.queued("fit-lamp", TaskKind.SHIP, "harness", null)));
        home.events().record(new StepsAfterLandingListed(LAMP, List.of(WrittenStep.unmarked("Read the gateway's health.")), List.of(), List.of()), Actor.CORE, home.clock().now());
        controller = new StepCheckController(home.checkSteps());
    }

    @Test
    void ticksAStepOnThePrimarysCheckAndOpensItAgainWhenTheCaptainPutsItBack() {
        assertThat(controller.checked("step:fit-lamp:1", PASSED, PRIMARY)).isInstanceOf(Confirmation.StepChecked.class);
        assertThat(home.stepsAfterLanding().open()).isEmpty();

        assertThat(controller.putBack("step:fit-lamp:1", CAPTAIN)).isInstanceOf(Confirmation.StepPutBack.class);
        assertThat(home.stepsAfterLanding().open()).extracting(StepAfterLanding::number).containsExactly(1);
    }

    @Test
    void takesTheReasonAStepCouldNotBeChecked() {
        assertThat(controller.notChecked("step:fit-lamp:1", new NotCheckedRequest("The gateway is closed."), PRIMARY)).isInstanceOf(Confirmation.StepNotChecked.class);
        assertThat(home.stepsAfterLanding().open()).hasSize(1);
    }

    @Test
    void keepsAWorkerFromTickingItsOwnStepAndThePrimaryFromPuttingOneBack() {
        assertThatThrownBy(() -> controller.checked("step:fit-lamp:1", PASSED, WORKER)).isInstanceOf(NotPermitted.class);
        assertThatThrownBy(() -> controller.notChecked("step:fit-lamp:1", new NotCheckedRequest("Closed."), WORKER)).isInstanceOf(NotPermitted.class);
        assertThatThrownBy(() -> controller.checked("step:fit-lamp:1", PASSED, CAPTAIN)).isInstanceOf(NotPermitted.class);
        assertThatThrownBy(() -> controller.putBack("step:fit-lamp:1", PRIMARY)).isInstanceOf(NotPermitted.class)
                .hasMessage("Putting a step back on the captain's list is the captain's, given in the EDI console.");
    }

    @Test
    void checksOneStepAtATime() {
        assertThatThrownBy(() -> controller.checked("steps:fit-lamp", PASSED, PRIMARY)).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("A check settles one step at a time, named step:<task>:<number>, such as step:fit-the-lamp:1: steps:fit-lamp");
    }
}
