package io.github.ythibos.edi.application.tracker;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.adapter.tracker.TrackerUnavailable;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.event.DomainEvent.TicketTransitioned;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.tracker.TicketWalk;
import io.github.ythibos.edi.domain.wake.WakeKind;
import io.github.ythibos.edi.testing.MachineFixture;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.TrackerFixtures;
import io.github.ythibos.edi.testing.WorkEvents;
import io.github.ythibos.edi.testing.WorkerFixtures;

class FollowTicketsTest {

    private static final TaskId LAMPS = new TaskId("fix-lamps");

    @TempDir
    private Path directory;

    private TestHome home;

    @BeforeEach
    void storeTrackedWork() throws IOException {
        home = TrackerFixtures.laptopHome(directory);
        home.storing(List.of(WorkerFixtures.queuedShip("fix-lamps", "service", "SVC-40"), WorkerFixtures.queuedShip("plan-week", "service", "SVC-1"),
                WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3")));
    }

    @Test
    void placesTheTicketInTheSprintLinksTheDraftAndMovesTheTicketAfterTheMerge() {
        WorkEvents.of(home, "fix-lamps").dispatchedTo(1, "feature/SVC-40");
        home.eventFollowers().followTheLog();
        assertThat(home.jira().sprintOf("SVC-40")).isEqualTo("Sprint 7");

        WorkEvents.of(home, "fix-lamps").deliveredAsADraft();
        home.eventFollowers().followTheLog();
        assertThat(home.jira().linksOf("SVC-40")).containsExactly(WorkEvents.DRAFT.url());

        WorkEvents.of(home, "fix-lamps").merged();
        home.eventFollowers().followTheLog();
        assertThat(home.jira().statusOf("SVC-40")).isEqualTo("Testing");

        assertThat(home.eventTypesOf(LAMPS)).containsSubsequence("TicketAddedToSprint", "TicketLinked", "TicketTransitioned");
    }

    @Test
    void movesTheTicketThroughTheProfilesStatusesAsTheStageMovesAndJoinsTheSprintOnceReady() {
        WorkEvents.of(home, "fix-lamps").dispatchedTo(1, "feature/SVC-40");
        home.eventFollowers().followTheLog();
        assertThat(home.jira().statusOf("SVC-40")).isEqualTo("In Progress");

        home.jira().endsTheSprint();
        WorkEvents.of(home, "fix-lamps").handedOver();
        home.eventFollowers().followTheLog();
        assertThat(home.jira().statusOf("SVC-40")).isEqualTo("In Progress");

        WorkEvents.of(home, "fix-lamps").readyForReview().changing("a steer was sent").readyForReview();
        home.eventFollowers().followTheLog();
        assertThat(home.jira().statusOf("SVC-40")).isEqualTo("In Review");

        WorkEvents.of(home, "fix-lamps").merged();
        home.eventFollowers().followTheLog();
        assertThat(home.jira().statusOf("SVC-40")).isEqualTo("Testing");
        assertThat(home.events().ofTask(LAMPS).stream().filter(event -> event.isA(TicketTransitioned.class)).map(event -> event.text("to")))
                .containsExactly("In Progress", "In Review", "Testing");
    }

    @Test
    void addsATicketReadyForReviewToTheSprintWhenItJoinedNoneAtItsStart() {
        home.jira().endsTheSprint();
        WorkEvents.of(home, "fix-lamps").dispatchedTo(1, "feature/SVC-40");
        home.eventFollowers().followTheLog();
        assertThat(home.jira().sprintOf("SVC-40")).isNull();

        home.jira().startsTheSprint("Sprint 8");
        WorkEvents.of(home, "fix-lamps").handedOver().readyForReview();
        home.eventFollowers().followTheLog();

        assertThat(home.jira().sprintOf("SVC-40")).isEqualTo("Sprint 8");
    }

    @Test
    void movesATicketAlreadyPastItsWorkingStatusBackWhenALaterSliceStarts() {
        home.jira().holding("SVC-40", "Harbour lamps", "Testing");

        WorkEvents.of(home, "fix-lamps").dispatchedTo(1, "feature/SVC-40");
        home.eventFollowers().followTheLog();

        assertThat(home.jira().statusOf("SVC-40")).isEqualTo("In Progress");
    }

    @Test
    void neverMovesATicketBackWhenItsRequestIsReadyOrMergedAfterTheCaptainMovedItOn() {
        WorkEvents.of(home, "fix-lamps").dispatchedTo(1, "feature/SVC-40");
        home.eventFollowers().followTheLog();
        home.jira().holding("SVC-40", "Harbour lamps", "Done");

        WorkEvents.of(home, "fix-lamps").handedOver().readyForReview().merged();
        home.eventFollowers().followTheLog();

        assertThat(home.jira().statusOf("SVC-40")).isEqualTo("Done");
    }

    @Test
    void wakesThePrimaryWhenAWalkStopsOnItsWay() {
        WorkEvents.of(home, "fix-lamps").dispatchedTo(1, "feature/SVC-40");
        home.eventFollowers().followTheLog();
        home.jira().stopsTheNextWalkWith(new TicketWalk.Stopped("In Progress", List.of(), "no transition leads on from In Progress"));

        WorkEvents.of(home, "fix-lamps").handedOver().readyForReview();
        home.eventFollowers().followTheLog();

        assertThat(home.wakes().unacknowledged()).singleElement().satisfies(queued -> assertThat(queued.wake().detail())
                .isEqualTo("the move into review of SVC-40: SVC-40 stopped at In Progress before taking a step on its way to"
                        + " In Review: no transition leads on from In Progress."));
    }

    @Test
    void wakesThePrimaryWhenTheProfileNamesNoStatusForTheStage() throws IOException {
        home.writing("config/machine.yaml", MachineFixture.LAPTOP.profile().replace("  readyForReviewStatus: In Review\n", ""));
        WorkEvents.of(home, "fix-lamps").dispatchedTo(1, "feature/SVC-40").handedOver().readyForReview();

        home.eventFollowers().followTheLog();

        assertThat(home.wakes().unacknowledged()).singleElement().satisfies(queued -> assertThat(queued.wake().detail())
                .isEqualTo("the move into review of SVC-40: The machine profile names no tracker.readyForReviewStatus,"
                        + " the status a ticket moves to once its request is ready for review."));
    }

    @Test
    void recordsARefusedUpdateOnceWhenAnotherUpdateOfTheSameEventMeetsAnOutage() throws IOException {
        home.writing("config/machine.yaml", MachineFixture.LAPTOP.profile().replace("  readyForReviewStatus: In Review\n", ""));
        home.jira().endsTheSprint();
        WorkEvents.of(home, "fix-lamps").dispatchedTo(1, "feature/SVC-40").handedOver();
        home.eventFollowers().followTheLog();

        home.jira().startsTheSprint("Sprint 8");
        home.jira().failsNextWith(new TrackerUnavailable("JIRA at tracker.example.org cannot be reached for the sprint of SVC-40: ConnectException."));
        WorkEvents.of(home, "fix-lamps").readyForReview();
        home.eventFollowers().followTheLog();
        home.eventFollowers().followTheLog();

        assertThat(home.jira().sprintOf("SVC-40")).isEqualTo("Sprint 8");
        assertThat(home.eventTypesOf(LAMPS)).filteredOn("TicketUpdateRefused"::equals).hasSize(1);
        assertThat(home.wakes().unacknowledged()).singleElement().satisfies(queued -> assertThat(queued.wake().detail())
                .startsWith("the move into review of SVC-40: The machine profile names no tracker.readyForReviewStatus"));
    }

    @Test
    void neverTouchesAnEvergreenTicketOrAnEdiNativeKey() {
        WorkEvents.of(home, "plan-week").dispatchedTo(1, "chore/SVC-1").deliveredAsADraft().handedOver().readyForReview().merged();
        WorkEvents.of(home, "fit-lamp").dispatchedTo(1, "feature/HRN-3").deliveredAsADraft().handedOver().readyForReview().merged();

        home.eventFollowers().followTheLog();

        assertThat(home.jira().sprintOf("SVC-1")).isNull();
        assertThat(home.jira().statusOf("SVC-1")).isEqualTo("In Progress");
        assertThat(home.eventTypesOf(new TaskId("plan-week"))).noneMatch(type -> type.startsWith("Ticket"));
        assertThat(home.eventTypesOf(new TaskId("fit-lamp"))).noneMatch(type -> type.startsWith("Ticket"));
    }

    @Test
    void booksTimeOnAnEvergreenTicketButMovesOnlyTheShippedTicketAfterTheMerges() throws IOException {
        WorkEvents.of(home, "plan-week").dispatchedTo(1, "chore/SVC-1").deliveredAsADraft().merged();
        WorkEvents.of(home, "fix-lamps").dispatchedTo(1, "feature/SVC-40").deliveredAsADraft().merged();

        home.eventFollowers().followTheLog();

        assertThat(home.jira().statusOf("SVC-1")).isEqualTo("In Progress");
        assertThat(home.jira().statusOf("SVC-40")).isEqualTo("Testing");
        assertThat(Files.readAllLines(home.home().fleetLedger())).filteredOn(line -> line.contains("\"task\":\"plan-week\""))
                .anySatisfy(line -> assertThat(line).contains("\"event\":\"task.dispatched\"", "\"key\":\"SVC-1\""))
                .anySatisfy(line -> assertThat(line).contains("\"event\":\"task.merged\""));
    }

    @Test
    void placesTheTicketOnlyAtTheTasksFirstDispatch() {
        WorkEvents.of(home, "fix-lamps").dispatchedTo(2, "feature/SVC-40");

        home.eventFollowers().followTheLog();

        assertThat(home.jira().sprintOf("SVC-40")).isNull();
    }

    @Test
    void wakesThePrimaryWhenTheTrackerRefusesAnUpdate() {
        home.jira().failsNextWith(new Refusal(Rule.TRACKER_ANSWERED, "several SVC sprints are active (Sprint 7, Hotfixes), so SVC-40 joins none of them"));
        WorkEvents.of(home, "fix-lamps").dispatchedTo(1, "feature/SVC-40");

        home.eventFollowers().followTheLog();

        assertThat(home.eventTypesOf(LAMPS)).containsSubsequence("TicketTransitioned", "TicketUpdateRefused");
        assertThat(home.wakes().unacknowledged()).singleElement().satisfies(queued -> {
            assertThat(queued.wake().kind()).isEqualTo(WakeKind.TICKET_REFUSED);
            assertThat(queued.wake().detail()).isEqualTo("the sprint placement of SVC-40: several SVC sprints are active (Sprint 7, Hotfixes), so SVC-40"
                    + " joins none of them");
        });
    }

    @Test
    void triesAgainInItsNextRoundWhenTheTrackerCannotBeReached() {
        home.jira().failsNextWith(new TrackerUnavailable("JIRA at tracker.example.org cannot be reached for the sprint of SVC-40: ConnectException."));
        WorkEvents.of(home, "fix-lamps").dispatchedTo(1, "feature/SVC-40");

        home.eventFollowers().followTheLog();
        assertThat(home.jira().sprintOf("SVC-40")).isNull();
        assertThat(home.eventTypesOf(LAMPS)).doesNotContain("TicketUpdateRefused");

        home.eventFollowers().followTheLog();
        assertThat(home.jira().sprintOf("SVC-40")).isEqualTo("Sprint 7");
    }
}
