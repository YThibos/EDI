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

import io.github.ythibos.edi.domain.call.CallKey;
import io.github.ythibos.edi.domain.delivery.AnswerToAnAsk;
import io.github.ythibos.edi.domain.delivery.StepKind;
import io.github.ythibos.edi.domain.delivery.WrittenStep;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.StepsAfterLandingListed;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.worker.WorkerId;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;
import io.github.ythibos.edi.web.Confirmation;
import io.github.ythibos.edi.web.access.Caller;
import io.github.ythibos.edi.web.access.NotPermitted;

@Tag("adapter")
class AskControllerTest {

    private static final TaskId LAMP = new TaskId("fit-lamp");
    private static final String THE_ASK = "step:fit-lamp:1";
    private static final AskAnswerRequest DO_IT = new AskAnswerRequest("do-it");

    @TempDir
    private Path directory;

    private TestHome home;
    private AskController controller;

    @BeforeEach
    void listAnAskOfAMergedTask() throws IOException {
        home = TestHome.in(directory).registering("projects:\n  - name: harness\n    validation: edi\n    base: main\n");
        home.storing(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3")));
        home.events().record(new StepsAfterLandingListed(LAMP, List.of(new WrittenStep(StepKind.WORD, "server", "Make the folder.", List.of())), List.of(), List.of()),
                Actor.CORE, home.clock().now());
        controller = new AskController(home.answerAnAsk());
    }

    @Test
    void takesTheAnswerOfTheSignedInCaptain() {
        assertThat(controller.answer(THE_ASK, DO_IT, new Caller.Captain()))
                .isEqualTo(new Confirmation.AskAnswered(new CallKey.OfAStep(LAMP, 1), AnswerToAnAsk.DO_IT));
        assertThat(home.stepsAfterLanding().asksToCarryOut()).hasSize(1);
    }

    @Test
    void keepsThePrimaryAndAWorkerFromGivingTheCaptainsWord() {
        assertThatThrownBy(() -> controller.answer(THE_ASK, DO_IT, new Caller.Primary(UUID.randomUUID()))).isInstanceOf(NotPermitted.class)
                .hasMessage("Answering an ask for the captain's word is the captain's, given in the EDI console.");
        assertThatThrownBy(() -> controller.answer(THE_ASK, DO_IT, new Caller.WorkerCaller(new WorkerId(LAMP, 1)))).isInstanceOf(NotPermitted.class);
        assertThat(home.stepsAfterLanding().asksToCarryOut()).isEmpty();
    }

    @Test
    void takesOnlyOneOfTheThreeAnswers() {
        assertThatThrownBy(() -> controller.answer(THE_ASK, new AskAnswerRequest("yes"), new Caller.Captain())).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("An ask for the captain's word is answered with do-it, myself or not-now, not yes.");
    }
}
