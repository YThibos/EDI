package io.github.ythibos.edi.application.validation;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.domain.delivery.ForgeKind;
import io.github.ythibos.edi.domain.delivery.ForgeRepository;
import io.github.ythibos.edi.domain.delivery.OpenIssue;
import io.github.ythibos.edi.domain.delivery.RegisteredForge;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.validation.Reviewer;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

@Tag("adapter")
class ReviewQueueTest {

    private static final TaskId LAMP = new TaskId("fit-lamp");
    private static final TaskId BUOY = new TaskId("paint-buoy");
    private static final TaskId SHADE = new TaskId("hang-shade");
    private static final Map<TaskId, String> KEYS = Map.of(LAMP, "HRN-3", BUOY, "HRN-4", SHADE, "HRN-5");
    private static final RegisteredForge FORGE = new RegisteredForge(ForgeRepository.registered(ForgeKind.GITHUB, null, "example-owner/harness"),
            "example-owner");

    @TempDir
    private Path directory;

    private TestHome home;

    @BeforeEach
    void createTheHome() throws IOException {
        home = WorkerFixtures.homeWithProjects(directory);
        WorkerFixtures.harnessWith(home).queueingValidationsByHand();
    }

    @AfterEach
    void stopTheQueue() {
        home.validationQueue().close();
    }

    @Test
    void reviewsTheTaskWithTheHighestPriorityFirstAndAmongEqualsTheOneThatWaitedLongest() throws IOException {
        validated(LAMP);
        validated(BUOY);
        validated(SHADE);
        labelled("HRN-5 Hang the shade", "priority-1-urgent");

        assertThat(List.of(reviewedNext(), reviewedNext(), reviewedNext())).containsExactly(SHADE, LAMP, BUOY);
    }

    @Test
    void countsATaskWithoutALabelledIssueAsNormal() throws IOException {
        validated(LAMP);
        validated(BUOY);
        validated(SHADE);
        labelled("HRN-3 Fit the lamp", "priority-4-low");
        labelled("HRN-5 Hang the shade", "priority-2-high");
        labelled("HRN-44 Paint another buoy", "priority-1-urgent");

        assertThat(List.of(reviewedNext(), reviewedNext(), reviewedNext())).containsExactly(SHADE, BUOY, LAMP);
    }

    @Test
    void reviewsTheOneThatWaitedLongestFirstWhileTheForgeDoesNotAnswer() throws IOException {
        validated(LAMP);
        validated(BUOY);
        labelled("HRN-4 Paint the buoy", "priority-1-urgent");
        home.forge().answersNoIssues();

        assertThat(List.of(reviewedNext(), reviewedNext())).containsExactly(LAMP, BUOY);
    }

    @Test
    void goesOnWithTheOtherReviewsWhenTheProjectOfAWaitingTaskIsNoLongerRegistered() throws IOException {
        Path registry = home.home().projectRegistry();
        WorkerFixtures.dispatched(home, WorkerFixtures.queuedShip("tune-horn", "EDI", "EDI-9"));
        FixtureRepository.at(home.workersRoot().copyOf(new ProjectName("EDI"), new TaskId("tune-horn"))).write("horn.txt", "loud\n").commit("EDI-9 Tune the horn");
        Validation orphaned = home.startValidation().validateTheCopyOf(new TaskId("tune-horn"), Actor.CORE);
        validated(LAMP);
        validated(BUOY);
        labelled("HRN-4 Paint the buoy", "priority-1-urgent");
        String registered = Files.readString(registry);
        home.registering(registered.substring(0, registered.indexOf("  - name: EDI")));

        assertThat(reviewedNext()).isEqualTo(BUOY);
        assertThat(home.reviewerLaunches().launchTheNextInTurn()).isEmpty();
        assertThat(home.validations().get(orphaned.id()).couldNotBeReviewed()).isTrue();
        assertThat(reviewedNext()).isEqualTo(LAMP);
    }

    @Test
    void countsARaisedPriorityWhileAnotherReviewIsUnderWay() throws IOException {
        validated(LAMP);
        Reviewer first = home.reviewerLaunches().launchTheNextInTurn().orElseThrow();
        validated(BUOY);
        validated(SHADE);
        home.reviewerLaunches().launchTheNextInTurn();
        labelled("HRN-5 Hang the shade", "priority-2-high");
        home.reportReview().report(first.validation(), "{\"findings\": []}");

        assertThat(reviewedNext()).isEqualTo(SHADE);
    }

    @Test
    void launchesNoReviewerOnceTheCoreRestartsAndNamesTheReviewsUnderWay() throws IOException {
        Validation lamp = validated(LAMP);
        validated(BUOY);
        Reviewer underWay = home.reviewerLaunches().launchTheNextInTurn().orElseThrow();

        assertThat(home.stopTheCore().restart()).singleElement()
                .satisfies(review -> assertThat(review.validation().id()).isEqualTo(lamp.id()))
                .satisfies(review -> assertThat(review.reviewer()).isEqualTo(underWay));
        home.reportReview().report(lamp.id(), "{\"findings\": []}");

        assertThat(home.reviewerLaunches().launchTheNextInTurn()).isEmpty();
    }

    private Validation validated(TaskId task) throws IOException {
        home.clock().advance(Duration.ofMinutes(1));
        WorkerFixtures.dispatchedShip(home, task.value(), KEYS.get(task));
        FixtureRepository.at(home.workersRoot().copyOf(new ProjectName("harness"), task)).write("lamp.txt", task + "\n").commit(KEYS.get(task) + " Do the work");
        return home.startValidation().validateTheCopyOf(task, Actor.CORE);
    }

    private TaskId reviewedNext() {
        Reviewer reviewer = home.reviewerLaunches().launchTheNextInTurn().orElseThrow();
        home.reportReview().report(reviewer.validation(), "{\"findings\": []}");
        return home.validations().get(reviewer.validation()).task();
    }

    private void labelled(String title, String priority) {
        home.forge().holdsTheIssue(FORGE, new OpenIssue(title, List.of("backlog", priority)));
    }
}
