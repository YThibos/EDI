package io.github.ythibos.edi.web.validation;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.delivery.ForgeKind;
import io.github.ythibos.edi.domain.delivery.ForgeRepository;
import io.github.ythibos.edi.domain.delivery.OpenIssue;
import io.github.ythibos.edi.domain.delivery.RegisteredForge;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.worker.LimitStop;
import io.github.ythibos.edi.domain.worker.UsageLimit;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.RecordingProjectBuild;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;
import io.github.ythibos.edi.web.text.Moments;

@Tag("adapter")
class WaitingReviewTextTest {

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
    void saysThatAReviewWaitsBehindWhichValidationsAndSinceWhen() throws IOException {
        Validation lamp = validated(LAMP);
        Validation buoy = validated(BUOY);
        Validation shade = validated(SHADE);
        labelled("HRN-5 Hang the shade", "priority-1-urgent");
        home.reviewQueue().readThePriorities();

        assertThat(statusOf(SHADE)).contains("  Review: waiting for its review since " + minuteOf(shade) + ", next in turn\n");
        home.reviewerLaunches().launchTheNextInTurn().orElseThrow();

        assertThat(statusOf(SHADE)).contains("  Review: running\n").doesNotContain("waiting");
        assertThat(statusOf(LAMP)).contains("  Review: waiting for its review since " + minuteOf(lamp) + ", behind " + shade.id() + " of hang-shade\n");
        assertThat(statusOf(BUOY)).contains("  Review: waiting for its review since " + minuteOf(buoy) + ", behind " + shade.id()
                + " of hang-shade and " + lamp.id() + " of fit-lamp\n");
    }

    @Test
    void headsAValidationWithOnlyItsReviewLeftAsWaiting() throws IOException {
        Validation lamp = validated(LAMP);
        String whileItsChecksRun = statusOf(LAMP);

        home.verifyTheQueuedValidations();

        assertThat(whileItsChecksRun).contains("Validation " + lamp.id().value() + " at " + lamp.head() + ": running\n");
        assertThat(statusOf(LAMP)).contains("Validation " + lamp.id().value() + " at " + lamp.head() + ": waiting for its review\n");
    }

    @Test
    void saysThatAReviewWaitsForAUsageLimitToReset() throws IOException {
        validated(LAMP);
        Worker worker = home.workers().latestOf(LAMP).orElseThrow();
        Instant reset = home.clock().now().plus(Duration.ofHours(2));
        home.runtime().transcriptEndsOn(new LimitStop(home.clock().now(), new UsageLimit("session limit", reset)));
        home.workerHooks().stopFailed(worker.id(), "rate_limit", "/transcripts/lamp.jsonl");

        assertThat(statusOf(LAMP)).contains(", until the usage limit a worker stands on resets\n");
    }

    @Test
    void listsAReviewCutOffAndThatItWaitsAgainSinceItsCutOff() throws IOException {
        validated(LAMP);
        home.reviewerLaunches().launchTheNextInTurn().orElseThrow();
        home.clock().advance(Duration.ofMinutes(21));
        home.superviseReviewers().supervise();

        assertThat(statusOf(LAMP)).contains("  Review: waiting for its review since " + new Moments(home.clock()).minute(home.clock().now()) + ", next in turn\n",
                "  Reviewer, round 1: cut off, as the reviewer wrote nothing for 21 minutes, 0 tokens");
    }

    @Test
    void countsTheWaitOfAnEndToEndSessionFromTheEndOfTheReviewThatOutlastedTheChecks() throws IOException {
        home.buildingWith(new RecordingProjectBuild(home.clock()));
        WorkerFixtures.harnessWith(home, "endToEnd: true", "quickChecks: ./quick-checks.sh").queueingValidationsByHand();
        Validation lamp = validated(LAMP);
        home.reviewerLaunches().launchTheNextInTurn().orElseThrow();
        home.verifyTheQueuedValidations();
        home.clock().advance(Duration.ofMinutes(10));
        home.reportReview().report(lamp.id(), "{\"findings\": []}");
        String reviewed = new Moments(home.clock()).minute(home.clock().now());
        home.clock().advance(Duration.ofMinutes(5));

        assertThat(statusOf(LAMP)).contains(" since " + reviewed + ", next in turn\n", "  Verify: waiting for its ", "  Review: passed\n");
    }

    private Validation validated(TaskId task) throws IOException {
        home.clock().advance(Duration.ofMinutes(1));
        WorkerFixtures.dispatchedShip(home, task.value(), KEYS.get(task));
        FixtureRepository.at(home.workersRoot().copyOf(new ProjectName("harness"), task)).write("lamp.txt", task + "\n").commit(KEYS.get(task) + " Do the work");
        return home.startValidation().validateTheCopyOf(task, Actor.CORE);
    }

    private void labelled(String title, String priority) {
        home.forge().holdsTheIssue(FORGE, new OpenIssue(title, List.of("backlog", priority)));
    }

    private String statusOf(TaskId task) {
        return new TaskValidationsText(new Moments(home.clock())).text(home.validationStatus().of(new TaskReference.ById(task)));
    }

    private String minuteOf(Validation validation) {
        return new Moments(home.clock()).minute(validation.started());
    }
}
