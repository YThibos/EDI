package io.github.ythibos.edi.application.fleet;

import static io.github.ythibos.edi.testing.Cards.card;
import static io.github.ythibos.edi.testing.Intakes.captainItem;
import static io.github.ythibos.edi.testing.Intakes.ship;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.application.decision.GivenAnswer;
import io.github.ythibos.edi.domain.board.Board;
import io.github.ythibos.edi.domain.board.BoardFeedback;
import io.github.ythibos.edi.domain.decision.AnswerChannel;
import io.github.ythibos.edi.domain.decision.DecisionNumber;
import io.github.ythibos.edi.domain.decision.OptionKey;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.delivery.ForgeKind;
import io.github.ythibos.edi.domain.delivery.ForgeRepository;
import io.github.ythibos.edi.domain.delivery.HeadChecks;
import io.github.ythibos.edi.domain.delivery.MergeRequestAddress;
import io.github.ythibos.edi.domain.delivery.MergeRequestState;
import io.github.ythibos.edi.domain.delivery.MergeRequestView;
import io.github.ythibos.edi.domain.delivery.Mergeability;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.status.StatusReport;
import io.github.ythibos.edi.domain.status.StatusState;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.testing.BoardRounds;
import io.github.ythibos.edi.testing.Handovers;
import io.github.ythibos.edi.testing.Intakes;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.ValidationFixtures;
import io.github.ythibos.edi.testing.WorkerFixtures;

@Tag("adapter")
class MergedAndAnsweredLeaveTheListTest {

    private static final BaseBranch MAIN = new BaseBranch("main");
    private static final MergeRequestAddress REQUEST =
            new MergeRequestAddress(ForgeRepository.registered(ForgeKind.GITHUB, null, "example-owner/harness"), 7);

    @TempDir
    private Path directory;

    private TestHome home;

    @BeforeEach
    void openTheHome() throws IOException {
        home = TestHome.in(directory).registering(Intakes.REGISTRY).continuingDecisionsFrom(57);
        home.addTask().add(captainItem("lamp-choice", "Choose the lamp"), Actor.PRIMARY);
        home.raiseDecision().raise(new TaskReference.ById(new TaskId("lamp-choice")), card("Which lamp?"), Actor.PRIMARY);
    }

    @Test
    void takesADecisionOffTheListTheMomentItIsAnsweredAndAcrossARestart() throws IOException {
        assertThat(home.fleetSnapshot().snapshot().waiting().decisions()).hasSize(1);

        answerTheLampDecision();
        home.clock().advance(Duration.ofDays(30));

        assertThat(home.fleetSnapshot().snapshot().waiting().isEmpty()).isTrue();
        assertThat(home.restarted().fleetSnapshot().snapshot().waiting().isEmpty()).isTrue();
    }

    @Test
    void takesARequestOffTheListTheMomentItsMergeIsRecorded() {
        Task lamp = deliveredRequest();

        assertThat(home.fleetSnapshot().snapshot().waiting().reviews()).extracting(ready -> ready.task().id()).containsExactly(lamp.id());

        home.deliveries().save(home.deliveries().of(lamp.id()).orElseThrow().observed(request(MergeRequestState.MERGED), MAIN, TestHome.START));

        assertThat(home.fleetSnapshot().snapshot().waiting().reviews()).isEmpty();
    }

    @Test
    void takesARequestOffTheListTheMomentItIsClosed() {
        Task lamp = deliveredRequest();

        home.deliveries().save(home.deliveries().of(lamp.id()).orElseThrow().observed(request(MergeRequestState.CLOSED), MAIN, TestHome.START));

        assertThat(home.fleetSnapshot().snapshot().waiting().reviews()).isEmpty();
    }

    @Test
    void takesABoardOffTheListOnceItsRoundIsAnsweredAndBringsItBackWhenALaterRoundAsksSomething() throws IOException {
        home.addTask().add(ship("lantern", "Rework the lantern"), Actor.PRIMARY);
        Path file = boardFile();
        Board armed = home.boards().arm(new TaskId("lantern"), file.toString(), BoardRounds.asking(2), TestHome.START);

        List<Long> asked = waitingBoards();
        home.boards().update(armed.answeredOnceMore());
        List<Long> answered = waitingBoards();
        Board askingAgain = home.postBoardRound().post(file, BoardRounds.LINK, 1, Actor.PRIMARY);
        List<Long> askedAgain = waitingBoards();
        home.boards().update(askingAgain.answeredOnceMore());

        assertThat(asked).containsExactly(armed.id().value());
        assertThat(answered).isEmpty();
        assertThat(askedAgain).containsExactly(armed.id().value());
        assertThat(waitingBoards()).isEmpty();
    }

    @Test
    void takesABoardOffTheListOnceItEndedOrIsRetired() throws IOException {
        home.addTask().add(ship("lantern", "Rework the lantern"), Actor.PRIMARY);
        Board ended = home.boards().arm(new TaskId("lantern"), boardFile().toString(), BoardRounds.asking(2), TestHome.START);
        home.boards().update(ended.ended(TestHome.START));

        assertThat(waitingBoards()).isEmpty();

        Board retired = home.boards().arm(new TaskId("lantern"), directory.resolve("another.html").toString(), BoardRounds.asking(1), TestHome.START);

        assertThat(waitingBoards()).containsExactly(retired.id().value());

        home.boards().update(retired.retired(TestHome.START));

        assertThat(waitingBoards()).isEmpty();
    }

    @Test
    void keepsABoardOnTheListWhileADecisionItBindsIsOpenAndTakesItOffOnceThatDecisionIsAnswered() {
        home.addTask().add(ship("lantern", "Rework the lantern"), Actor.PRIMARY);
        Board armed = home.boards().arm(new TaskId("lantern"), directory.resolve("board.html").toString(), BoardRounds.binding(new DecisionNumber(58)),
                TestHome.START);

        assertThat(waitingBoards()).containsExactly(armed.id().value());

        answerTheLampDecision();

        assertThat(waitingBoards()).isEmpty();
        assertThat(home.fleetSnapshot().snapshot().waiting().isEmpty()).isTrue();
    }

    @Test
    void takesBoardsOffTheListWhenTheCaptainClosesTheirRoundUnanswered() throws IOException {
        home.addTask().add(ship("lantern", "Rework the lantern"), Actor.PRIMARY);
        Board armed = home.boards().arm(new TaskId("lantern"), boardFile().toString(), BoardRounds.binding(new DecisionNumber(58)), TestHome.START);

        home.receiveBoardFeedback().receive(armed.id(), new BoardFeedback.ClosedEmpty());

        assertThat(waitingBoards()).isEmpty();
    }

    private List<Long> waitingBoards() {
        return home.fleetSnapshot().snapshot().waiting().boards().stream().map(waiting -> waiting.board().id().value()).toList();
    }

    private Task deliveredRequest() {
        Task lamp = WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3");
        Worker worker = WorkerFixtures.servingWorkerOn(home, lamp, CategoryId.IMPLEMENTATION);
        home.deliveries().save(Delivery.of(lamp.id(), request(MergeRequestState.OPEN), MAIN, TestHome.START));
        home.validations().save(ValidationFixtures.passed(lamp.id(), home.validations().nextId().value(), "abc123"));
        home.workers().update(worker.reported(new StatusReport(StatusState.DONE, null, null, "The lamp is fitted."), TestHome.START));
        Handovers.delivered(home, worker.id());
        return lamp;
    }

    private void answerTheLampDecision() {
        home.answerDecision().answer(new TaskReference.ByDecision(new DecisionNumber(58)),
                new GivenAnswer("A: the simple way", new OptionKey('A'), "", AnswerChannel.CONSOLE), Actor.CAPTAIN);
    }

    private Path boardFile() throws IOException {
        Path taskDirectory = Files.createDirectories(home.workersRoot().taskDirectory(new TaskId("lantern")));
        return Files.writeString(taskDirectory.resolve("board.html"), "<!doctype html>\n").toRealPath();
    }

    private static MergeRequestView request(MergeRequestState state) {
        boolean merged = state == MergeRequestState.MERGED;
        return new MergeRequestView(REQUEST, state, false, "feature/HRN-3", "main", "abc123", HeadChecks.PASSED, Mergeability.UNDECIDED, merged ? "def456" : null,
                merged ? TestHome.START : null, List.of());
    }
}
