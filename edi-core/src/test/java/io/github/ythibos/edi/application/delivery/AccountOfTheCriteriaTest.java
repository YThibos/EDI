package io.github.ythibos.edi.application.delivery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.adapter.process.ProgramFailure;
import io.github.ythibos.edi.application.decision.GivenAnswer;
import io.github.ythibos.edi.application.dispatch.DispatchOutcome;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.decision.AnswerChannel;
import io.github.ythibos.edi.domain.decision.Decision;
import io.github.ythibos.edi.domain.decision.OptionKey;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.project.DeliveryMode;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.status.StatusState;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskStage;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

@Tag("adapter")
class AccountOfTheCriteriaTest {

    private static final TaskId LAMP = new TaskId("fit-lamp");
    private static final WorkKey KEY = WorkKey.parse("HRN-3");
    private static final String NUMBERED = "## Goal\n\nLight the hall.\n\n## Acceptance criteria\n\n1. The lamp lights.\n2. The switch dims it.\n\n## Out of scope\n\n1. The porch.\n";
    private static final String BULLETED = "## Acceptance criteria\n\n- The lamp lights.\n- The switch dims it.\n";
    private static final String BOTH_MET = "## Acceptance criteria\n\n1. `LampTest.lights`\n2. `DimmerTest`\n";
    private static final String DIMMER_NOT_MET = "## Acceptance criteria\n\n1. `LampTest.lights`\n2. Not met: the dimmer is out of stock\n";

    @TempDir
    private Path directory;

    private TestHome home;
    private Worker worker;

    @BeforeEach
    void createTheHome() throws IOException {
        home = WorkerFixtures.homeWithProjects(directory);
    }

    @Test
    void refusesADoneThatLeavesACriterionOfItsIssueOutNamingItsNumber() throws IOException {
        home.forge().holdsTheIssueKeyed(KEY, NUMBERED);
        deliverTheLamp();
        writeTheNote("## Acceptance criteria\n\n1. `LampTest.lights`\n");

        assertThat(report()).isInstanceOf(Refusal.class).hasMessageContaining("has no line for criterion 2 of the item");
        assertThat(home.eventTypesOf(LAMP)).endsWith("DeliveryRefused");

        writeTheNote(BOTH_MET);

        assertThat(report()).isNull();
        assertThat(home.decisions().everyOneOfTask(LAMP)).isEmpty();
    }

    @Test
    void holdsADoneAgainstTheCriteriaOfTheTasksOwnRecordBeforeThoseOfItsIssue() throws IOException {
        home.forge().holdsTheIssueKeyed(KEY, "## Acceptance criteria\n\n1. One.\n2. Two.\n3. Three.\n");
        deliver(Task.queued(LAMP, WorkerFixtures.queuedShip(LAMP.value(), "harness", KEY.toString()).intake(), NUMBERED, TestHome.START));
        writeTheNote("# Delivery note\n");

        assertThat(report()).isInstanceOf(Refusal.class).hasMessageContaining("has no line for criteria 1 and 2 of the item");
    }

    @Test
    void refusesNoDoneOfAnItemWithoutNumberedCriteria() throws IOException {
        home.forge().holdsTheIssueKeyed(KEY, BULLETED);
        deliverTheLamp();

        assertThat(briefOfTheLamp()).doesNotContain("## Acceptance criteria");
        assertThat(report()).isNull();
    }

    @Test
    void refusesNoDoneOfATaskFromAnotherTracker() throws IOException {
        home.forge().holdsTheIssueKeyed(KEY, NUMBERED);
        WorkerFixtures.harnessTrackedInJira(home);
        deliverTheLamp();

        assertThat(briefOfTheLamp()).doesNotContain("## Acceptance criteria");
        assertThat(report()).isNull();
    }

    @Test
    void asksTheTaskThatTakesOverADroppedOneForTheCriteriaNoDeliveryAccountedFor() throws IOException {
        home.forge().holdsTheIssueKeyed(KEY, NUMBERED);
        WorkerFixtures.dispatchedShip(home, "hang-shade", KEY.toString());
        home.putAt(new TaskId("hang-shade"), TaskStage.DROPPED);

        deliverTheLamp();

        assertThat(home.dispatches().of(LAMP).orElseThrow().branch()).hasToString("feature/HRN-3-1");
        assertThat(briefOfTheLamp()).contains("The item numbers its acceptance criteria 1 to 2");
        assertThat(report()).isInstanceOf(Refusal.class).hasMessageContaining("has no line for criteria 1 and 2 of the item");
    }

    @Test
    void asksNoFollowUpOnAKeyForTheCriteriaTheFirstTaskOnItAccountsFor() throws IOException {
        home.forge().holdsTheIssueKeyed(KEY, NUMBERED);
        WorkerFixtures.dispatchedShip(home, "hang-shade", KEY.toString());

        deliverTheLamp();

        assertThat(home.dispatches().of(LAMP).orElseThrow().branch()).hasToString("feature/HRN-3-1");
        assertThat(briefOfTheLamp()).doesNotContain("## Acceptance criteria");
        assertThat(report()).isNull();
    }

    @Test
    void asksTheWorkerForALinePerCriterionInItsBrief() throws IOException {
        home.forge().holdsTheIssueKeyed(KEY, NUMBERED);

        WorkerFixtures.dispatchedShip(home, LAMP.value(), KEY.toString());

        assertThat(briefOfTheLamp()).contains("The item numbers its acceptance criteria 1 to 2, so the note also puts under `## Acceptance criteria` one line for each:"
                + " `<number>. <the test or the command that shows it>`, or `<number>. Not met: <why>`");
    }

    @Test
    void keepsAskingForTheAccountInABriefRewrittenAfterANote() throws IOException {
        home.forge().holdsTheIssueKeyed(KEY, NUMBERED);
        WorkerFixtures.dispatchedShip(home, LAMP.value(), KEY.toString());

        home.noteTask().note(new TaskReference.ById(LAMP), "The porch lamp too.", Actor.PRIMARY);

        assertThat(briefOfTheLamp()).contains("The porch lamp too.", "The item numbers its acceptance criteria 1 to 2");
    }

    @Test
    void launchesTheWorkerWhileTheForgeIsOutAndRefusesItsDoneUntilTheIssueIsRead() throws IOException {
        home.forge().holdsTheIssueKeyed(KEY, NUMBERED);
        home.forge().answersNoIssues();

        deliverTheLamp();

        assertThat(briefOfTheLamp()).doesNotContain("The item numbers its acceptance criteria");
        assertThat(report()).isInstanceOf(ProgramFailure.class);
        assertThat(home.deliveries().of(LAMP)).isEmpty();
    }

    @Test
    void takesADoneWithACriterionNotMetAndAsksTheCaptainAboutItWithTheDelivery() throws IOException {
        home.forge().holdsTheIssueKeyed(KEY, NUMBERED);
        deliverTheLamp();
        writeTheNote(DIMMER_NOT_MET);

        assertThat(report()).isNull();

        assertThat(home.deliveries().of(LAMP)).isPresent();
        assertThat(home.decisions().everyOneOfTask(LAMP)).singleElement().satisfies(decision -> {
            assertThat(decision.isOpen()).isTrue();
            assertThat(decision.card().title()).isEqualTo("Accept the delivery of fit-lamp with acceptance criteria not met?");
            assertThat(decision.card().context()).isEqualTo("""
                    The delivery note of fit-lamp reports 1 of the 2 numbered acceptance criteria of its item as not met:
                    Criterion 2, "The switch dims it.", is not met, in the worker's words: "the dimmer is out of stock\"""");
        });
    }

    @Test
    void asksAnAnsweredQuestionAgainOnlyWhenTheCaptainWantedTheCriteriaMetAndTheyStillAreNot() throws IOException {
        home.forge().holdsTheIssueKeyed(KEY, NUMBERED);
        deliverTheLamp();
        writeTheNote(DIMMER_NOT_MET);

        report();
        report();
        assertThat(home.decisions().everyOneOfTask(LAMP)).hasSize(1);

        answer('A');
        home.workerInbox().acknowledge(worker.id(), 1);
        report();
        assertThat(home.decisions().everyOneOfTask(LAMP)).hasSize(2);

        answer('B');
        report();
        assertThat(home.decisions().everyOneOfTask(LAMP)).hasSize(2).noneMatch(Decision::isOpen);
    }

    @Test
    void saysInTheOpenQuestionThatALaterDeliveryReportsEveryCriterionMet() throws IOException {
        home.forge().holdsTheIssueKeyed(KEY, NUMBERED);
        deliverTheLamp();
        writeTheNote(DIMMER_NOT_MET);
        report();

        writeTheNote(BOTH_MET);
        report();

        assertThat(home.decisions().everyOneOfTask(LAMP)).singleElement()
                .satisfies(decision -> assertThat(decision.card().context()).contains("its latest delivery reports none any more"));
    }

    @Test
    void keepsAReportDeliveryOpenUntilTheQuestionIsAnswered() throws IOException {
        reportTheLampWithItsDimmerNotMet();
        assertThat(home.tasks().get(LAMP).stage()).isEqualTo(TaskStage.DELIVERED);

        answer('B');
        home.retireFinishedWork().retire();

        assertThat(home.tasks().get(LAMP).stage()).isEqualTo(TaskStage.RETIRED);
    }

    @Test
    void sendsAReportDeliveryBackToItsWorkerWhenTheCaptainWantsTheCriteriaMetAndNeverRetiresIt() throws IOException {
        reportTheLampWithItsDimmerNotMet();

        answer('A');
        home.retireFinishedWork().retire();

        assertThat(home.tasks().get(LAMP).stage()).isEqualTo(TaskStage.CHANGING);
        assertThat(home.inbox().allOf(LAMP)).singleElement().satisfies(message -> assertThat(message.body())
                .contains("Chosen: option A, Have them met", "bring the account of the criteria in your delivery note up to date", "edi status done"));
    }

    @Test
    void handsAnAnswerInTheCaptainsOwnWordsToTheWorkerInsteadOfTakingItAsAnAcceptance() throws IOException {
        reportTheLampWithItsDimmerNotMet();

        answer(null, "Use the spare dimmer from the shed.");
        home.retireFinishedWork().retire();

        assertThat(home.tasks().get(LAMP).stage()).isEqualTo(TaskStage.CHANGING);
        assertThat(home.inbox().allOf(LAMP)).singleElement()
                .satisfies(message -> assertThat(message.body()).contains("Use the spare dimmer from the shed."));
    }

    @Test
    void sendsALocalDeliveryBackToItsWorkerToo() throws IOException {
        home.forge().holdsTheIssueKeyed(KEY, NUMBERED);
        deliver(WorkerFixtures.queuedShip(LAMP.value(), "harness", KEY.toString(), DeliveryMode.LOCAL_BRANCH));
        writeTheNote(DIMMER_NOT_MET);
        assertThat(report()).isNull();

        answer('A');
        home.retireFinishedWork().retire();

        assertThat(home.tasks().get(LAMP).stage()).isEqualTo(TaskStage.CHANGING);
    }

    @Test
    void asksAgainAfterAnAnswerInTheCaptainsOwnWordsWhenTheNextDoneStillDoesNotMeetThem() throws IOException {
        reportTheLampWithItsDimmerNotMet();
        answer(null, "Use the spare dimmer from the shed.");
        home.workerInbox().acknowledge(worker.id(), 1);

        assertThat(report()).isNull();
        home.retireFinishedWork().retire();

        assertThat(home.tasks().get(LAMP).stage()).isEqualTo(TaskStage.DELIVERED);
        assertThat(home.decisions().everyOneOfTask(LAMP)).hasSize(2).last().satisfies(decision -> assertThat(decision.isOpen()).isTrue());
    }

    @Test
    void handsTheAnswerToAWorkerWhoseTaskIsAlreadyChangingForAnotherReason() throws IOException {
        reportTheLampWithItsDimmerNotMet();
        home.steerWorker().steer(new TaskReference.ById(LAMP), "Polish the lamp.", null, Actor.PRIMARY);

        answer('A');

        assertThat(home.tasks().get(LAMP).stage()).isEqualTo(TaskStage.CHANGING);
        assertThat(home.inbox().allOf(LAMP)).hasSize(2).last().satisfies(message -> assertThat(message.body()).contains("Chosen: option A, Have them met"));
    }

    @Test
    void leavesATaskWhoseRequestIsMergedAsItStandsWhateverTheAnswer() throws IOException {
        reportTheLampWithItsDimmerNotMet();
        home.putAt(LAMP, TaskStage.MERGED);

        answer('A');

        assertThat(home.tasks().get(LAMP).stage()).isEqualTo(TaskStage.MERGED);
        assertThat(home.inbox().allOf(LAMP)).isEmpty();
    }

    private void reportTheLampWithItsDimmerNotMet() throws IOException {
        home.forge().holdsTheIssueKeyed(KEY, NUMBERED);
        worker = WorkerFixtures.dispatched(home, WorkerFixtures.queuedShip(LAMP.value(), "harness", KEY.toString(), DeliveryMode.REPORT));
        writeTheNote(DIMMER_NOT_MET);
        assertThat(report()).isNull();
    }

    private void deliverTheLamp() throws IOException {
        deliver(WorkerFixtures.queuedShip(LAMP.value(), "harness", KEY.toString()));
    }

    private void deliver(Task task) throws IOException {
        DispatchOutcome dispatched = DeliveryFixtures.dispatched(home, task);
        DeliveryFixtures.committedIn(dispatched, "lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        worker = dispatched.launched().worker();
        WorkerFixtures.opensTheDraftOf(home, worker);
    }

    private Throwable report() {
        return catchThrowable(() -> home.recordStatus().report(worker.id(), StatusState.DONE, null, null, "Delivered."));
    }

    private void answer(char option) {
        answer(new OptionKey(option), String.valueOf(option));
    }

    private void answer(OptionKey option, String words) {
        Decision open = home.decisions().everyOneOfTask(LAMP).getLast();
        home.answerDecision().answer(new TaskReference.ByDecision(open.number()),
                new GivenAnswer(words, option, "", AnswerChannel.CHAT), Actor.PRIMARY);
    }

    private String briefOfTheLamp() throws IOException {
        return Files.readString(home.workersRoot().taskDirectory(LAMP).resolve("brief.md"));
    }

    private void writeTheNote(String note) throws IOException {
        Files.writeString(home.workersRoot().taskDirectory(LAMP).resolve("report.md"), note);
    }
}
