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

import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.delivery.WrittenStep;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.StepAfterLandingClosed;
import io.github.ythibos.edi.domain.event.DomainEvent.StepsAfterLandingListed;
import io.github.ythibos.edi.domain.primary.PromptId;
import io.github.ythibos.edi.domain.primary.SessionSource;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;
import io.github.ythibos.edi.web.Confirmation;
import io.github.ythibos.edi.web.access.Caller;

@Tag("adapter")
class CallControllerTest {

    private static final TaskId LAMP = new TaskId("fit-lamp");

    @TempDir
    private Path directory;

    private TestHome home;
    private CallController controller;

    @BeforeEach
    void listTheStepsOfAMergedTask() throws IOException {
        home = TestHome.in(directory).registering("projects:\n  - name: harness\n    validation: edi\n    base: main\n");
        home.storing(List.of(WorkerFixtures.queued("fit-lamp", TaskKind.SHIP, "harness", null)));
        home.events().record(new StepsAfterLandingListed(LAMP, List.of(WrittenStep.unmarked("Run the script."), WrittenStep.unmarked("Restart the gateway.")), List.of(), List.of()), Actor.CORE, home.clock().now());
        controller = new CallController(home.tickACall(), home.captainsWord());
    }

    @Test
    void closesAStepWhenThePrimaryCitesTheWordsTheCaptainTyped() {
        UUID session = sessionWhereTheCaptainTyped("I ran the script.");

        Confirmation closed = controller.tick("step:fit-lamp:1", new TickRequest(null, null, "I ran the script."), new Caller.Primary(session));

        assertThat(closed).isInstanceOf(Confirmation.Ticked.class);
        assertThat(home.events().stepEventsAfterMerges()).filteredOn(StepAfterLandingClosed.class::isInstance).singleElement().isInstanceOfSatisfying(StepAfterLandingClosed.class, step -> {
            assertThat(step.step()).isEqualTo(1);
            assertThat(step.verbatim()).isEqualTo("I ran the script.");
        });
    }

    @Test
    void refusesToCloseAStepOnWordsTheCaptainDidNotType() {
        UUID session = sessionWhereTheCaptainTyped("I ran the script.");

        assertThatThrownBy(() -> controller.tick("step:fit-lamp:1", new TickRequest(null, null, "He did it."), new Caller.Primary(session)))
                .isInstanceOf(Refusal.class);
        assertThatThrownBy(() -> controller.tick("step:fit-lamp:1", null, new Caller.Primary(session)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("cited by the number of their message or by their text");
        assertThat(home.events().stepEventsAfterMerges()).filteredOn(StepAfterLandingClosed.class::isInstance).isEmpty();
    }

    @Test
    void closesAStepFromTheConsoleWithoutCitingAnything() {
        controller.tick("step:fit-lamp:2", null, new Caller.Captain());

        assertThat(home.events().stepEventsAfterMerges()).filteredOn(StepAfterLandingClosed.class::isInstance).singleElement().isInstanceOfSatisfying(StepAfterLandingClosed.class, step -> assertThat(step.step()).isEqualTo(2));
    }

    @Test
    void refusesAStepThatIsNotOpen() {
        assertThatThrownBy(() -> controller.tick("step:fit-lamp:9", null, new Caller.Captain())).isInstanceOf(Refusal.class)
                .hasMessageContaining("no open step 9");
    }

    private UUID sessionWhereTheCaptainTyped(String typed) {
        UUID session = UUID.randomUUID();
        home.primaryHooks().sessionStarted(session, null, SessionSource.LAUNCH);
        home.primaryHooks().promptSubmitted(session, null, PromptId.UNNAMED, typed, null);
        return session;
    }
}
