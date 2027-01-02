package io.github.ythibos.edi.application.look;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.application.decision.GivenAnswer;
import io.github.ythibos.edi.application.look.CaptainVisibleChange.Kind;
import io.github.ythibos.edi.domain.decision.AnswerChannel;
import io.github.ythibos.edi.domain.decision.OptionKey;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerAskedToTrust;
import io.github.ythibos.edi.domain.status.StatusState;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.domain.worker.WorkerId;
import io.github.ythibos.edi.testing.Cards;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkEvents;
import io.github.ythibos.edi.testing.WorkerFixtures;

class CaptainsDeltaQueryTest {

    @TempDir
    private Path directory;

    private TestHome home;

    @BeforeEach
    void prepareAHomeWithALamp() throws IOException {
        home = TestHome.in(directory).registering("projects:\n  - name: harness\n    validation: edi\n    base: main\n");
        home.storing(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"), WorkerFixtures.queued("choose-lamp", TaskKind.CAPTAIN, "harness", null),
                WorkerFixtures.queued("survey-lamps", TaskKind.SCOUT, "harness", null)));
    }

    @Test
    void holdsTheLandingButNotTheWorkersRoutineStatusSinceTheLook() {
        at("18:15");
        home.recordTheCaptainsLook().ofTheConsolePageInView();
        at("18:30");
        lamp().landed();
        at("18:40");
        lamp().reported(StatusState.WORKING, null, "Fitting the lamp.");

        assertThat(home.captainsDelta().sinceTheLastLook())
                .extracting(CaptainVisibleChange::kind, CaptainVisibleChange::title, CaptainVisibleChange::at)
                .containsExactly(tuple(Kind.LANDED, "Work on fit-lamp", instant("18:30")));
    }

    @Test
    void listsEachKindOfNewsWithItsReasonInTheOrderItHappened() {
        home.raiseDecision().raise(TaskReference.parse("choose-lamp"), Cards.card("Which lamp?"), Actor.PRIMARY);
        at("18:15");
        home.recordTheCaptainsLook().ofTheSitrepShownInATypedTurn();
        at("18:20");
        lamp().readyForReview();
        at("18:25");
        lamp().reported(StatusState.FAILED, null, "The lamp broke.");
        at("18:30");
        lamp().reported(StatusState.BLOCKED, "forge", "The forge login expired.");
        at("18:35");
        lamp().changing("a steer was sent");
        at("18:40");
        home.answerDecision().answer(TaskReference.parse("choose-lamp"), new GivenAnswer("A", new OptionKey('A'), "", AnswerChannel.CONSOLE), Actor.CAPTAIN);

        assertThat(home.captainsDelta().sinceTheLastLook())
                .extracting(CaptainVisibleChange::kind, CaptainVisibleChange::reason)
                .containsExactly(
                        tuple(Kind.READY, "its request is ready for review"),
                        tuple(Kind.FAILED, "The lamp broke."),
                        tuple(Kind.BLOCKED, "The forge login expired."),
                        tuple(Kind.CHANGING, "a steer was sent"),
                        tuple(Kind.DECISION_ANSWERED_ELSEWHERE, "A"));
    }

    @Test
    void saysWhichDirectoryALaunchWaitsToBeTrustedIn() {
        at("18:15");
        home.recordTheCaptainsLook().ofTheConsolePageInView();
        at("18:20");
        TaskId lamp = new TaskId("fit-lamp");
        home.transaction().executeWithoutResult(_ -> home.events().record(
                new WorkerAskedToTrust(lamp, WorkerId.first(lamp), "/srv/edi-work/tasks/fit-lamp"), Actor.CORE, instant("18:20")));

        assertThat(home.captainsDelta().sinceTheLastLook()).extracting(CaptainVisibleChange::kind, CaptainVisibleChange::reason)
                .containsExactly(tuple(Kind.FAILED, "Claude Code asks whether to trust /srv/edi-work/tasks/fit-lamp"));
    }

    @Test
    void holdsAScoutsReportReadyButNotAShipHandedOverBeforeItsRequestIsReady() {
        at("18:15");
        home.recordTheCaptainsLook().ofTheConsolePageInView();
        at("18:20");
        lamp().handedOver();
        at("18:30");
        WorkEvents.of(home, "survey-lamps").handedOver();

        assertThat(home.captainsDelta().sinceTheLastLook())
                .extracting(CaptainVisibleChange::kind, CaptainVisibleChange::title, CaptainVisibleChange::at)
                .containsExactly(tuple(Kind.REPORT_READY, "Work on survey-lamps", instant("18:30")));
    }

    @Test
    void leavesOutADecisionTheCaptainAnsweredInTheChat() {
        home.raiseDecision().raise(TaskReference.parse("choose-lamp"), Cards.card("Which lamp?"), Actor.PRIMARY);
        at("18:15");
        home.recordTheCaptainsLook().ofTheSitrepShownInATypedTurn();
        at("18:20");

        home.answerDecision().answer(TaskReference.parse("choose-lamp"), new GivenAnswer("A", new OptionKey('A'), "", AnswerChannel.CHAT), Actor.PRIMARY);

        assertThat(home.captainsDelta().sinceTheLastLook()).isEmpty();
    }

    @Test
    void countsTheLastLookWhereverTheCaptainLooked() {
        at("18:10");
        home.recordTheCaptainsLook().ofTheConsolePageInView();
        at("18:20");
        home.recordTheCaptainsLook().ofTheSitrepShownInATypedTurn();
        at("18:25");
        lamp().landed();
        at("18:30");
        home.recordTheCaptainsLook().ofTheConsolePageInView();

        assertThat(home.captainsDelta().sinceTheLastLook()).isEmpty();
    }

    @Test
    void doesNotCountWhatHappenedAtTheMomentOfTheLook() {
        at("18:15");
        lamp().landed();
        home.recordTheCaptainsLook().ofTheConsolePageInView();

        assertThat(home.captainsDelta().sinceTheLastLook()).isEmpty();
    }

    @Test
    void holdsAllTheNewsUntilTheCaptainHasLookedForTheFirstTime() {
        at("18:30");
        lamp().landed();

        assertThat(home.captainsDelta().sinceTheLastLook()).extracting(CaptainVisibleChange::kind).containsExactly(Kind.LANDED);
    }

    private WorkEvents lamp() {
        return WorkEvents.of(home, "fit-lamp");
    }

    private void at(String time) {
        home.clock().advance(Duration.between(home.clock().now(), instant(time)));
    }

    private static Instant instant(String time) {
        return Instant.parse("2026-10-15T" + time + ":00Z");
    }
}
