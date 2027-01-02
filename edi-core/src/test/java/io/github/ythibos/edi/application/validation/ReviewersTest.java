package io.github.ythibos.edi.application.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.adapter.runtime.RecordedTranscripts;
import io.github.ythibos.edi.application.port.WorkerRuntime.Launch;
import io.github.ythibos.edi.application.validation.TaskValidations.Reading;
import io.github.ythibos.edi.application.worker.HookAnswer;
import io.github.ythibos.edi.application.worker.ToolCall;
import io.github.ythibos.edi.application.worker.WorkerContext.Workplace;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.delivery.PipelineReview;
import io.github.ythibos.edi.domain.dispatch.EffortLevel;
import io.github.ythibos.edi.domain.dispatch.ModelId;
import io.github.ythibos.edi.domain.dispatch.Route;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.validation.Finding;
import io.github.ythibos.edi.domain.validation.FindingAction;
import io.github.ythibos.edi.domain.validation.Reviewer;
import io.github.ythibos.edi.domain.validation.ReviewerKind;
import io.github.ythibos.edi.domain.validation.ShadowValidation;
import io.github.ythibos.edi.domain.validation.StageState;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.validation.ValidationOutcome;
import io.github.ythibos.edi.domain.worker.LaunchKind;
import io.github.ythibos.edi.domain.worker.LimitStop;
import io.github.ythibos.edi.domain.worker.TokenUsage;
import io.github.ythibos.edi.domain.worker.UsageLimit;
import io.github.ythibos.edi.domain.worker.WindowCheck;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

@Tag("adapter")
class ReviewersTest {

    private static final TaskId LAMP = new TaskId("fit-lamp");
    private static final TaskId SHADE = new TaskId("hang-shade");
    private static final TaskId BUOY = new TaskId("paint-buoy");
    private static final ProjectName HARNESS = new ProjectName("harness");
    private static final String NO_FINDINGS = "{\"findings\": []}";
    private static final String TWO_FINDINGS = """
            {"findings": [
              {"severity": "error", "file": "lamp.txt", "line": 1, "description": "The lamp is fitted upside down.", "action": "fix"},
              {"severity": "warning", "description": "The intent does not say which lamp.", "action": "ask-captain"}
            ]}""";
    private static final String REVIEW_RULES = """
            # Review rules

            ## Everywhere

            Every sentence of documentation stands on its own line.

            ## `*.txt`

            A text file names its lamp.

            ## `docs/**`

            A decision keeps its history.
            """;
    private static final TokenUsage SPENT = new TokenUsage(1200, 30000, 4000, 900);

    @TempDir
    private Path directory;

    private TestHome home;

    @BeforeEach
    void createTheHome() throws IOException {
        home = WorkerFixtures.homeWithProjects(directory);
    }

    @AfterEach
    void stopTheQueue() {
        home.validationQueue().close();
    }

    @Test
    void launchesAReviewerOnThePipelineRouteInThePinnedWorktreeWithABriefOfTheChangeTheIntentAndTheRulesThatApply() throws IOException {
        WorkerFixtures.harnessWith(home).queueingValidationsByHand();
        Worker worker = WorkerFixtures.dispatchedShip(home, LAMP.value(), "HRN-3");
        String rulesCommit = committed(LAMP, ".edi/review.md", REVIEW_RULES, "HRN-3 Keep the review rules");
        String head = committed(LAMP, "lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        validates(LAMP, head);

        Reviewer reviewer = home.reviewerLaunches().launchTheNextInTurn().orElseThrow();

        Validation validation = home.validations().latestOf(LAMP).orElseThrow();
        Launch launch = home.runtime().lastLaunch();
        assertThat(launch.kind()).isEqualTo(LaunchKind.REVIEW);
        assertThat(launch.sessionName()).isEqualTo("fit-lamp-review");
        assertThat(launch.route()).isEqualTo(new Route(new ModelId("claude-opus-5-5"), EffortLevel.HIGH));
        assertThat(launch.worktree()).isEqualTo(home.home().pinnedWorktreeOf(validation.id())).isDirectory();
        assertThat(launch.resumesTheSession()).isFalse();
        assertThat(launch.session()).isEqualTo(reviewer.session()).isNotEqualTo(worker.session());
        assertThat(launch.environment()).containsEntry("EDI_ROLE", "reviewer").doesNotContainKeys("EDI_WORKER", "EDI_TASK_ID");
        assertThat(reviewer.rulesCommit()).isEqualTo(rulesCommit);
        Path brief = launch.taskDirectory().resolve("review.md");
        assertThat(launch.firstPrompt()).contains("read " + brief + " and follow it");
        assertThat(Files.readString(brief))
                .contains("git diff " + validation.outgoing(), "- `lamp.txt`", "## Captain's intent", "### Everywhere", "### `*.txt`",
                        "at commit `" + rulesCommit + "`", "edi review report --findings -")
                .doesNotContain("### `docs/**`");
        assertThat(validation.review().state()).isEqualTo(StageState.RUNNING);
        assertThat(home.eventTypesOf(LAMP)).contains("ReviewerLaunched");
    }

    @Test
    void showsTheReviewerTheAccountOfTheCriteriaToCheckAgainstTheChange() throws IOException {
        home.forge().holdsTheIssueKeyed(WorkKey.parse("HRN-3"), "## Acceptance criteria\n\n1. The lamp lights.\n2. The switch dims it.\n3. The shade is brass.\n");
        WorkerFixtures.harnessWith(home).queueingValidationsByHand();
        WorkerFixtures.dispatchedShip(home, LAMP.value(), "HRN-3");
        Files.writeString(home.workersRoot().taskDirectory(LAMP).resolve("report.md"),
                "## Acceptance criteria\n\n1. `LampTest.lights`\n2. Not met: the dimmer is out of stock\n");
        validates(LAMP, committed(LAMP, "lamp.txt", "brass\n", "HRN-3 Fit the lamp"));

        home.reviewerLaunches().launchTheNextInTurn().orElseThrow();

        assertThat(briefOfTheReviewer()).contains("## The account of the acceptance criteria", "Check each line against the change",
                "A criterion whose evidence does not show it is a finding with the action `fix` that names the criterion's number.",
                "- Criterion 1: \"The lamp lights.\"\n  The delivery note: the worker's words: \"`LampTest.lights`\"\n",
                "- Criterion 2: \"The switch dims it.\"\n  The delivery note: the worker's words: \"Not met: the dimmer is out of stock\"\n",
                "- Criterion 3: \"The shade is brass.\"\n  The delivery note: no line yet\n");
    }

    @Test
    void leavesTheAccountOutOfTheReviewOfAnItemWithoutNumberedCriteriaOrWhoseIssueCannotBeRead() throws IOException {
        home.forge().answersNoIssues();
        WorkerFixtures.harnessWith(home).queueingValidationsByHand();
        WorkerFixtures.dispatchedShip(home, LAMP.value(), "HRN-3");
        validates(LAMP, committed(LAMP, "lamp.txt", "brass\n", "HRN-3 Fit the lamp"));

        home.reviewerLaunches().launchTheNextInTurn().orElseThrow();

        assertThat(briefOfTheReviewer()).contains("## The project's review rules").doesNotContain("The account of the acceptance criteria");
    }

    @Test
    void sendsTheFindingsOfAValidationOfRecordToTheWorkerAsOneMessageAndCountsTheReviewAsThePipelines() throws IOException {
        WorkerFixtures.harnessWith(home).queueingValidationsByHand();
        Worker worker = WorkerFixtures.dispatchedShip(home, LAMP.value(), "HRN-3");
        committed(LAMP, "lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        Validation validation = home.startValidation().validateTheCopyOf(LAMP, Actor.worker(worker.id()));
        Reviewer reviewer = home.reviewerLaunches().launchTheNextInTurn().orElseThrow();
        home.runtime().transcriptSpent(SPENT);

        home.reportReview().report(reviewer.validation(), TWO_FINDINGS);

        assertThat(home.inbox().allOf(LAMP)).singleElement().satisfies(message -> assertThat(message.body())
                .contains(" raised 2 findings, numbered as you answer them, judged against the project's review rules")
                .contains("1. [error, fix] lamp.txt:1: The lamp is fitted upside down.")
                .contains("2. [warning, ask-captain, key review-" + validation.id().value() + "-2] The intent does not say which lamp.")
                .contains("edi status needs-decision --key", "never yours", "edi validation answer Review --fixed", "--dismiss", "--why"));
        Workplace workplace = home.workerContext().of(LAMP);
        assertThat(home.pipelineReadings().reviewOf(workplace)).isEqualTo(new PipelineReview(1, 2));
        assertThat(home.pipelineReadings().tokensSpentOn(workplace)).isEqualTo(SPENT);
    }

    @Test
    void refusesAReportThatIsNotAListOfFindingsNamingTheFieldAndKeepsTheReviewRunning() throws IOException {
        WorkerFixtures.harnessWith(home).queueingValidationsByHand();
        WorkerFixtures.dispatchedShip(home, LAMP.value(), "HRN-3");
        validates(LAMP, committed(LAMP, "lamp.txt", "brass\n", "HRN-3 Fit the lamp"));
        Reviewer reviewer = home.reviewerLaunches().launchTheNextInTurn().orElseThrow();

        assertThatThrownBy(() -> home.reportReview().report(reviewer.validation(),
                "{\"findings\": [{\"severity\": \"fatal\", \"description\": \"Dim.\", \"action\": \"fix\"}]}"))
                .isInstanceOf(Refusal.class)
                .hasMessageContaining("findings[0].severity is error, warning or info, not fatal")
                .extracting(refused -> ((Refusal) refused).rule()).isEqualTo(Rule.REVIEW_REPORT);

        assertThat(home.validations().latestOf(LAMP).orElseThrow().review().state()).isEqualTo(StageState.RUNNING);
        assertThat(home.reviewers().latestOf(reviewer.validation(), ReviewerKind.READER).orElseThrow().isReviewing()).isTrue();
    }

    @Test
    void launchesOneReviewerAtATimeOnTheMachine() throws IOException {
        WorkerFixtures.harnessWith(home).queueingValidationsByHand();
        WorkerFixtures.dispatchedShip(home, LAMP.value(), "HRN-3");
        WorkerFixtures.dispatchedShip(home, BUOY.value(), "HRN-4");
        validates(LAMP, committed(LAMP, "lamp.txt", "brass\n", "HRN-3 Fit the lamp"));
        validates(BUOY, committed(BUOY, "buoy.txt", "red\n", "HRN-4 Paint the buoy"));

        Reviewer first = home.reviewerLaunches().launchTheNextInTurn().orElseThrow();
        boolean secondWhileTheFirstReviews = home.reviewerLaunches().launchTheNextInTurn().isPresent();
        home.reportReview().report(first.validation(), NO_FINDINGS);
        Reviewer second = home.reviewerLaunches().launchTheNextInTurn().orElseThrow();

        assertThat(secondWhileTheFirstReviews).isFalse();
        assertThat(home.validations().get(first.validation()).task()).isEqualTo(LAMP);
        assertThat(home.validations().get(second.validation()).task()).isEqualTo(BUOY);
    }

    @Test
    void launchesNoReviewerWhileAWorkerStandsOnTheUsageLimit() throws IOException {
        WorkerFixtures.harnessWith(home).queueingValidationsByHand();
        Worker lamp = WorkerFixtures.dispatchedShip(home, LAMP.value(), "HRN-3");
        Instant reset = home.clock().now().plus(Duration.ofHours(2));
        home.runtime().transcriptEndsOn(new LimitStop(home.clock().now(), new UsageLimit("session limit", reset)));
        home.workerHooks().stopFailed(lamp.id(), "rate_limit", "/transcripts/lamp.jsonl");
        validates(LAMP, committed(LAMP, "lamp.txt", "brass\n", "HRN-3 Fit the lamp"));

        boolean launchedOnTheLimit = home.reviewerLaunches().launchTheNextInTurn().isPresent();
        home.clock().advance(Duration.ofHours(2));

        assertThat(launchedOnTheLimit).isFalse();
        assertThat(home.reviewerLaunches().launchTheNextInTurn()).isPresent();
    }

    @Test
    void parksAReviewerWhoseRecordedTranscriptEndsOnAUsageLimitAndResumesItAtTheResetWithItsValidationStillRunning() throws IOException {
        home.runtime().readingRecordedTranscripts();
        WorkerFixtures.harnessWith(home).queueingValidationsByHand();
        Worker worker = WorkerFixtures.dispatchedShip(home, LAMP.value(), "HRN-3");
        validates(LAMP, committed(LAMP, "lamp.txt", "brass\n", "HRN-3 Fit the lamp"));
        Reviewer reviewer = home.reviewerLaunches().launchTheNextInTurn().orElseThrow();
        Path transcript = RecordedTranscripts.copiedInto(directory, "session-limit.jsonl");
        home.reportReview().sessionSeen(reviewer.validation(), transcript.toString());
        int linesBefore = home.runtime().typedLines().size();

        home.superviseReviewers().supervise();
        Reviewer parked = home.reviewers().latestOf(reviewer.validation(), ReviewerKind.READER).orElseThrow();
        home.clock().advance(Duration.between(home.clock().now(), Instant.ofEpochSecond(1792160400).plusSeconds(60)));
        home.superviseReviewers().supervise();
        home.superviseReviewers().supervise();

        Reviewer resumed = home.reviewers().latestOf(reviewer.validation(), ReviewerKind.READER).orElseThrow();
        Validation validation = home.validations().get(reviewer.validation());
        assertThat(parked.limitPark().limit()).isEqualTo(new UsageLimit("session limit", Instant.ofEpochSecond(1792160400)));
        assertThat(resumed.isParked()).isFalse();
        assertThat(resumed.isReviewing()).isTrue();
        assertThat(resumed.resumedAt()).isNotNull();
        assertThat(validation.outcome()).isEqualTo(ValidationOutcome.RUNNING);
        assertThat(validation.review().state()).isEqualTo(StageState.RUNNING);
        assertThat(home.runtime().typedLines().subList(linesBefore, home.runtime().typedLines().size()))
                .singleElement().asString().endsWith("Continue the review from where you stopped, and report it with edi review report");
        assertThat(home.runtime().launches()).filteredOn(launch -> launch.session().equals(worker.session()))
                .allSatisfy(launch -> assertThat(launch.kind()).isNotEqualTo(LaunchKind.REVIEW));
        assertThat(home.eventTypesOf(LAMP)).containsSubsequence("ReviewerLaunched", "ReviewerParked", "ReviewerResumed");
    }

    @Test
    void closesTheReviewerAndDiscardsTheWorktreeOfAShadowValidationLeftUnderWay() throws IOException {
        WorkerFixtures.harnessWith(home).queueingValidationsByHand();
        WorkerFixtures.dispatchedShip(home, LAMP.value(), "HRN-3");
        validates(LAMP, committed(LAMP, "lamp.txt", "brass\n", "HRN-3 Fit the lamp"));
        Reviewer reviewer = home.reviewerLaunches().launchTheNextInTurn().orElseThrow();
        Path worktree = home.home().pinnedWorktreeOf(reviewer.validation());
        home.leaveInShadow(home.validations().get(reviewer.validation()));
        assertThat(worktree).isDirectory();

        home.superviseReviewers().endTheShadowsLeftOpen();

        assertThat(worktree).doesNotExist();
        assertThat(home.runtime().check(reviewer.window())).isEqualTo(WindowCheck.WINDOW_CLOSED);
        assertThat(home.reviewers().reviewingInShadowOf(reviewer.validation())).isEmpty();
        assertThat(home.validations().inShadowOf(LAMP)).extracting(ShadowValidation::outcomeInWords).containsExactly("abandoned");
    }

    @Test
    void endsTheShadowsAfterOneThatCannotBeEndedInTheSameRound() throws IOException {
        WorkerFixtures.harnessWith(home).queueingValidationsByHand();
        WorkerFixtures.dispatchedShip(home, LAMP.value(), "HRN-3");
        WorkerFixtures.dispatchedShip(home, SHADE.value(), "HRN-4");
        validates(LAMP, committed(LAMP, "lamp.txt", "brass\n", "HRN-3 Fit the lamp"));
        Validation stale = home.validations().latestOf(LAMP).orElseThrow();
        Files.createDirectories(home.home().pinnedWorktreeOf(stale.id()));
        home.leaveInShadow(stale);
        validates(SHADE, committed(SHADE, "shade.txt", "linen\n", "HRN-4 Hang the shade"));
        Reviewer reviewer = home.reviewerLaunches().launchTheNextInTurn().orElseThrow();
        Path worktree = home.home().pinnedWorktreeOf(reviewer.validation());
        home.leaveInShadow(home.validations().get(reviewer.validation()));

        home.superviseReviewers().endTheShadowsLeftOpen();

        assertThat(worktree).doesNotExist();
        assertThat(home.runtime().check(reviewer.window())).isEqualTo(WindowCheck.WINDOW_CLOSED);
        assertThat(home.validations().inShadowOf(LAMP)).extracting(ShadowValidation::outcomeInWords).containsExactly("abandoned");
    }

    @Test
    void triesAShadowThatCannotBeEndedOnceForEachStartAndKeepsItsReviewerOpenUntilItIsEnded() throws IOException {
        WorkerFixtures.harnessWith(home).queueingValidationsByHand();
        WorkerFixtures.dispatchedShip(home, LAMP.value(), "HRN-3");
        validates(LAMP, committed(LAMP, "lamp.txt", "brass\n", "HRN-3 Fit the lamp"));
        Reviewer reviewer = home.reviewerLaunches().launchTheNextInTurn().orElseThrow();
        Validation stale = home.validations().get(reviewer.validation());
        Path staleWorktree = home.home().pinnedWorktreeOf(stale.id());
        home.leaveInShadow(stale);
        home.settleInShadow(stale.id(), ValidationOutcome.FAILED);
        home.git().discardWorktree(home.pinnedWorktrees().cloneOf(stale), staleWorktree);
        Files.createDirectories(staleWorktree);
        SuperviseReviewers sinceTheStart = home.superviseReviewers();

        sinceTheStart.endTheShadowsLeftOpen();
        Files.delete(staleWorktree);
        home.pinnedWorktrees().pinnedAtTheHeadOf(stale);
        sinceTheStart.endTheShadowsLeftOpen();

        assertThat(staleWorktree).isDirectory();
        assertThat(home.runtime().check(reviewer.window())).isEqualTo(WindowCheck.WINDOW_CLOSED);
        assertThat(home.reviewers().reviewingInShadowOf(stale.id())).isPresent();

        home.superviseReviewers().endTheShadowsLeftOpen();

        assertThat(staleWorktree).doesNotExist();
        assertThat(home.reviewers().reviewingInShadowOf(stale.id())).isEmpty();
    }

    @Test
    void closesTheReviewerOfAShadowValidationThatSettledBeforeItsReviewerWasClosed() throws IOException {
        WorkerFixtures.harnessWith(home).queueingValidationsByHand();
        WorkerFixtures.dispatchedShip(home, LAMP.value(), "HRN-3");
        validates(LAMP, committed(LAMP, "lamp.txt", "brass\n", "HRN-3 Fit the lamp"));
        Reviewer reviewer = home.reviewerLaunches().launchTheNextInTurn().orElseThrow();
        Path worktree = home.home().pinnedWorktreeOf(reviewer.validation());
        home.leaveInShadow(home.validations().get(reviewer.validation()));
        home.settleInShadow(reviewer.validation(), ValidationOutcome.FAILED);

        home.superviseReviewers().endTheShadowsLeftOpen();

        assertThat(worktree).doesNotExist();
        assertThat(home.runtime().check(reviewer.window())).isEqualTo(WindowCheck.WINDOW_CLOSED);
        assertThat(home.reviewers().reviewingInShadowOf(reviewer.validation())).isEmpty();
        assertThat(home.validations().inShadowOf(LAMP)).extracting(ShadowValidation::outcomeInWords).containsExactly("failed");
    }

    @Test
    void failsTheReviewWhenTheReviewersSessionEndsBeforeItReports() throws IOException {
        WorkerFixtures.harnessWith(home).queueingValidationsByHand();
        WorkerFixtures.dispatchedShip(home, LAMP.value(), "HRN-3");
        validates(LAMP, committed(LAMP, "lamp.txt", "brass\n", "HRN-3 Fit the lamp"));
        Reviewer reviewer = home.reviewerLaunches().launchTheNextInTurn().orElseThrow();
        home.runtime().close(reviewer.window());

        home.superviseReviewers().supervise();

        Validation validation = home.validations().get(reviewer.validation());
        assertThat(validation.review().state()).isEqualTo(StageState.FAILED);
        assertThat(validation.review().findings()).extracting(Finding::description)
                .singleElement().asString().contains("the reviewer's session ended before it reported");
        assertThat(home.reviewers().latestOf(reviewer.validation(), ReviewerKind.READER).orElseThrow().isReviewing()).isFalse();
    }

    @Test
    void turnsBackAReviewerThatStopsWithoutAReportThreeTimesThenFailsItsReviewAsNotRunSoTheNextReviewerStarts() throws IOException {
        WorkerFixtures.harnessWith(home).queueingValidationsByHand();
        WorkerFixtures.dispatchedShip(home, LAMP.value(), "HRN-3");
        WorkerFixtures.dispatchedShip(home, BUOY.value(), "HRN-4");
        validates(LAMP, committed(LAMP, "lamp.txt", "brass\n", "HRN-3 Fit the lamp"));
        validates(BUOY, committed(BUOY, "buoy.txt", "red\n", "HRN-4 Paint the buoy"));
        Reviewer reviewer = home.reviewerLaunches().launchTheNextInTurn().orElseThrow();

        List<HookAnswer> turnedBack = List.of(home.reportReview().stopping(reviewer.validation()), home.reportReview().stopping(reviewer.validation()),
                home.reportReview().stopping(reviewer.validation()));
        boolean reviewingAfterThreeStops = home.reviewers().latestOf(reviewer.validation(), ReviewerKind.READER).orElseThrow().isReviewing();
        HookAnswer fourth = home.reportReview().stopping(reviewer.validation());
        Reviewer next = home.reviewerLaunches().launchTheNextInTurn().orElseThrow();

        assertThat(turnedBack).allSatisfy(answer -> {
            assertThat(answer.blocksTheStop()).isTrue();
            assertThat(answer.reason()).contains("edi review report --findings -", "{\"findings\": []}");
        });
        assertThat(reviewingAfterThreeStops).isTrue();
        assertThat(fourth).isEqualTo(HookAnswer.PROCEED);
        Validation validation = home.validations().get(reviewer.validation());
        assertThat(validation.outcome()).isEqualTo(ValidationOutcome.RUNNING);
        assertThat(validation.review().state()).isEqualTo(StageState.FAILED);
        assertThat(validation.review().findings()).extracting(Finding::description)
                .singleElement().asString().contains("the reviewer stopped without a report 4 times");
        assertThat(home.reviewers().latestOf(reviewer.validation(), ReviewerKind.READER).orElseThrow().isReviewing()).isFalse();
        assertThat(home.runtime().isRunning(reviewer.window())).isFalse();
        assertThat(home.validations().get(next.validation()).task()).isEqualTo(BUOY);
    }

    @Test
    void failsTheReviewAsNotRunWhenTheReviewersTurnStopsOnAnErrorThatIsNoUsageLimit() throws IOException {
        WorkerFixtures.harnessWith(home).queueingValidationsByHand();
        WorkerFixtures.dispatchedShip(home, LAMP.value(), "HRN-3");
        validates(LAMP, committed(LAMP, "lamp.txt", "brass\n", "HRN-3 Fit the lamp"));
        Reviewer reviewer = home.reviewerLaunches().launchTheNextInTurn().orElseThrow();

        HookAnswer answer = home.reportReview().stopFailed(reviewer.validation(), "server_error", "/transcripts/review.jsonl");

        assertThat(answer).isEqualTo(HookAnswer.PROCEED);
        Validation validation = home.validations().get(reviewer.validation());
        assertThat(validation.review().state()).isEqualTo(StageState.FAILED);
        assertThat(validation.review().findings()).extracting(Finding::description)
                .singleElement().asString().contains("stopped on an error before it reported: server_error");
        assertThat(home.reviewers().latestOf(reviewer.validation(), ReviewerKind.READER).orElseThrow().isReviewing()).isFalse();
        assertThat(home.runtime().isRunning(reviewer.window())).isFalse();
    }

    @Test
    void leavesAReviewerWhoseTurnStopsOnAUsageLimitToSupervisionWithItsValidationStillRunning() throws IOException {
        WorkerFixtures.harnessWith(home).queueingValidationsByHand();
        WorkerFixtures.dispatchedShip(home, LAMP.value(), "HRN-3");
        validates(LAMP, committed(LAMP, "lamp.txt", "brass\n", "HRN-3 Fit the lamp"));
        Reviewer reviewer = home.reviewerLaunches().launchTheNextInTurn().orElseThrow();
        UsageLimit limit = new UsageLimit("session limit", home.clock().now().plus(Duration.ofHours(2)));
        home.runtime().transcriptEndsOn(new LimitStop(home.clock().now(), limit));

        HookAnswer answer = home.reportReview().stopFailed(reviewer.validation(), "rate_limit", "/transcripts/review.jsonl");
        home.superviseReviewers().supervise();

        assertThat(answer).isEqualTo(HookAnswer.PROCEED);
        Validation validation = home.validations().get(reviewer.validation());
        assertThat(validation.outcome()).isEqualTo(ValidationOutcome.RUNNING);
        assertThat(validation.review().state()).isEqualTo(StageState.RUNNING);
        assertThat(home.reviewers().latestOf(reviewer.validation(), ReviewerKind.READER).orElseThrow())
                .satisfies(parked -> assertThat(parked.isReviewing()).isTrue())
                .satisfies(parked -> assertThat(parked.limitPark().limit()).isEqualTo(limit));
        assertThat(home.runtime().isRunning(reviewer.window())).isTrue();
    }

    @Test
    void keepsTheReportOfAReviewerThatSupervisionReadBeforeTheReportLanded() throws IOException {
        WorkerFixtures.harnessWith(home).queueingValidationsByHand();
        WorkerFixtures.dispatchedShip(home, LAMP.value(), "HRN-3");
        validates(LAMP, committed(LAMP, "lamp.txt", "brass\n", "HRN-3 Fit the lamp"));
        Reviewer readByTheRound = home.reviewerLaunches().launchTheNextInTurn().orElseThrow();
        home.runtime().transcriptSpent(SPENT);
        home.reportReview().report(readByTheRound.validation(), TWO_FINDINGS);

        home.endReview().closeTheReviewer(readByTheRound);

        assertThat(home.reviewers().latestOf(readByTheRound.validation(), ReviewerKind.READER).orElseThrow())
                .satisfies(reported -> assertThat(reported.reported()).isTrue())
                .satisfies(reported -> assertThat(reported.tokens()).isEqualTo(SPENT));
        assertThat(home.validations().get(readByTheRound.validation()).review().findings()).hasSize(2);
    }

    @Test
    void closesTheReviewerOfAValidationANewerHeadSupersedes() throws IOException {
        WorkerFixtures.harnessWith(home).queueingValidationsByHand();
        WorkerFixtures.dispatchedShip(home, LAMP.value(), "HRN-3");
        validates(LAMP, committed(LAMP, "lamp.txt", "brass\n", "HRN-3 Fit the lamp"));
        Reviewer reviewer = home.reviewerLaunches().launchTheNextInTurn().orElseThrow();
        validates(LAMP, committed(LAMP, "brass.txt", "polished\n", "HRN-3 Polish the brass"));

        home.superviseReviewers().supervise();

        assertThat(home.validations().get(reviewer.validation()).outcome()).isEqualTo(ValidationOutcome.SUPERSEDED);
        assertThat(home.reviewers().latestOf(reviewer.validation(), ReviewerKind.READER).orElseThrow().isReviewing()).isFalse();
        assertThat(home.runtime().isRunning(reviewer.window())).isFalse();
        assertThat(home.reviewerLaunches().launchTheNextInTurn()).map(Reviewer::validation).isPresent()
                .get().isNotEqualTo(reviewer.validation());
    }

    @Test
    void guardsAReviewerSoItCannotWriteAFileChangeTheRepositoryOrBuildTheProject() throws IOException {
        WorkerFixtures.harnessWith(home).queueingValidationsByHand();
        WorkerFixtures.dispatchedShip(home, LAMP.value(), "HRN-3");
        validates(LAMP, committed(LAMP, "lamp.txt", "brass\n", "HRN-3 Fit the lamp"));
        Reviewer reviewer = home.reviewerLaunches().launchTheNextInTurn().orElseThrow();
        Path worktree = home.runtime().lastLaunch().worktree();

        List<HookAnswer> refused = List.of(
                home.guardToolCall().checkForReviewer(reviewer.validation(), new ToolCall("Write", null, worktree.resolve("lamp.txt").toString(), worktree)),
                home.guardToolCall().checkForReviewer(reviewer.validation(), new ToolCall("Edit", null, worktree.resolve("lamp.txt").toString(), worktree)),
                reviewerRuns(reviewer, worktree, "echo dim > lamp.txt"),
                reviewerRuns(reviewer, worktree, "git commit --allow-empty -m 'HRN-3 Fix the lamp'"),
                reviewerRuns(reviewer, worktree, "./mvnw -q test"));
        List<HookAnswer> allowed = List.of(
                home.guardToolCall().checkForReviewer(reviewer.validation(), new ToolCall("Read", null, worktree.resolve("lamp.txt").toString(), worktree)),
                reviewerRuns(reviewer, worktree, "git diff " + home.validations().get(reviewer.validation()).outgoing()),
                reviewerRuns(reviewer, worktree, "printf '{\"findings\": []}' | edi review report --findings -"));

        assertThat(refused).allSatisfy(answer -> assertThat(answer.verdict()).isEqualTo(HookAnswer.Verdict.DENY_THE_TOOL));
        assertThat(refused.getFirst().reason()).contains("a reviewer only reads");
        assertThat(allowed).containsOnly(HookAnswer.PROCEED);
        assertThat(home.jdbc().sql("select count(*) from rule_fired where rule = :rule").param("rule", Rule.REVIEWER_READS_ONLY.id())
                .query(Long.class).single()).isEqualTo(refused.size());
    }

    private HookAnswer reviewerRuns(Reviewer reviewer, Path worktree, String command) {
        return home.guardToolCall().checkForReviewer(reviewer.validation(), new ToolCall("Bash", command, null, worktree));
    }

    private String briefOfTheReviewer() throws IOException {
        return Files.readString(home.runtime().lastLaunch().taskDirectory().resolve("review.md"));
    }

    private String committed(TaskId task, String file, String content, String subject) throws IOException {
        return FixtureRepository.at(home.workersRoot().copyOf(HARNESS, task)).write(file, content).commit(subject).head();
    }

    private void validates(TaskId task, String head) {
        assertThat(home.startValidation().validateTheCopyOf(task, Actor.CORE).head()).isEqualTo(head);
    }
}
