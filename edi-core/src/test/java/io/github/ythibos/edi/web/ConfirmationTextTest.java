package io.github.ythibos.edi.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.application.delivery.DeliverDraft.DeliveredDraft;
import io.github.ythibos.edi.application.delivery.DroppedTask;
import io.github.ythibos.edi.application.delivery.FollowMerges.CleanUp;
import io.github.ythibos.edi.application.delivery.FollowMerges.MergedWork;
import io.github.ythibos.edi.application.delivery.RecountedCosts;
import io.github.ythibos.edi.application.delivery.RecountedCosts.Recount;
import io.github.ythibos.edi.application.dispatch.DispatchOutcome.Launched;
import io.github.ythibos.edi.application.dispatch.DispatchOutcome.UnresumedSession;
import io.github.ythibos.edi.application.task.AddedTask;
import io.github.ythibos.edi.application.tracker.KeyedTask;
import io.github.ythibos.edi.application.worker.SteerDelivery;
import io.github.ythibos.edi.application.worker.SteerWorker;
import io.github.ythibos.edi.application.worker.StopWorker.StoppedWorker;
import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.decision.DecisionNumber;
import io.github.ythibos.edi.domain.delivery.AnswerToAnAsk;
import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.delivery.ForgeKind;
import io.github.ythibos.edi.domain.delivery.ForgeRepository;
import io.github.ythibos.edi.domain.delivery.HeadChecks;
import io.github.ythibos.edi.domain.delivery.MergeRequestAddress;
import io.github.ythibos.edi.domain.delivery.MergeRequestState;
import io.github.ythibos.edi.domain.delivery.Mergeability;
import io.github.ythibos.edi.domain.call.CallKey;
import io.github.ythibos.edi.domain.delivery.StepAfterLanding;
import io.github.ythibos.edi.domain.delivery.StepCheck;
import io.github.ythibos.edi.domain.delivery.MergeRequestView;
import io.github.ythibos.edi.domain.delivery.PipelineIntent;
import io.github.ythibos.edi.domain.delivery.TaskCost;
import io.github.ythibos.edi.domain.delivery.StepsOfALanding;
import io.github.ythibos.edi.domain.delivery.StepKind;
import io.github.ythibos.edi.domain.delivery.WrittenStep;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.dispatch.ChosenRoute;
import io.github.ythibos.edi.domain.dispatch.EffortLevel;
import io.github.ythibos.edi.domain.dispatch.ItemReading;
import io.github.ythibos.edi.domain.dispatch.ModelId;
import io.github.ythibos.edi.domain.dispatch.Route;
import io.github.ythibos.edi.domain.inbox.InboxMessage;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.status.StatusKey;
import io.github.ythibos.edi.domain.status.StatusReport;
import io.github.ythibos.edi.domain.status.StatusState;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.Hold;
import io.github.ythibos.edi.domain.task.HoldKind;
import io.github.ythibos.edi.domain.task.HoldUntil;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.tracker.StoryPush;
import io.github.ythibos.edi.domain.ticket.StepsOfATicket;
import io.github.ythibos.edi.domain.tracker.Ticket;
import io.github.ythibos.edi.domain.tracker.TicketSettlement;
import io.github.ythibos.edi.domain.validation.Finding;
import io.github.ythibos.edi.domain.validation.FindingAction;
import io.github.ythibos.edi.domain.validation.FindingSeverity;
import io.github.ythibos.edi.domain.validation.ReviewAtWork;
import io.github.ythibos.edi.domain.validation.Reviewer;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.validation.ValidationId;
import io.github.ythibos.edi.domain.validation.ValidationOutcome;
import io.github.ythibos.edi.domain.validation.ReviewScope;
import io.github.ythibos.edi.domain.validation.ValidationStage;
import io.github.ythibos.edi.domain.worker.BootId;
import io.github.ythibos.edi.domain.worker.LaunchKind;
import io.github.ythibos.edi.domain.worker.LoginName;
import io.github.ythibos.edi.domain.worker.TokenUsage;
import io.github.ythibos.edi.domain.worker.UsageLimit;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.domain.worker.WorkerId;
import io.github.ythibos.edi.domain.worker.WorkerLaunch;
import io.github.ythibos.edi.domain.worker.WorkerWindow;
import io.github.ythibos.edi.testing.Stages;
import io.github.ythibos.edi.testing.ValidationFixtures;

class ConfirmationTextTest {

    private static final TaskId LANTERN = new TaskId("lantern");

    private final ConfirmationText text = new ConfirmationText();

    @Test
    void confirmsEachChangeInOneLine() {
        assertThat(text.text(new Confirmation.Queued(new AddedTask(new TaskId("lantern"), null, null)))).isEqualTo("Queued lantern.\n");
        assertThat(text.text(new Confirmation.Noted(new TaskId("lantern")))).isEqualTo("Noted on lantern.\n");
        assertThat(text.text(new Confirmation.ItemRead(new TaskId("lantern"), new ItemReading(List.of()))))
                .isEqualTo("Recorded that the item of lantern leaves nothing open.\n");
        assertThat(text.text(new Confirmation.ItemRead(new TaskId("lantern"), new ItemReading(List.of(new DecisionNumber(7), new DecisionNumber(8))))))
                .isEqualTo("Recorded that the item of lantern left open what D7 and D8 settled.\n");
        assertThat(text.text(new Confirmation.Held(PresenterFixtures.heldHorn(), HoldKind.DEFERRAL)))
                .isEqualTo("Held fog-horn (deferral, until 2026-11-01): after the storm\n");
        assertThat(text.text(new Confirmation.Released(PresenterFixtures.lantern()))).isEqualTo("Released lantern; it is queued again.\n");
        assertThat(text.text(new Confirmation.Raised(new DecisionNumber(58)))).isEqualTo("D58\n");
    }

    @Test
    void countsTheFindingsOfAReportedReviewInTheSingularOrThePlural() {
        Finding dim = Finding.raised(FindingSeverity.WARNING, "lantern.txt", 1, "The lantern is dim.", FindingAction.FIX);

        assertThat(text.text(new Confirmation.ReviewReported(reviewed(List.of()))))
                .isEqualTo("The review of validation 7 is recorded with 0 findings; your review is over, and I close this session.\n");
        assertThat(text.text(new Confirmation.ReviewReported(reviewed(List.of(dim)))))
                .isEqualTo("The review of validation 7 is recorded with 1 finding; your review is over, and I close this session.\n");
        assertThat(text.text(new Confirmation.ReviewReported(reviewed(List.of(dim, dim)))))
                .isEqualTo("The review of validation 7 is recorded with 2 findings; your review is over, and I close this session.\n");
    }

    @Test
    void confirmsTheReleaseThatRetiresAnAnsweredCaptainItem() {
        Task retired = Stages.answered(PresenterFixtures.captainItem()
                .held(PresenterFixtures.openDecision().holdOnItsTask()), Instant.parse("2026-10-15T10:00:00Z"));

        assertThat(text.text(new Confirmation.Released(retired))).isEqualTo("Released lamp-choice; its question is answered, so it is done.\n");
    }

    @Test
    void confirmsAnAnswerAndWhatBecameOfItsTask() {
        Task closed = Stages.answered(PresenterFixtures.captainItem()
                .held(PresenterFixtures.openDecision().holdOnItsTask()), Instant.parse("2026-10-15T10:00:00Z"));

        assertThat(text.text(new Confirmation.Answered(PresenterFixtures.answeredDecision(), closed, TicketSettlement.none(), Optional.empty())))
                .isEqualTo("Recorded the answer to D58 (option A); lamp-choice is done.\n");
    }

    @Test
    void confirmsAnAnswerThatLeavesItsTaskWaitingOnAnotherHold() {
        Task stillDeferred = PresenterFixtures.lantern().held(new Hold.Deferral("After the frost.", HoldUntil.day(LocalDate.of(2026, 12, 15)), PresenterFixtures.AT));

        assertThat(text.text(new Confirmation.Answered(PresenterFixtures.answeredDecision(), stillDeferred, TicketSettlement.none(), Optional.empty())))
                .isEqualTo("Recorded the answer to D58 (option A); lantern still waits: deferred: After the frost.\n");
    }

    @Test
    void confirmsAnAnswerCarriedToTheWorkerWaitingOnItsQuestion() {
        Task released = PresenterFixtures.lantern();
        Worker waiting = relaunchedAs(LaunchKind.DISPATCH);
        InboxMessage carried = InboxMessage.sent(LANTERN, 2, "Answer to D58", new StatusKey("lamp-choice"), PresenterFixtures.AT);
        Optional<SteerWorker.Steered> steered = Optional.of(new SteerWorker.Steered(carried, waiting, SteerDelivery.AT_THE_NEXT_STOP));

        assertThat(text.text(new Confirmation.Answered(PresenterFixtures.answeredDecision(), released, TicketSettlement.none(), steered)))
                .isEqualTo("Recorded the answer to D58 (option A); lantern is queued again. The answer resolves lamp-choice, the question its worker waits on."
                        + " Message 2 waits for lantern#2; it is busy, so its next stop delivers the message.\n");
    }

    @Test
    void confirmsAnAnswerCarriedToItsWorkerWithoutResolvingTheQuestionItAskedLater() {
        Task released = PresenterFixtures.lantern();
        Worker waiting = relaunchedAs(LaunchKind.DISPATCH)
                .reported(new StatusReport(StatusState.NEEDS_DECISION, new StatusKey("lamp-colour"), null, "Which colour?"), PresenterFixtures.AT);
        InboxMessage carried = InboxMessage.sent(LANTERN, 2, "Answer to D58", null, PresenterFixtures.AT);
        Optional<SteerWorker.Steered> steered = Optional.of(new SteerWorker.Steered(carried, waiting, SteerDelivery.AT_THE_NEXT_STOP));

        assertThat(text.text(new Confirmation.Answered(PresenterFixtures.answeredDecision(), released, TicketSettlement.none(), steered)))
                .isEqualTo("Recorded the answer to D58 (option A); lantern is queued again. The answer goes to its worker without resolving the question"
                        + " it asked after the decision was raised; that question stays open. Message 2 waits for lantern#2; it is busy, so its next stop delivers the message.\n");
    }

    @Test
    void confirmsAnAnswerThatSendsADeliveryBackToAWorkerThatWaitsOnNoQuestion() {
        Worker delivered = relaunchedAs(LaunchKind.DISPATCH).reported(new StatusReport(StatusState.DONE, null, null, "Delivered."), PresenterFixtures.AT);
        InboxMessage carried = InboxMessage.sent(LANTERN, 2, "Answer to D58", null, PresenterFixtures.AT);
        Optional<SteerWorker.Steered> steered = Optional.of(new SteerWorker.Steered(carried, delivered, SteerDelivery.AT_THE_NEXT_STOP));

        assertThat(text.text(new Confirmation.Answered(PresenterFixtures.answeredDecision(), PresenterFixtures.lantern(), TicketSettlement.none(), steered)))
                .contains(" The answer sends the delivery back to its worker, and the task is changing until its next done. Message 2 waits for lantern#2;")
                .doesNotContain("question");
    }

    @Test
    void confirmsTheTicketATaskBooksItsWorkOn() {
        WorkKey lamps = WorkKey.parse("SVC-40");

        assertThat(text.text(new Confirmation.Queued(new AddedTask(LANTERN, new Ticket(lamps, "Harbour lamps", "To Do"), null))))
                .isEqualTo("Queued lantern on SVC-40: Harbour lamps.\n");
        assertThat(text.text(new Confirmation.Queued(new AddedTask(LANTERN, null, new DecisionNumber(59)))))
                .isEqualTo("Queued lantern; D59 asks which ticket it books on, and it waits for that answer.\n");
        assertThat(answerWith(new TicketSettlement.Keyed(lamps, true))).endsWith(" It books its work on SVC-40, the ticket you created.\n");
        assertThat(answerWith(new TicketSettlement.Keyed(lamps, false))).endsWith(" It books its work on SVC-40.\n");
        assertThat(answerWith(new TicketSettlement.CreatedWithoutItsFields(lamps, "the epic link is not allowed")))
                .endsWith(" It books its work on SVC-40, the ticket you created, but the tracker refused its fields: the epic link is not allowed\n");
        assertThat(answerWith(new TicketSettlement.Pending("JIRA cannot be reached.")))
                .endsWith(" Its ticket is not settled yet: JIRA cannot be reached. You try again every 30 seconds.\n");
        assertThat(answerWith(new TicketSettlement.AskedAgain("JIRA found nothing for the ticket SVC-77 (HTTP 404).")))
                .endsWith(" You could not carry out the answer, so you raised the decision again: JIRA found nothing for the ticket SVC-77 (HTTP 404).\n");
        assertThat(answerWith(new TicketSettlement.DropChosen())).endsWith(" It books on no ticket; the answer authorises edi task drop lamp-choice.\n");
    }

    @Test
    void confirmsAKeyGivenAfterIntakeAndTheTicketDecisionItOrADropAnswers() {
        Task lantern = PresenterFixtures.lantern();

        assertThat(text.text(new Confirmation.Keyed(new KeyedTask(lantern, null)))).isEqualTo("Keyed lantern on HRN-3.\n");
        assertThat(text.text(new Confirmation.Keyed(new KeyedTask(lantern, new DecisionNumber(87)))))
                .isEqualTo("Keyed lantern on HRN-3; the key answers D87, its ticket decision, and releases it.\n");
        assertThat(text.text(new Confirmation.Dropped(new DroppedTask(lantern, List.of(), new DecisionNumber(87)))))
                .isEqualTo("Dropped lantern on the captain's word; the drop answers D87, its ticket decision; nothing unlanded was discarded.\n");
    }

    @Test
    void confirmsARecountOfTaskCostsWithEachCostItChanged() {
        LocalDate since = LocalDate.parse("2026-11-02");
        TaskCost inflated = new TaskCost(new TaskId("lantern"), null, new TokenUsage(1, 2, 3, 4), new TokenUsage(905040, 900000, 5000, 700), Instant.parse("2026-11-02T08:00:00Z"));
        TaskCost unknown = new TaskCost(new TaskId("lamp"), null, new TokenUsage(1, 2, 3, 4), null, Instant.parse("2026-11-02T08:00:00Z"));
        TokenUsage spent = new TokenUsage(40, 900000, 5000, 700);
        List<Recount> changed = List.of(new Recount(inflated, inflated.withPipelineSpend(spent)), new Recount(unknown, unknown.withPipelineSpend(spent)));

        assertThat(text.text(new Confirmation.CostsRecounted(new RecountedCosts(since, 3, changed)))).isEqualTo(
                "Recounted the pipeline's spend of 3 task costs counted since 2026-11-02; 2 changed: lantern from 1810740 to 905740 tokens;"
                        + " lamp from unknown to 905740 tokens.\n");
        assertThat(text.text(new Confirmation.CostsRecounted(new RecountedCosts(since, 1, List.of()))))
                .isEqualTo("Recounted the pipeline's spend of 1 task cost counted since 2026-11-02; none changed.\n");
    }

    @Test
    void confirmsAStopAndASteerWithWhatAFullContextNeeds() {
        Worker lamp = Worker.launched(WorkerId.first(LANTERN), UUID.randomUUID(), CategoryId.IMPLEMENTATION,
                new Route(new ModelId("claude-opus-5-5"), EffortLevel.HIGH), new WorkerWindow("edi", 1L, PresenterFixtures.AT, "@1", 2L),
                new WorkerLaunch(LaunchKind.DISPATCH, PresenterFixtures.AT, new BootId("boot"), LoginName.DEFAULT));
        Instant stopped = PresenterFixtures.AT.plusSeconds(60);

        assertThat(text.text(new Confirmation.StopRequested(new StoppedWorker(lamp.stopRequested(stopped), List.of()))))
                .isEqualTo("Stopping lantern#1: you signalled its processes, and those still running in ten seconds are killed;"
                        + " edi worker relaunch lantern resumes its session.\n");
        assertThat(text.text(new Confirmation.StopRequested(new StoppedWorker(lamp.stopRequested(stopped), List.of(4101L)))))
                .startsWith("Stopping lantern#1: you signalled its processes and process 4101, which it left running in its copy, and those still");
        assertThat(text.text(new Confirmation.StopRequested(new StoppedWorker(lamp.stopRequested(stopped), List.of(4101L, 4102L)))))
                .startsWith("Stopping lantern#1: you signalled its processes and processes 4101, 4102, which it left running in its copy, and");
        assertThat(text.text(new Confirmation.StopRequested(new StoppedWorker(lamp.promptSubmitted(stopped).contextFilled(stopped).stopRequested(stopped),
                List.of()))))
                .endsWith("; edi worker relaunch lantern starts a fresh session with a handover, since its context is full.\n");
        assertThat(text.text(new Confirmation.Steered(new SteerWorker.Steered(InboxMessage.sent(LANTERN, 1, "Use the brass lamp.", null, stopped), lamp,
                SteerDelivery.WAITING_FOR_A_FRESH_SESSION)))).isEqualTo("Message 1 waits for lantern#1, whose context is full; the message waits in its"
                        + " inbox for the fresh session that edi worker relaunch starts.\n");
    }

    @Test
    void confirmsADispatchWithTheRuleThatChoseItsModelAndTheSizeItMatched() {
        Worker dispatched = relaunchedAs(LaunchKind.DISPATCH);
        ChosenRoute small = ChosenRoute.chosenBy(new Route(new ModelId("claude-sonnet-5-5"), EffortLevel.HIGH), "the override for EDI on implementation of size S");

        assertThat(text.text(new Confirmation.Dispatched(new Launched(dispatched, small, BranchName.parse("feature/HRN-3"),
                Path.of("/edi/worktrees/harness/lantern"), null))))
                .isEqualTo("Dispatched lantern to lantern#2 (implementation, claude-sonnet-5-5 at high, chosen by the override for EDI on implementation"
                        + " of size S) on feature/HRN-3 in /edi/worktrees/harness/lantern.\n");
    }

    @Test
    void confirmsWhetherARelaunchResumedItsSessionOrStartedAfresh() {
        UUID lost = UUID.fromString("4d532fb2-0000-4000-8000-000000000001");
        Worker resumed = relaunchedAs(LaunchKind.RESUME);
        Worker fresh = relaunchedAs(LaunchKind.FRESH);
        BranchName branch = BranchName.parse("feature/HRN-3");
        Path copy = Path.of("/edi/worktrees/harness/lantern");

        assertThat(text.text(new Confirmation.Relaunched(new Launched(resumed, routeOf(resumed), branch, copy, null)))).isEqualTo("Relaunched lantern as lantern#2"
                + " (implementation, claude-opus-5-5 at high, chosen by the category implementation), resuming session " + resumed.session() + ", in /edi/worktrees/harness/lantern.\n");
        assertThat(text.text(new Confirmation.Relaunched(new Launched(fresh, routeOf(fresh), branch, copy, null))))
                .contains(", with a fresh session and a handover, in /edi/worktrees/harness/lantern.\n");
        assertThat(text.text(new Confirmation.Relaunched(new Launched(fresh, routeOf(fresh), branch, copy, UnresumedSession.withoutATranscript(lost))))).contains(", with a fresh session and a handover"
                + " because session 4d532fb2-0000-4000-8000-000000000001 left no transcript to resume, in /edi/worktrees/harness/lantern.\n");
    }

    @Test
    void confirmsADeliveryAMergeAndACleanUp() {
        MergeRequestAddress address = new MergeRequestAddress(ForgeRepository.registered(ForgeKind.GITHUB, null, "example-owner/harness"), 7);
        MergeRequestView merged = new MergeRequestView(address, MergeRequestState.MERGED, true, "feature/HRN-3", "main", "1111", HeadChecks.UNDECIDED, Mergeability.UNDECIDED, "3333", Instant.parse("2026-10-16T10:00:00Z"), List.of());
        Delivery delivery = Delivery.of(LANTERN, new MergeRequestView(address, MergeRequestState.OPEN, true, "feature/HRN-3", "main", "1111", HeadChecks.UNDECIDED, Mergeability.UNDECIDED, null, null, List.of()),
                new BaseBranch("main"),
                Instant.parse("2026-10-16T09:00:00Z"));

        assertThat(text.text(new Confirmation.DraftDelivered(new DeliveredDraft(delivery, true)))).isEqualTo(
                "Opened the draft https://github.com/example-owner/harness/pull/7 for lantern; you watch it until the captain merges it.\n");
        assertThat(text.text(new Confirmation.DraftDelivered(new DeliveredDraft(delivery, false)))).startsWith("Recorded the open draft ");
        assertThat(text.text(new Confirmation.MergedWorkFollowedUp(new MergedWork(LANTERN, delivery.observed(merged, new BaseBranch("main"), Instant.parse("2026-10-16T10:00:00Z")), new CleanUp(true, null, false), Optional.empty(), List.of(), List.of(), Optional.empty())))).isEqualTo(
                "Recorded the merge of https://github.com/example-owner/harness/pull/7 as 3333; lantern is cleaned up and done.\n");
        assertThat(text.text(new Confirmation.MergedWorkFollowedUp(new MergedWork(LANTERN, null, new CleanUp(false, "a commit is not landed", false), Optional.empty(), List.of(), List.of(), Optional.empty()))))
                .isEqualTo("The captain merged lantern locally; lantern is not cleaned up yet: a commit is not landed\n");
        assertThat(text.text(new Confirmation.MergedWorkFollowedUp(new MergedWork(LANTERN, null, new CleanUp(true, null, false),
                Optional.of(new StoryPush.Pushed(WorkKey.parse("HRN-3"), "stories/HRN-3.md")), List.of(), List.of(), Optional.empty())))).isEqualTo(
                "The captain merged lantern locally; lantern is cleaned up and done. The story of HRN-3 was pushed to its ticket from stories/HRN-3.md.\n");
        assertThat(text.text(new Confirmation.MergedWorkFollowedUp(new MergedWork(LANTERN, null, new CleanUp(true, null, false),
                Optional.of(new StoryPush.Skipped(WorkKey.parse("HRN-3"), "no story file in the story directory is named after HRN-3")), List.of(), List.of(), Optional.empty())))).isEqualTo(
                "The captain merged lantern locally; lantern is cleaned up and done."
                        + " The story of HRN-3 was not pushed: no story file in the story directory is named after HRN-3.\n");
        assertThat(text.text(new Confirmation.MergedWorkFollowedUp(new MergedWork(LANTERN, null, new CleanUp(true, null, false),
                Optional.of(new StoryPush.Failed(WorkKey.parse("HRN-3"), "JIRA cannot be reached")), List.of(), List.of(), Optional.empty())))).isEqualTo(
                "The captain merged lantern locally; lantern is cleaned up and done."
                        + " The push of the story of HRN-3 failed, and is recorded on the task: JIRA cannot be reached\n");
        assertThat(text.text(new Confirmation.CleanedUp(PresenterFixtures.lantern()))).isEqualTo(
                "Cleaned up lantern: its work is landed, its isolated copy and branch are removed, and the task is done.\n");
    }

    @Test
    void listsTheStepsAfterTheMergeInTheOutcomeOfAMergeAndSaysHowToCloseThem() {
        MergedWork work = new MergedWork(LANTERN, null, new CleanUp(true, null, false), Optional.empty(),
                List.of(new StepAfterLanding(LANTERN, 1, WrittenStep.unmarked("Run the simulator script.")), new StepAfterLanding(LANTERN, 2, WrittenStep.unmarked("Restart the gateway."))),
                List.of(), Optional.empty());

        assertThat(text.text(new Confirmation.MergedWorkFollowedUp(work))).isEqualTo("""
                The captain merged lantern locally; lantern is cleaned up and done.
                The captain's to do after the merge, until he says he did each one; close one with edi tick <call> and his cited message, and check yourself, with edi step checked <call>, each one a command can answer:
                  step:lantern:1  Run the simulator script.
                  step:lantern:2  Restart the gateway.
                """);
    }

    @Test
    void namesTheChecksOfThePrimaryApartFromTheStepsOfTheCaptain() {
        MergedWork work = new MergedWork(LANTERN, null, new CleanUp(true, null, false), Optional.empty(), List.of(),
                List.of(new StepAfterLanding(LANTERN, 2, new WrittenStep(StepKind.CHECK, "`lantern --test` -> the flame burns", List.of()))), Optional.empty());

        assertThat(text.text(new Confirmation.MergedWorkFollowedUp(work))).isEqualTo("""
                The captain merged lantern locally; lantern is cleaned up and done.
                Yours to check after the merge, and not on the captain's list; read each command a worker wrote before you run it, and record what it answered with edi step checked <call>:
                  step:lantern:2  Check: `lantern --test` -> the flame burns
                """);
    }

    @Test
    void saysWhatACheckDidToItsStep() {
        CallKey step = CallKey.parse("step:lantern:1");

        assertThat(text.text(new Confirmation.StepChecked(step, checkOfTheLantern("passed")))).isEqualTo(
                "Ticked step:lantern:1 on your check; the sitrep page folds it under \"Checked for you\" with its evidence,"
                        + " and the captain can put it back on his list.\n");
        assertThat(text.text(new Confirmation.StepChecked(step, checkOfTheLantern("failed")))).isEqualTo(
                "step:lantern:1 failed its check, so it stays open with the evidence; file the bug, tell the captain, and check it again once it is fixed, an ask for his word only after a new do it.\n");
        assertThat(text.text(new Confirmation.StepNotChecked(step))).isEqualTo("step:lantern:1 is on the captain's list, with the reason you could not check it.\n");
        assertThat(text.text(new Confirmation.StepPutBack(step))).isEqualTo("step:lantern:1 is back on the captain's list: only his own tick closes it, or for an ask for his word also a new do it.\n");
    }

    @Test
    void saysWhatTheCaptainsAnswerToAnAskLeavesToDo() {
        CallKey.OfAStep ask = new CallKey.OfAStep(LANTERN, 1);

        assertThat(text.text(new Confirmation.AskAnswered(ask, AnswerToAnAsk.DO_IT))).isEqualTo(
                "Recorded the captain's word on step:lantern:1, for that one act; you do it and tick it with its evidence.\n");
        assertThat(text.text(new Confirmation.AskAnswered(ask, AnswerToAnAsk.MYSELF))).isEqualTo(
                "step:lantern:1 is the captain's own to do, and stays on his list until he ticks it.\n");
        assertThat(text.text(new Confirmation.AskAnswered(ask, AnswerToAnAsk.NOT_NOW))).isEqualTo(
                "step:lantern:1 waits as a quiet line on the sitrep page until the captain answers it again.\n");
    }

    @Test
    void namesTheAsksOfAMergeApartFromWhatTheCaptainDoes() {
        List<StepAfterLanding> steps = List.of(new StepAfterLanding(LANTERN, 1, new WrittenStep(StepKind.WORD, "server", "Restart the gateway.", List.of())));
        MergedWork work = new MergedWork(LANTERN, null, new CleanUp(true, null, false), Optional.empty(), steps, List.of(), Optional.empty());

        assertThat(text.text(new Confirmation.MergedWorkFollowedUp(work))).isEqualTo("""
                The captain merged lantern locally; lantern is cleaned up and done.
                Asks for the captain's word, each an entry of its own on the sitrep page; do one only once he says do it, which wakes you:
                  step:lantern:1  Word (server): Restart the gateway.
                """);
    }

    private static StepCheck checkOfTheLantern(String verdict) {
        return StepCheck.reported("lantern --test", "the flame burns", verdict, PresenterFixtures.AT);
    }

    @Test
    void addsTheOpenTotalAndTheCallOfTheTicketToTheStepsOfAMergedDeliveryInATicketOfSeveralSlices() {
        List<StepAfterLanding> steps = List.of(new StepAfterLanding(LANTERN, 1, WrittenStep.unmarked("Run the simulator script.")));
        StepsOfATicket ticket = new StepsOfATicket(new io.github.ythibos.edi.domain.ticket.Ticket(WorkKey.parse("HRN-3"), List.of(PresenterFixtures.lantern(), PresenterFixtures.heldHorn()), List.of()),
                List.of(new StepsOfALanding(LANTERN, steps, Map.of(), List.of(), List.of()),
                        new StepsOfALanding(PresenterFixtures.heldHorn().id(), List.of(new StepAfterLanding(PresenterFixtures.heldHorn().id(), 1,
                                WrittenStep.unmarked("Tell the crew."))), Map.of(), List.of(), List.of())));
        MergedWork work = new MergedWork(LANTERN, null, new CleanUp(true, null, false), Optional.empty(), steps, List.of(), Optional.of(ticket));

        assertThat(text.text(new Confirmation.MergedWorkFollowedUp(work))).isEqualTo("""
                The captain merged lantern locally; lantern is cleaned up and done.
                The captain's to do after the merge, until he says he did each one; close one with edi tick <call> and his cited message, and check yourself, with edi step checked <call>, each one a command can answer:
                  step:lantern:1  Run the simulator script.
                Its ticket HRN-3 holds 2 steps open in its entry; close every one with edi tick ticket:HRN-3 and his cited message.
                """);
    }

    @Test
    void saysThatTheWalkThroughWaitsWhileASliceOfTheTicketIsAtWork() {
        Task bell = Stages.working(PresenterFixtures.lantern());
        StepsOfATicket ticket = new StepsOfATicket(new io.github.ythibos.edi.domain.ticket.Ticket(WorkKey.parse("HRN-3"), List.of(bell, PresenterFixtures.heldHorn()), List.of()),
                List.of(new StepsOfALanding(LANTERN, List.of(new StepAfterLanding(LANTERN, 1, new WrittenStep(StepKind.LOOK, "looks", "See the flame.", List.of()))),
                        Map.of(), List.of(), List.of())));

        assertThat(text.text(new Confirmation.MergedWorkFollowedUp(new MergedWork(LANTERN, null, new CleanUp(true, null, false), Optional.empty(), List.of(),
                List.of(), Optional.of(ticket))))).isEqualTo("The captain merged lantern locally; lantern is cleaned up and done.\nThe walk-through of HRN-3, 1 stop, waits as"
                        + " a quiet line while " + io.github.ythibos.edi.domain.ticket.Ticket.nameOf(bell) + " is at work, so ask the captain for none of it yet;"
                        + " he opens it sooner with \"Walk it now\" on the sitrep page.\n");
    }

    @Test
    void addsOnlyTheTicketTotalWhenTheMergedDeliveryHasNoStepOfItsOwn() {
        Task horn = PresenterFixtures.heldHorn();
        StepsOfATicket ticket = new StepsOfATicket(new io.github.ythibos.edi.domain.ticket.Ticket(WorkKey.parse("HRN-3"), List.of(PresenterFixtures.lantern(), horn), List.of()),
                List.of(new StepsOfALanding(horn.id(), List.of(new StepAfterLanding(horn.id(), 1, WrittenStep.unmarked("Tell the crew."))), Map.of(), List.of(), List.of())));

        assertThat(text.text(new Confirmation.MergedWorkFollowedUp(new MergedWork(LANTERN, null, new CleanUp(true, null, false), Optional.empty(), List.of(),
                List.of(), Optional.of(ticket))))).isEqualTo("""
                The captain merged lantern locally; lantern is cleaned up and done.
                Its ticket HRN-3 holds 1 step open in its entry; close every one with edi tick ticket:HRN-3 and his cited message.
                """);
    }

    @Test
    void namesTheReviewsARestartCutsOffAndTheOneThatGoesOnAfterIt() {
        Validation lantern = ValidationFixtures.reviewing(LANTERN, 12, "2222");
        Reviewer reviewer = ValidationFixtures.readerOf(lantern);
        Reviewer parked = reviewer.parkedOn(new UsageLimit("session limit", PresenterFixtures.AT.plusSeconds(3600)), PresenterFixtures.AT);

        assertThat(text.text(new Confirmation.CoreRestarting(List.of()))).isBlank();
        assertThat(text.text(new Confirmation.CoreRestarting(List.of(new ReviewAtWork(lantern, reviewer), new ReviewAtWork(lantern, parked))))).isEqualTo("""
                Validation 12 of lantern is in its review: the restart cuts it off, and the new core starts it again.
                Validation 12 of lantern is in its review, which waits for a usage limit to reset and goes on after the restart.
                """);
    }

    private String answerWith(TicketSettlement ticket) {
        Task released = Stages.answered(PresenterFixtures.captainItem()
                .held(PresenterFixtures.openDecision().holdOnItsTask()), Instant.parse("2026-10-15T10:00:00Z"));
        return text.text(new Confirmation.Answered(PresenterFixtures.answeredDecision(), released, ticket, Optional.empty()));
    }

    private static ChosenRoute routeOf(Worker worker) {
        return ChosenRoute.chosenBy(worker.route(), "the category " + worker.category());
    }

    private static Worker relaunchedAs(LaunchKind kind) {
        return Worker.launched(WorkerId.first(LANTERN).next(), UUID.randomUUID(), CategoryId.IMPLEMENTATION,
                new Route(new ModelId("claude-opus-5-5"), EffortLevel.HIGH), new WorkerWindow("edi", 1L, PresenterFixtures.AT, "@2", 3L),
                new WorkerLaunch(kind, PresenterFixtures.AT, new BootId("boot"), LoginName.DEFAULT));
    }

    private static Validation reviewed(List<Finding> findings) {
        return new Validation(new ValidationId(7), LANTERN, "2222", new BaseBranch("main"), "1111", new PipelineIntent("Light the lantern."),
                true, Validation.FIRST_ROUND, ReviewScope.WHOLE_CHANGE, List.of(ValidationStage.reviewing().reviewed(findings)), ValidationOutcome.RUNNING, PresenterFixtures.AT);
    }
}
