package io.github.ythibos.edi.application.delivery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.github.ythibos.edi.application.delivery.DoneClaims.ClaimedDone;
import io.github.ythibos.edi.application.dispatch.DispatchOutcome;
import io.github.ythibos.edi.application.fleet.ChangingRequest;
import io.github.ythibos.edi.application.fleet.FleetSnapshot;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.delivery.HeadChecks;
import io.github.ythibos.edi.domain.delivery.MergeRequestAddress;
import io.github.ythibos.edi.domain.delivery.MergeRequestView;
import io.github.ythibos.edi.domain.delivery.Mergeability;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.inbox.InboxMessage;
import io.github.ythibos.edi.domain.publish.RequestText;
import io.github.ythibos.edi.domain.status.StatusKey;
import io.github.ythibos.edi.domain.status.StatusState;
import io.github.ythibos.edi.domain.task.ChangeCause;
import io.github.ythibos.edi.domain.task.StageReached;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskStage;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.ValidationFixtures;
import io.github.ythibos.edi.testing.WorkerFixtures;

@Tag("adapter")
class DeliveredChangingReadyTest {

    private static final TaskId LAMP = new TaskId("fit-lamp");

    @TempDir
    private Path directory;

    private TestHome home;

    @BeforeEach
    void createTheHome() throws IOException {
        home = WorkerFixtures.homeWithProjects(directory);
    }

    @Test
    void aSteerToADeliveredTaskChangesItAndItsNextDoneWaitsForTheSteerAndTheValidationItStarted() throws IOException {
        Request lamp = readyRequest();

        steer("Fit the brass cap as well.");
        TaskStage steered = stage();
        String cap = lamp.copy().write("cap.txt", "brass\n").commit("HRN-3 Fit the cap").head();
        home.forge().movesTheHeadOf(lamp.address(), cap);
        validates(ValidationFixtures.reviewing(LAMP, nextValidation(), cap));

        assertThatThrownBy(() -> done(lamp)).isInstanceOf(Refusal.class)
                .hasMessageContaining("message 1 waits unacknowledged")
                .hasMessageContaining("its validation is still running")
                .hasMessageContaining("edi inbox ack 1");
        home.workerInbox().acknowledge(lamp.worker().id(), 1);
        assertThatThrownBy(() -> done(lamp)).isInstanceOf(Refusal.class).hasMessageNotContaining("message 1")
                .hasMessageContaining("its validation is still running");
        validates(ValidationFixtures.passed(LAMP, nextValidation(), cap));
        done(lamp);

        assertThat(steered).isEqualTo(TaskStage.CHANGING);
        assertThat(home.events().stagesOf(LAMP)).extracting(StageReached::stage, StageReached::reason).containsSubsequence(
                tuple(TaskStage.READY, "its request is ready for review"),
                tuple(TaskStage.CHANGING, "a steer was sent"),
                tuple(TaskStage.DELIVERED, "its worker reported done"),
                tuple(TaskStage.READY, "its request is ready for review"));
        assertThat(home.fleetSnapshot().snapshot().waiting().reviews()).extracting(ready -> ready.delivery().headCommit()).containsExactly(cap);
    }

    @Test
    void aDoneIsRefusedWhileItsRequestConflictsOrItsChecksFailAndADraftIsDeliveredOnceTheyHold() throws IOException {
        Request lamp = draftRequest();
        validates(ValidationFixtures.passed(LAMP, nextValidation(), lamp.head()));
        home.forge().showsTheChecksOf(lamp.address(), HeadChecks.FAILED);
        home.forge().showsTheMergeabilityOf(lamp.address(), Mergeability.CONFLICTING);

        assertThatThrownBy(() -> done(lamp)).isInstanceOf(Refusal.class)
                .hasMessageContaining(lamp.address() + " conflicts with main; merge main into feature/HRN-3 with a merge commit")
                .hasMessageContaining("the checks on " + lamp.address() + " fail on its head");
        assertThat(stage()).isEqualTo(TaskStage.WORKING);

        home.forge().showsTheChecksOf(lamp.address(), HeadChecks.UNDECIDED);
        home.forge().showsTheMergeabilityOf(lamp.address(), Mergeability.MERGEABLE);
        done(lamp);
        assertThat(stage()).isEqualTo(TaskStage.DELIVERED);
    }

    @Test
    void aSteerStoredWhileTheDonesClaimsAreGatheredKeepsTheTaskOutOfDelivered() throws IOException {
        Request lamp = draftRequest();
        home.forge().marksReady(lamp.address());
        validates(ValidationFixtures.passed(LAMP, nextValidation(), lamp.head()));
        home.forge().duringTheNextView(() -> steer("Fit the brass cap as well."));

        assertThatThrownBy(() -> done(lamp)).isInstanceOf(Refusal.class).hasMessageContaining("message 1 waits unacknowledged");
        assertThat(stage()).isEqualTo(TaskStage.WORKING);
        assertThat(home.fleetSnapshot().snapshot().waiting().reviews()).isEmpty();
    }

    @Test
    void aChangeTheCoreMakesReturnsTheTaskToTheCaptainThroughItsWorkerOnce() throws IOException {
        Request lamp = readyRequest();
        home.workerHooks().stopping(lamp.worker().id());

        String fix = lamp.copy().write("lamp.txt", "brass, fixed\n").commit("HRN-3 Fix the lamp").head();
        home.forge().movesTheHeadOf(lamp.address(), fix);
        home.followMerges().watchTheOpenDrafts();
        validates(ValidationFixtures.passed(LAMP, nextValidation(), fix));
        home.followMerges().watchTheOpenDrafts();
        String whyChanging = whyChanging();
        List<InboxMessage> told = home.workerInbox().read(lamp.worker().id());
        home.workerInbox().acknowledge(lamp.worker().id(), 1);
        done(lamp);

        assertThat(home.runtime().typedLines()).containsExactly("EDI_OP: message 1 waiting: run edi inbox");
        assertThat(told).singleElement().extracting(InboxMessage::body).asString()
                .contains("its request's head moved").contains("report done again");
        assertThat(whyChanging).isEqualTo("its request's head moved; steer 1 not acknowledged");
        assertThat(home.events().stagesOf(LAMP)).extracting(StageReached::stage, StageReached::reason).containsSubsequence(
                tuple(TaskStage.READY, "its request is ready for review"),
                tuple(TaskStage.CHANGING, "its request's head moved"),
                tuple(TaskStage.DELIVERED, "its worker reported done"),
                tuple(TaskStage.READY, "its request is ready for review"));
        assertThat(home.fleetSnapshot().snapshot().waiting().reviews()).extracting(ready -> ready.delivery().headCommit()).containsExactly(fix);
    }

    @Test
    void recordingTheSameRequestAgainKeepsItsDeliveredHead() throws IOException {
        Request lamp = readyRequest();
        String delivered = lamp.head();

        MergeRequestView request = home.forge().marksReady(lamp.address());
        home.transaction().executeWithoutResult(_ -> home.deliveryRecords().recorded(LAMP, request, Actor.PRIMARY));
        String keptHead = home.deliveries().of(LAMP).orElseThrow().deliveredHead();
        String fix = lamp.copy().write("lamp.txt", "brass, fixed\n").commit("HRN-3 Fix the lamp").head();
        home.forge().movesTheHeadOf(lamp.address(), fix);
        home.followMerges().watchTheOpenDrafts();

        assertThat(keptHead).isEqualTo(delivered);
        assertThat(stage()).isEqualTo(TaskStage.CHANGING);
        assertThat(whyChanging()).startsWith("its request's head moved");
    }

    @Test
    void aRequestWhoseTextGainsAnAttributionLineLeavesReadyWakesItsWorkerAndComesBackOnceTheLineIsGone() throws IOException {
        Request lamp = readyRequest();

        home.forge().describes(lamp.address(), new RequestText("HRN-3 Fit the lamp", "Fits the lamp.\n\n\uD83E\uDD16 Generated with an AI assistant\n"));
        home.followMerges().watchTheOpenDrafts();
        home.followMerges().watchTheOpenDrafts();

        assertThat(home.eventTypesOf(LAMP).stream().filter("RequestTextRefused"::equals)).hasSize(1);
        assertThat(home.deliveries().of(LAMP).orElseThrow().textRefused()).isTrue();
        assertThat(home.inbox().unacknowledgedOf(LAMP)).singleElement().extracting(InboxMessage::body).asString().startsWith("The text of "
                + lamp.address() + " changed, and the publish check refuses it: line 3 of the description: a \"Generated with\" line")
                .contains("validate again with edi validate; once that passes, report done again with edi status done.")
                .endsWith("Raise a refused place in the title or an acceptance criterion, which the task holds and not the delivery note, with edi"
                        + " status needs-decision instead.");
        assertThat(stage()).isEqualTo(TaskStage.CHANGING);
        assertThat(home.fleetSnapshot().snapshot().waiting().reviews()).isEmpty();
        assertThat(whyChanging()).contains("its text refused by the publish check");

        home.workerInbox().acknowledge(lamp.worker().id(), home.inbox().unacknowledgedOf(LAMP).getFirst().number());
        assertThatThrownBy(() -> done(lamp)).isInstanceOf(Refusal.class)
                .hasMessageContaining("(line 3 of the description: a \"Generated with\" line attributes the work to a tool;");
        assertThat(stage()).isEqualTo(TaskStage.CHANGING);

        home.forge().describes(lamp.address(), new RequestText("HRN-3 Fit the lamp", "Fits the lamp.\n"));
        home.followMerges().watchTheOpenDrafts();
        done(lamp);

        assertThat(home.deliveries().of(LAMP).orElseThrow().textRefused()).isFalse();
        assertThat(stage()).isEqualTo(TaskStage.READY);
        assertThat(home.fleetSnapshot().snapshot().waiting().reviews()).extracting(ready -> ready.task().id()).containsExactly(LAMP);
        assertThat(home.inbox().unacknowledgedOf(LAMP)).isEmpty();
    }

    @Test
    void twoReadingsOfTheSameChangedTextFromOneEarlierSnapshotRefuseItAndWakeTheWorkerOnce() throws IOException {
        readyRequest();
        Delivery seenBeforeTheChange = home.deliveries().of(LAMP).orElseThrow();
        home.forge().describes(seenBeforeTheChange.address(), new RequestText("HRN-3 Fit the lamp", "Fits the lamp.\n\nCo-authored-by: An Assistant <assistant@example.com>\n"));

        home.requestTextWatch().readAgain(seenBeforeTheChange);
        home.requestTextWatch().readAgain(seenBeforeTheChange);

        assertThat(home.eventTypesOf(LAMP).stream().filter("RequestTextRefused"::equals)).hasSize(1);
        assertThat(home.inbox().unacknowledgedOf(LAMP)).hasSize(1);
    }

    @Test
    void aWatchThatReadTheRequestBeforeTheDoneKeepsTheDeliveredHeadTheDoneSet() throws IOException {
        Request lamp = draftRequest();
        home.forge().marksReady(lamp.address());
        validates(ValidationFixtures.passed(LAMP, nextValidation(), lamp.head()));
        home.followMerges().followTheRequestOf(LAMP);
        home.forge().duringTheNextView(() -> done(lamp));

        home.followMerges().watchTheOpenDrafts();

        assertThat(home.deliveries().of(LAMP).orElseThrow().deliveredHead()).isEqualTo(lamp.head());
        assertThat(stage()).isEqualTo(TaskStage.READY);
    }

    @Test
    void aReDoneAfterTheHeadMovedSendsNoSteerToAnObserverBeforeTheRequestIsFollowed() throws IOException {
        Request lamp = readyRequest();
        String fix = lamp.copy().write("lamp.txt", "brass, fixed\n").commit("HRN-3 Fix the lamp").head();
        home.forge().movesTheHeadOf(lamp.address(), fix);
        home.followMerges().watchTheOpenDrafts();
        validates(ValidationFixtures.passed(LAMP, nextValidation(), fix));
        home.workerInbox().acknowledge(lamp.worker().id(), 1);
        ClaimedDone claimed = home.doneClaims().claimsOf(lamp.worker().id());

        home.transaction().executeWithoutResult(_ -> home.handoverStages().delivered(lamp.worker().id(), claimed, Actor.worker(lamp.worker().id()),
                home.clock().now()));
        home.requestStages().observed(LAMP);

        assertThat(home.inbox().unacknowledgedOf(LAMP)).isEmpty();
        assertThat(home.deliveries().of(LAMP).orElseThrow().deliveredHead()).isEqualTo(fix);
        assertThat(stage()).isEqualTo(TaskStage.READY);
    }

    @Test
    void aReDoneOfADeliveredTaskAfterAPushTheWatchHasNotSeenTakesTheNewHeadWithoutASteer() throws IOException {
        Request lamp = draftRequest();
        validates(ValidationFixtures.passed(LAMP, nextValidation(), lamp.head()));
        done(lamp);
        String fix = lamp.copy().write("lamp.txt", "brass, fixed\n").commit("HRN-3 Fix the lamp").head();
        home.forge().movesTheHeadOf(lamp.address(), fix);

        done(lamp);

        assertThat(stage()).isEqualTo(TaskStage.DELIVERED);
        assertThat(home.deliveries().of(LAMP).orElseThrow().deliveredHead()).isEqualTo(fix);
        assertThat(home.inbox().unacknowledgedOf(LAMP)).isEmpty();
        assertThat(home.events().stagesOf(LAMP)).extracting(StageReached::stage).doesNotContain(TaskStage.CHANGING);
    }

    @Test
    void aRequestTheRoundRecordsBetweenTheDoneAndItsFollowGetsTheDeliveredHead() throws IOException {
        Request lamp = draftRequest();
        home.forge().marksReady(lamp.address());
        ClaimedDone claimed = acceptedWithoutItsFollow(lamp);

        home.followMerges().followTheRequestOf(LAMP);
        TaskStage recordedByTheRound = stage();
        home.followMerges().followTheAcceptedRequest(LAMP, claimed.request().orElseThrow());

        assertThat(recordedByTheRound).isEqualTo(TaskStage.DELIVERED);
        assertThat(home.deliveries().of(LAMP).orElseThrow().deliveredHead()).isEqualTo(lamp.head());
        assertThat(stage()).isEqualTo(TaskStage.READY);
    }

    @Test
    void recordingTheAcceptedRequestAfterTheRoundRecordedItGivesItTheDeliveredHead() throws IOException {
        Request lamp = draftRequest();
        ClaimedDone claimed = acceptedWithoutItsFollow(lamp);
        home.followMerges().followTheRequestOf(LAMP);

        home.transaction().executeWithoutResult(_ -> home.deliveryRecords().recordedAsDelivered(LAMP, claimed.request().orElseThrow(), Actor.CORE));

        assertThat(home.deliveries().of(LAMP).orElseThrow().deliveredHead()).isEqualTo(lamp.head());
    }

    @Test
    void aDeliveredRequestIsReadyOnlyOnceItsValidationHasPassedOutOfDraftAndChangesWhenANewValidationStarts() throws IOException {
        Request lamp = draftRequest();
        validates(ValidationFixtures.passed(LAMP, nextValidation(), lamp.head()));
        done(lamp);
        FleetSnapshot delivered = home.fleetSnapshot().snapshot();

        validates(ValidationFixtures.passed(LAMP, nextValidation(), lamp.head()));
        TaskStage passed = stage();
        home.forge().marksReady(lamp.address());
        home.followMerges().watchTheOpenDrafts();
        FleetSnapshot ready = home.fleetSnapshot().snapshot();
        validates(ValidationFixtures.reviewing(LAMP, nextValidation(), lamp.head()));
        FleetSnapshot changing = home.fleetSnapshot().snapshot();

        assertThat(delivered.waiting().reviews()).isEmpty();
        assertThat(delivered.changing()).extracting(ChangingRequest::whyChanging).containsExactly("still a draft");
        assertThat(passed).isEqualTo(TaskStage.DELIVERED);
        assertThat(ready.waiting().reviews()).extracting(review -> review.task().id()).containsExactly(LAMP);
        assertThat(ready.changing()).isEmpty();
        assertThat(stage()).isEqualTo(TaskStage.CHANGING);
        assertThat(changing.waiting().reviews()).isEmpty();
        assertThat(changing.changing()).extracting(ChangingRequest::whyChanging)
                .containsExactly("its head is validated again; its validation is still at work in its Verify and Review stages");
    }

    @Test
    void aReadyRequestWhoseChecksPassedStaysReadyThroughEveryWatch() throws IOException {
        Request lamp = readyRequest();
        home.forge().showsTheChecksOf(lamp.address(), HeadChecks.PASSED);

        home.clock().advance(Duration.ofHours(1));
        home.followMerges().watchTheOpenDrafts();
        FleetSnapshot watched = home.fleetSnapshot().snapshot();

        assertThat(stage()).isEqualTo(TaskStage.READY);
        assertThat(watched.waiting().reviews()).extracting(review -> review.task().id()).containsExactly(LAMP);
        assertThat(watched.changing()).isEmpty();
    }

    @Test
    void aNewCommitOnTheRequestAfterItsDoneChangesIt() throws IOException {
        Request lamp = readyRequest();
        String validated = lamp.head();

        String fix = lamp.copy().write("lamp.txt", "brass, fixed\n").commit("HRN-3 Fix the lamp").head();
        home.forge().movesTheHeadOf(lamp.address(), fix);
        home.followMerges().watchTheOpenDrafts();

        assertThat(stage()).isEqualTo(TaskStage.CHANGING);
        assertThat(whyChanging()).isEqualTo("its request's head moved; its validation passed at " + validated
                + ", not at its request's head; steer 1 not acknowledged");
    }

    @Test
    void anUnacknowledgedSteerChangesTheRequest() throws IOException {
        readyRequest();

        steer("Fit the brass cap as well.");

        assertThat(stage()).isEqualTo(TaskStage.CHANGING);
        assertThat(whyChanging()).isEqualTo("a steer was sent; steer 1 not acknowledged");
    }

    @ParameterizedTest
    @CsvSource({
            "working, , its worker is back at work",
            "resolved, HRN-3-cap, its worker is back at work",
            "failed, , its worker reported failed",
            "blocked, HRN-3-cap, its worker is blocked",
            "needs-decision, HRN-3-cap, its worker asks a question",
            "paused, , its worker paused"
    })
    void anyStatusButDoneAfterTheDoneChangesTheRequest(String state, String key, String why) throws IOException {
        Request lamp = readyRequest();

        home.recordStatus().report(lamp.worker().id(), StatusState.named(state), key == null ? null : new StatusKey(key),
                TestHome.START.plus(Duration.ofHours(1)), "The cap does not fit after all.");

        assertThat(stage()).isEqualTo(TaskStage.CHANGING);
        assertThat(home.events().stagesOf(LAMP)).extracting(StageReached::stage, StageReached::reason).last()
                .isEqualTo(tuple(TaskStage.CHANGING, why));
        assertThat(home.fleetSnapshot().snapshot().waiting().reviews()).isEmpty();
        assertThat(whyChanging()).isEqualTo(why);
    }

    @Test
    void checksNotGreenOnItsHeadTakeTheRequestOutOfReady() throws IOException {
        Request lamp = readyRequest();

        home.forge().showsTheChecksOf(lamp.address(), HeadChecks.FAILED);
        home.followMerges().watchTheOpenDrafts();

        assertThat(stage()).isEqualTo(TaskStage.DELIVERED);
        assertThat(whyChanging()).isEqualTo("checks failing on its head");
    }

    @Test
    void aClosedRequestChangesItsTaskAndLeavesTheReviews() throws IOException {
        Request lamp = readyRequest();

        home.forge().closes(lamp.address());
        home.followMerges().watchTheOpenDrafts();
        FleetSnapshot closed = home.fleetSnapshot().snapshot();

        assertThat(stage()).isEqualTo(TaskStage.CHANGING);
        assertThat(home.events().stagesOf(LAMP).getLast().reason()).isEqualTo("its request was closed");
        assertThat(closed.waiting().reviews()).isEmpty();
        assertThat(closed.changing()).isEmpty();
    }

    private Request readyRequest() throws IOException {
        Request lamp = draftRequest();
        home.forge().marksReady(lamp.address());
        validates(ValidationFixtures.passed(LAMP, nextValidation(), lamp.head()));
        done(lamp);
        assertThat(stage()).isEqualTo(TaskStage.READY);
        return lamp;
    }

    private ClaimedDone acceptedWithoutItsFollow(Request lamp) {
        ClaimedDone claimed = home.doneClaims().verify(lamp.worker().id());
        home.transaction().executeWithoutResult(_ -> home.handoverStages().delivered(lamp.worker().id(), claimed, Actor.worker(lamp.worker().id()),
                home.clock().now()));
        assertThat(home.deliveries().of(LAMP)).isEmpty();
        return claimed;
    }

    private Request draftRequest() throws IOException {
        DispatchOutcome dispatched = DeliveryFixtures.dispatched(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"));
        FixtureRepository copy = DeliveryFixtures.committedIn(dispatched, "lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        Worker worker = dispatched.launched().worker();
        return new Request(dispatched, copy, worker, WorkerFixtures.opensTheDraftOf(home, worker).address());
    }

    private void validates(Validation validation) {
        home.validations().save(validation);
        if (validation.isRunning()) {
            home.inOneTransaction(() -> home.handoverStages().changed(LAMP, ChangeCause.HEAD_VALIDATED_AGAIN, Actor.CORE, home.clock().now()));
        }
        home.requestStages().observed(LAMP);
    }

    private long nextValidation() {
        return home.validations().nextId().value();
    }

    private Worker done(Request lamp) {
        return home.recordStatus().report(lamp.worker().id(), StatusState.DONE, null, null, "Delivered.");
    }

    private void steer(String text) {
        home.steerWorker().steer(TaskReference.parse(LAMP.value()), text, null, Actor.PRIMARY);
    }

    private TaskStage stage() {
        return home.tasks().get(LAMP).stage();
    }

    private String whyChanging() {
        return home.fleetSnapshot().snapshot().changing().getFirst().whyChanging();
    }

    private record Request(DispatchOutcome dispatched, FixtureRepository copy, Worker worker, MergeRequestAddress address) {

        String head() throws IOException {
            return copy.head();
        }
    }
}
