package io.github.ythibos.edi.web.console;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.domain.call.CallKey;
import io.github.ythibos.edi.domain.delivery.WrittenStep;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.StepsAfterLandingListed;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.worker.WorkerId;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;
import io.github.ythibos.edi.web.PresenterFixtures;
import io.github.ythibos.edi.web.access.Caller;
import io.github.ythibos.edi.web.access.NotPermitted;

@Tag("adapter")
class CheckedForYouControllerTest {

    private static final TaskId LAMP = new TaskId("fit-lamp");

    @TempDir
    private Path directory;

    @Test
    void showsTheCaptainWhatWasCheckedForHimAndNoWorker() throws IOException {
        TestHome home = TestHome.in(directory).registering("projects:\n  - name: harness\n    validation: edi\n    base: main\n");
        home.storing(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3")));
        home.events().record(new StepsAfterLandingListed(LAMP, List.of(WrittenStep.unmarked("Read the gateway's health.")), List.of(), List.of()), Actor.CORE, home.clock().now());
        home.checkSteps().checked(new CallKey.OfAStep(LAMP, 1), "gateway health", "it runs", "passed", Actor.PRIMARY);
        CheckedForYouController controller = new CheckedForYouController(home.checkedForTheCaptain(), PresenterFixtures.sitrepConsolePresenter(), home.taskLinks());

        assertThat(controller.checkedForYou(new Caller.Captain())).extracting(checked -> checked.step().check().answer()).containsExactly("it runs");
        assertThatThrownBy(() -> controller.checkedForYou(new Caller.WorkerCaller(new WorkerId(LAMP, 1)))).isInstanceOf(NotPermitted.class);
    }
}
