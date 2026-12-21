package io.github.ythibos.edi.application.visor;

import static io.github.ythibos.edi.testing.Cards.card;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.adapter.store.EventRecorded;
import io.github.ythibos.edi.application.decision.GivenAnswer;
import io.github.ythibos.edi.domain.decision.AnswerChannel;
import io.github.ythibos.edi.domain.decision.DecisionNumber;
import io.github.ythibos.edi.domain.decision.OptionKey;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

@Tag("adapter")
class ShowTheVisorTest {

    private static final DecisionNumber FIRST_DECISION = new DecisionNumber(58);

    @TempDir
    private Path directory;

    private TestHome home;
    private ShowTheVisor visor;

    @BeforeEach
    void openTheHome() throws IOException {
        home = WorkerFixtures.homeWithProjects(directory).continuingDecisionsFrom(57);
        visor = home.showTheVisor();
    }

    @Test
    void showsIdleWhenTheCoreStartsOnAQuietFleet() throws IOException {
        visor.coreStarted();

        assertThat(shown()).isEqualTo("idle\n");
    }

    @Test
    void showsWorkingWhileAWorkerIsBusyAndIdleOnceItsTurnEnded() throws IOException {
        Worker lamp = servingWorker();

        visor.show();
        String whileBusy = shown();
        home.workerHooks().sessionStarted(lamp.id(), lamp.session(), "/transcripts/lamp.jsonl");
        home.workerHooks().promptSubmitted(lamp.id(), "Fit the lamp.", null);
        home.workerHooks().stopping(lamp.id());
        visor.show();

        assertThat(whileBusy).isEqualTo("working\n");
        assertThat(shown()).isEqualTo("idle\n");
    }

    @Test
    void showsTheQuestionOverTheWorkWhileADecisionIsOpenAndTheWorkAfterItsAnswer() throws IOException {
        Worker lamp = servingWorker();

        raise(lamp);
        visor.show();
        String whileOpen = shown();
        answer();
        visor.show();

        assertThat(whileOpen).isEqualTo("question\n");
        assertThat(shown()).isEqualTo("working\n");
    }

    @Test
    void showsTheQuestionOnceTheFleetChangeThatRaisedItIsRecorded() throws IOException {
        Worker lamp = servingWorker();

        raise(lamp);
        visor.fleetChanged(new EventRecorded(1));
        visor.close();

        assertThat(shown()).isEqualTo("question\n");
    }

    @Test
    void showsIdleOnACleanShutdownAndKeepsItWhateverChangesAfterwards() throws IOException {
        Worker lamp = servingWorker();
        visor.show();

        visor.coreStopping();
        raise(lamp);
        visor.show();

        assertThat(shown()).isEqualTo("idle\n");
    }

    @Test
    void stopsCleanlyWhenTheIdleVisorCannotBeWritten() throws IOException {
        Files.createDirectories(home.home().visorState().resolve("occupied"));

        assertThatCode(visor::coreStopping).doesNotThrowAnyException();
    }

    private Worker servingWorker() {
        Task lamp = WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3");
        return WorkerFixtures.servingWorkerOn(home, lamp, CategoryId.IMPLEMENTATION);
    }

    private void raise(Worker worker) {
        home.raiseDecision().raise(new TaskReference.ById(worker.id().task()), card("Which lamp?"), Actor.PRIMARY);
    }

    private void answer() {
        home.answerDecision().answer(new TaskReference.ByDecision(FIRST_DECISION), new GivenAnswer("D58 A", new OptionKey('A'), "", AnswerChannel.CHAT),
                Actor.PRIMARY);
    }

    private String shown() throws IOException {
        return Files.readString(home.home().visorState());
    }
}
