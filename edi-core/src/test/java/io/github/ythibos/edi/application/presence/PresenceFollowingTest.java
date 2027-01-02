package io.github.ythibos.edi.application.presence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.adapter.store.LoggedEvent;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.presence.Presence;
import io.github.ythibos.edi.domain.presence.PresenceMode;
import io.github.ythibos.edi.domain.primary.PromptId;
import io.github.ythibos.edi.domain.primary.SessionSource;
import io.github.ythibos.edi.domain.status.StatusKey;
import io.github.ythibos.edi.domain.status.StatusState;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.testing.Cards;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;
import tools.jackson.databind.json.JsonMapper;

class PresenceFollowingTest {

    @TempDir
    private Path directory;

    private TestHome home;

    @BeforeEach
    void prepareAHomeWithToasts() throws IOException {
        home = TestHome.in(directory).registering("projects:\n  - name: harness\n    validation: edi\n    base: main\n")
                .writing("config/machine.yaml", "notify:\n  windowsToast: true\n");
    }

    @Test
    void capsTheWorkersWhileAwayAtTheNumberRunningWhenTheCaptainLeft() {
        WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"), CategoryId.IMPLEMENTATION);
        typed("/afk Carry on with the lamp.");

        Presence away = home.changePresence().away("Carry on with the lamp.");

        assertThat(away.mode()).isEqualTo(PresenceMode.AWAY);
        assertThat(away.mandate().workerCap()).isOne();
        assertThat(home.awayLimit().hasRoomForAnotherWorker()).isFalse();
    }

    @Test
    void leavesWorkersWhoseWindowIsGoneOutOfTheCapWhileAway() {
        WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"), CategoryId.IMPLEMENTATION);
        Worker dead = WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queuedShip("fit-door", "harness", "HRN-6"), CategoryId.IMPLEMENTATION);
        home.runtime().close(dead.window());
        typed("/afk Carry on with the lamp.");

        Presence away = home.changePresence().away("Carry on with the lamp.");

        assertThat(away.mandate().workerCap()).isOne();
        assertThat(home.awayLimit().hasRoomForAnotherWorker()).isFalse();
    }

    @Test
    void notifiesTheCaptainOnceOfEachDecisionAndFailureSinceTheQuietBegan() throws IOException {
        Worker worker = WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"), CategoryId.IMPLEMENTATION);
        home.storing(List.of(WorkerFixtures.queued("choose-lamp", TaskKind.CAPTAIN, "harness", null)));
        home.recordStatus().report(worker.id(), StatusState.BLOCKED, new StatusKey("forge"), null, "The forge login expired.");
        home.clock().advance(Duration.ofSeconds(1));
        home.changePresence().quiet();
        home.recordStatus().report(worker.id(), StatusState.WORKING, null, null, "Fitting the lamp.");
        home.recordStatus().report(worker.id(), StatusState.FAILED, null, null, "The lamp broke.");
        home.raiseDecision().raise(TaskReference.parse("choose-lamp"), Cards.card("Which lamp?"), Actor.PRIMARY);

        home.eventFollowers().followTheLog();
        home.eventFollowers().followTheLog();

        assertThat(home.windowsSide().toasts()).containsExactly("Work on fit-lamp failed | The lamp broke.", "Decision D1 waits on you | Which lamp?");
    }

    @Test
    void notifiesNobodyWhileTheCaptainIsPresent() throws IOException {
        home.storing(List.of(WorkerFixtures.queued("choose-lamp", TaskKind.CAPTAIN, "harness", null)));
        home.raiseDecision().raise(TaskReference.parse("choose-lamp"), Cards.card("Which lamp?"), Actor.PRIMARY);

        home.eventFollowers().followTheLog();

        assertThat(home.windowsSide().toasts()).isEmpty();
    }

    @Test
    void notifiesTheCaptainWhileAwayOfABlockAndOfADraftReadyForReview() throws IOException {
        home.storing(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3")));
        typed("/afk Carry on with the lamp.");
        home.changePresence().away("Carry on with the lamp.");
        home.clock().advance(Duration.ofMinutes(1));
        JsonMapper json = new JsonMapper();

        home.notifyTheCaptain().follow(new LoggedEvent(1, home.clock().now(), Actor.CORE, "StatusReported", new TaskId("fit-lamp"),
                json.createObjectNode().put("state", "blocked").put("text", "The forge login expired.")));
        home.notifyTheCaptain().follow(new LoggedEvent(2, home.clock().now(), Actor.CORE, "DraftRecorded", new TaskId("fit-lamp"),
                json.createObjectNode().put("url", "https://github.com/example-owner/harness/pull/7")));

        assertThat(home.windowsSide().toasts()).containsExactly("Work on fit-lamp is blocked | The forge login expired.",
                "Ready for your review | Work on fit-lamp: https://github.com/example-owner/harness/pull/7");
    }

    @Test
    void endsQuietAndAwayAtTheCaptainsNextTypedMessage() {
        UUID session = typed("Fit the lamp.");
        home.changePresence().quiet();
        home.primaryHooks().promptSubmitted(session, null, PromptId.UNNAMED, "Back from the meeting.", null);
        PresenceMode afterQuiet = home.presenceQuery().current().mode();
        home.primaryHooks().promptSubmitted(session, null, PromptId.UNNAMED, "/afk Carry on with the lamp.", null);
        home.changePresence().away("Carry on with the lamp.");
        home.primaryHooks().promptSubmitted(session, null, PromptId.UNNAMED, "<task-notification>fit-lamp#1 is working</task-notification>", null);
        PresenceMode afterAWake = home.presenceQuery().current().mode();
        home.primaryHooks().promptSubmitted(session, null, PromptId.UNNAMED, "Back from lunch.", null);

        assertThat(afterQuiet).isEqualTo(PresenceMode.PRESENT);
        assertThat(afterAWake).isEqualTo(PresenceMode.AWAY);
        assertThat(home.presenceQuery().current().mode()).isEqualTo(PresenceMode.PRESENT);
    }

    @Test
    void ignoresEventsFromBeforeTheQuietBegan() throws IOException {
        LoggedEvent earlier = new LoggedEvent(1, TestHome.START, Actor.CORE, "DecisionRaised",
                WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3").id(), new JsonMapper().createObjectNode());
        home.storing(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3")));
        home.clock().advance(Duration.ofMinutes(1));
        home.changePresence().quiet();

        home.notifyTheCaptain().follow(earlier);

        assertThat(home.windowsSide().toasts()).isEmpty();
    }

    private UUID typed(String prompt) {
        UUID session = UUID.randomUUID();
        home.primaryHooks().sessionStarted(session, null, SessionSource.LAUNCH);
        home.primaryHooks().promptSubmitted(session, null, PromptId.UNNAMED, prompt, null);
        return session;
    }
}
