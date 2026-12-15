package io.github.ythibos.edi.application.tracker;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.adapter.store.WakeStore.QueuedWake;
import io.github.ythibos.edi.adapter.tracker.TrackerUnavailable;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.status.StatusState;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.tracker.Worklog;
import io.github.ythibos.edi.domain.wake.WakeKind;
import io.github.ythibos.edi.testing.MachineFixture;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.TrackerFixtures;
import io.github.ythibos.edi.testing.WorkEvents;
import io.github.ythibos.edi.testing.WorkerFixtures;

class BookWorkedTimeTest {

    private static final TaskId LAMPS = new TaskId("fix-lamps");
    private static final Map<String, String> BRANCHES = Map.of("fix-lamps", "feature/SVC-40", "fit-lamp", "feature/HRN-3");

    @TempDir
    private Path directory;

    private TestHome home;

    @BeforeEach
    void storeTrackedWork() throws IOException {
        home = TrackerFixtures.laptopHome(directory);
        home.storing(List.of(WorkerFixtures.queuedShip("fix-lamps", "service", "SVC-40"), WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3")));
    }

    @Test
    void booksTheActiveMinutesUpToTheAcceptedDoneOnTheTicketWithTheTitleAloneAsItsComment() {
        Instant started = home.clock().now().plus(Duration.ofMinutes(5));
        workedAndDelivered("fix-lamps", Duration.ofMinutes(47).plusSeconds(40));

        home.eventFollowers().followTheLog();

        assertThat(home.jira().worklogsOf("SVC-40")).singleElement().isEqualTo(new Worklog(Duration.ofMinutes(47), started.atZone(home.clock().zone()),
                "Work on fix-lamps"));
        assertThat(home.eventTypesOf(LAMPS)).endsWith("WorkBooked");
    }

    @Test
    void booksAtTheCleanUpOnlyWhatWasWorkedAfterTheDoneAndNothingAtASecondCleanUp() {
        workedAndDelivered("fix-lamps", Duration.ofMinutes(30));
        home.eventFollowers().followTheLog();

        WorkEvents.of(home, "fix-lamps").after(Duration.ofHours(2)).receivedASteer().after(Duration.ofMinutes(12)).endedItsTurn()
                .after(Duration.ofHours(1)).cleanedUp();
        home.eventFollowers().followTheLog();
        WorkEvents.of(home, "fix-lamps").after(Duration.ofMinutes(5)).cleanedUp();
        home.eventFollowers().followTheLog();

        assertThat(home.jira().worklogsOf("SVC-40")).extracting(Worklog::minutes).containsExactly(30L, 12L);
        assertThat(home.eventTypesOf(LAMPS).stream().filter("WorkBooked"::equals)).hasSize(2);
    }

    @Test
    void booksNothingWhenARequestFallsBackFromReadyAndTheMinutesAtTheCleanUp() {
        worked("fix-lamps", Duration.ofMinutes(30));
        WorkEvents.of(home, "fix-lamps").readyForReview().after(Duration.ofMinutes(10)).noLongerReady();

        home.eventFollowers().followTheLog();
        assertThat(home.jira().worklogsOf("SVC-40")).isEmpty();

        WorkEvents.of(home, "fix-lamps").after(Duration.ofHours(1)).cleanedUp();
        home.eventFollowers().followTheLog();
        assertThat(home.jira().worklogsOf("SVC-40")).extracting(Worklog::minutes).containsExactly(30L);
    }

    @Test
    void leavesATaskFirstDispatchedBeforeTheCoreBookedToTheBookingItHadAtItsDoneAndCleanUp() {
        WorkEvents.of(home, "fix-lamps").dispatchedTo(1, BRANCHES.get("fix-lamps"));
        home.jdbc().sql("update work_booking_cut_over set sequence = (select max(sequence) from event)").update();
        WorkEvents.of(home, "fix-lamps").after(Duration.ofMinutes(5)).reported(StatusState.WORKING, null, "Fitting.").after(Duration.ofMinutes(30))
                .reported(StatusState.DONE, null, "Delivered.").handedOver();
        home.eventFollowers().followTheLog();

        WorkEvents.of(home, "fix-lamps").after(Duration.ofHours(1)).cleanedUp();
        home.eventFollowers().followTheLog();

        assertThat(home.jira().worklogsOf("SVC-40")).isEmpty();
        assertThat(home.eventTypesOf(LAMPS)).doesNotContain("WorkBooked", "TicketUpdateRefused");
    }

    @Test
    void booksWorkOutsideTheMachinesTrackerOnTheToolingTicketWithTheTitleAloneAsItsComment() {
        workedAndDelivered("fit-lamp", Duration.ofMinutes(25));

        home.eventFollowers().followTheLog();

        assertThat(home.jira().worklogsOf("SVC-2")).singleElement().satisfies(worklog -> {
            assertThat(worklog.minutes()).isEqualTo(25);
            assertThat(worklog.comment()).isEqualTo("Work on fit-lamp");
        });
        assertThat(home.jira().worklogsOf("SVC-40")).isEmpty();
    }

    @Test
    void booksNothingOnAMachineWithoutATracker() throws IOException {
        home.on(MachineFixture.DESKTOP);
        workedAndDelivered("fit-lamp", Duration.ofMinutes(25));
        WorkEvents.of(home, "fit-lamp").cleanedUp();

        home.eventFollowers().followTheLog();

        assertThat(home.jira().worklogsOf("SVC-2")).isEmpty();
        assertThat(home.eventTypesOf(new TaskId("fit-lamp"))).doesNotContain("WorkBooked", "TicketUpdateRefused");
    }

    @Test
    void wakesThePrimaryWhenTheTrackerRefusesTheWorklogAndBooksTheMinutesAtTheCleanUp() {
        worked("fix-lamps", Duration.ofMinutes(30));
        home.eventFollowers().followTheLog();
        home.jira().failsNextWith(new Refusal(Rule.TRACKER_ANSWERED, "JIRA refused the worklog of 30 minutes on SVC-40 (HTTP 400): timeSpent: invalid."));
        WorkEvents.of(home, "fix-lamps").handedOver();

        home.eventFollowers().followTheLog();
        assertThat(home.jira().worklogsOf("SVC-40")).isEmpty();
        assertThat(ticketRefusals()).singleElement().satisfies(queued -> {
            assertThat(queued.wake().detail()).isEqualTo("the worklog of SVC-40: JIRA refused the worklog of 30 minutes on SVC-40 (HTTP 400): timeSpent: invalid.");
        });

        WorkEvents.of(home, "fix-lamps").after(Duration.ofHours(1)).cleanedUp();
        home.eventFollowers().followTheLog();
        assertThat(home.jira().worklogsOf("SVC-40")).extracting(Worklog::minutes).containsExactly(30L);
    }

    @Test
    void triesTheWorklogAgainInItsNextRoundWhenTheTrackerCannotBeReached() {
        worked("fix-lamps", Duration.ofMinutes(30));
        home.eventFollowers().followTheLog();
        WorkEvents.of(home, "fix-lamps").handedOver();
        home.jira().failsNextWith(new TrackerUnavailable("JIRA at tracker.example.org cannot be reached for the worklog on SVC-40: ConnectException."));

        home.eventFollowers().followTheLog();
        assertThat(home.jira().worklogsOf("SVC-40")).isEmpty();

        home.eventFollowers().followTheLog();
        assertThat(home.jira().worklogsOf("SVC-40")).extracting(Worklog::minutes).containsExactly(30L);
        assertThat(home.eventTypesOf(LAMPS)).doesNotContain("TicketUpdateRefused");
    }

    @Test
    void refusesTheWorklogOfWorkOutsideTheMachinesTrackerWhenTheProfileNamesNoToolingTicket() throws IOException {
        home.writing("config/machine.yaml", MachineFixture.LAPTOP.profile().replace("    tooling: SVC-2\n", ""));
        workedAndDelivered("fit-lamp", Duration.ofMinutes(25));

        home.eventFollowers().followTheLog();

        assertThat(ticketRefusals()).singleElement().satisfies(queued -> assertThat(queued.wake().detail())
                .isEqualTo("the worklog of HRN-3: The machine profile names no tracker.evergreen.tooling ticket, so time on work outside the machine's"
                        + " tracker has no ticket to book on."));
    }

    private void workedAndDelivered(String task, Duration worked) {
        worked(task, worked);
        WorkEvents.of(home, task).handedOver();
    }

    private void worked(String task, Duration worked) {
        WorkEvents.of(home, task).dispatchedTo(1, BRANCHES.get(task)).after(Duration.ofMinutes(5))
                .reported(StatusState.WORKING, null, "Fitting.").after(worked)
                .reported(StatusState.DONE, null, "Delivered.");
    }

    private List<QueuedWake> ticketRefusals() {
        return home.wakes().unacknowledged().stream().filter(queued -> queued.wake().kind() == WakeKind.TICKET_REFUSED).toList();
    }
}
