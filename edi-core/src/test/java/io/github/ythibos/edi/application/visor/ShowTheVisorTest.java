package io.github.ythibos.edi.application.visor;

import static io.github.ythibos.edi.testing.Cards.card;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import io.github.ythibos.edi.adapter.store.EventRecorded;
import io.github.ythibos.edi.application.decision.GivenAnswer;
import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.decision.AnswerChannel;
import io.github.ythibos.edi.domain.decision.DecisionNumber;
import io.github.ythibos.edi.domain.decision.OptionKey;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.delivery.PipelineIntent;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.validation.PipelineRun;
import io.github.ythibos.edi.domain.validation.ReviewScope;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.validation.ValidationId;
import io.github.ythibos.edi.domain.validation.ValidationOutcome;
import io.github.ythibos.edi.domain.validation.ValidationRole;
import io.github.ythibos.edi.domain.validation.ValidationStage;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.domain.worker.WorkerActivity;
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
        endTheTurnOf(lamp);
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

    @ParameterizedTest
    @CsvSource({
            "running, review, false, working",
            "awaiting_approval, review, false, working",
            "running, ci, false, working",
            "running, ci, true, idle",
            "completed, , false, idle",
            "failed, test, false, idle",
            "cancelled, review, false, idle" })
    void showsAnIdleWorkersPipelineRunUnderWayUnlessItOnlyWatchesPassedChecksAndTheQuestionOverIt(String status, String step, boolean checksPassed,
            String word) throws IOException {
        Worker lamp = idleWorker();
        home.pipelineRuns().save(lamp.id().task(), new PipelineRun("01RUN", status, step, false, "1111", null, checksPassed), TestHome.START);

        assertThat(shownWithoutAndWithAQuestionOn(lamp)).containsExactly(word + "\n", "question\n");
    }

    @ParameterizedTest
    @CsvSource({ "RUNNING, working", "AWAITING_THE_WORKER, working", "AWAITING_THE_CAPTAIN, working", "PASSED, idle", "FAILED, idle", "SUPERSEDED, idle" })
    void showsAnIdleWorkersOwnValidationUnderWayUntilItEndsAndTheQuestionOverIt(ValidationOutcome outcome, String word) throws IOException {
        home.registering("projects:\n  - name: harness\n    base: main\n    validation: edi\n");
        Worker lamp = idleWorker();
        home.validations().save(validationOf(lamp, outcome));

        assertThat(shownWithoutAndWithAQuestionOn(lamp)).containsExactly(word + "\n", "question\n");
    }

    @ParameterizedTest
    @EnumSource(names = { "BUSY", "IDLE" })
    void neverShowsTheWorkOfADeadWorkerWhateverItsRunRecordsButStillTheQuestion(WorkerActivity activity) throws IOException {
        Worker lamp = activity == WorkerActivity.IDLE ? idleWorker() : servingWorker();
        home.pipelineRuns().save(lamp.id().task(), new PipelineRun("01RUN", "running", "review", false, "1111", null, false), TestHome.START);

        home.runtime().closeEveryWindow();

        assertThat(shownWithoutAndWithAQuestionOn(lamp)).containsExactly("idle\n", "question\n");
    }

    @Test
    void followsTheStartAndTheEndOfAnIdleWorkersPipelineRunInItsRound() throws IOException {
        Worker lamp = WorkerFixtures.dispatched(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"));
        endTheTurnOf(lamp);
        BranchName branch = home.dispatches().of(lamp.id().task()).orElseThrow().branch();

        home.pipeline().runs(branch, new PipelineRun("01RUN", "running", "review", false, "1111", null, false));
        visor.followTheFleet();
        String whileTheRunWorks = shown();
        home.pipeline().runs(branch, new PipelineRun("01RUN", "completed", null, false, "1111", null, false));
        visor.followTheFleet();

        assertThat(whileTheRunWorks).isEqualTo("working\n");
        assertThat(shown()).isEqualTo("idle\n");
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

    private Worker idleWorker() {
        Worker worker = servingWorker();
        endTheTurnOf(worker);
        return worker;
    }

    private void endTheTurnOf(Worker worker) {
        home.workerHooks().sessionStarted(worker.id(), worker.session(), "/transcripts/" + worker.id().task().value() + ".jsonl");
        home.workerHooks().promptSubmitted(worker.id(), "Fit the lamp.", null);
        home.workerHooks().stopping(worker.id());
    }

    private List<String> shownWithoutAndWithAQuestionOn(Worker worker) throws IOException {
        visor.show();
        String withoutAQuestion = shown();
        raise(worker);
        visor.show();
        return List.of(withoutAQuestion, shown());
    }

    private static Validation validationOf(Worker worker, ValidationOutcome outcome) {
        return new Validation(new ValidationId(1), worker.id().task(), "2222", new BaseBranch("main"), "1111", new PipelineIntent("Fit the lamp."),
                ValidationRole.RECORD, true, Validation.FIRST_ROUND, ReviewScope.WHOLE_CHANGE, List.of(ValidationStage.verifying(List.of(), false)), outcome,
                TestHome.START);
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
