package io.github.ythibos.edi.domain.wake;

import java.util.Optional;
import java.util.stream.Collectors;

import io.github.ythibos.edi.domain.call.CallKey;
import io.github.ythibos.edi.domain.delivery.AnswerToAnAsk;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.UrgentOnASmallerModel;
import io.github.ythibos.edi.domain.event.DomainEvent;
import io.github.ythibos.edi.domain.event.DomainEvent.AskAnswered;
import io.github.ythibos.edi.domain.event.DomainEvent.BoardAnswerRefused;
import io.github.ythibos.edi.domain.event.DomainEvent.BoardAnswered;
import io.github.ythibos.edi.domain.event.DomainEvent.BoardArmed;
import io.github.ythibos.edi.domain.event.DomainEvent.BoardClosed;
import io.github.ythibos.edi.domain.event.DomainEvent.BoardReceiptNotSent;
import io.github.ythibos.edi.domain.event.DomainEvent.BoardRetired;
import io.github.ythibos.edi.domain.event.DomainEvent.BoardRoundPosted;
import io.github.ythibos.edi.domain.event.DomainEvent.BranchDeliveredToCaptain;
import io.github.ythibos.edi.domain.event.DomainEvent.BranchDeliveryFailed;
import io.github.ythibos.edi.domain.event.DomainEvent.CaptainSaid;
import io.github.ythibos.edi.domain.event.DomainEvent.ChangeAppliedToCaptain;
import io.github.ythibos.edi.domain.event.DomainEvent.ChangeNotApplied;
import io.github.ythibos.edi.domain.event.DomainEvent.ChecksLeftToThePrimary;
import io.github.ythibos.edi.domain.event.DomainEvent.CleanupRefused;
import io.github.ythibos.edi.domain.event.DomainEvent.CloneRefreshed;
import io.github.ythibos.edi.domain.event.DomainEvent.ContextLimitReached;
import io.github.ythibos.edi.domain.event.DomainEvent.DecisionAnswered;
import io.github.ythibos.edi.domain.event.DomainEvent.DecisionKeptOpen;
import io.github.ythibos.edi.domain.event.DomainEvent.DecisionMaybeOvertaken;
import io.github.ythibos.edi.domain.event.DomainEvent.DecisionRaised;
import io.github.ythibos.edi.domain.event.DomainEvent.DecisionRoundClosed;
import io.github.ythibos.edi.domain.event.DomainEvent.DeclaredWaitEnded;
import io.github.ythibos.edi.domain.event.DomainEvent.DeferredLaunchFailed;
import io.github.ythibos.edi.domain.event.DomainEvent.DeliveryRefused;
import io.github.ythibos.edi.domain.event.DomainEvent.DispatchDeferred;
import io.github.ythibos.edi.domain.event.DomainEvent.DraftClosed;
import io.github.ythibos.edi.domain.event.DomainEvent.ExchangeMessageArrived;
import io.github.ythibos.edi.domain.event.DomainEvent.ExchangeMessageConfirmed;
import io.github.ythibos.edi.domain.event.DomainEvent.ExchangeOutageBegan;
import io.github.ythibos.edi.domain.event.DomainEvent.DraftMerged;
import io.github.ythibos.edi.domain.event.DomainEvent.StepAfterLandingChecked;
import io.github.ythibos.edi.domain.event.DomainEvent.StepAfterLandingClosed;
import io.github.ythibos.edi.domain.event.DomainEvent.StepAfterLandingMet;
import io.github.ythibos.edi.domain.event.DomainEvent.StepAfterLandingNotChecked;
import io.github.ythibos.edi.domain.event.DomainEvent.StepAfterLandingPutBack;
import io.github.ythibos.edi.domain.event.DomainEvent.StepFactReadable;
import io.github.ythibos.edi.domain.event.DomainEvent.StepFactUnreadable;
import io.github.ythibos.edi.domain.event.DomainEvent.StepsAfterLandingListed;
import io.github.ythibos.edi.domain.event.DomainEvent.StopReplaced;
import io.github.ythibos.edi.domain.event.DomainEvent.DraftOpened;
import io.github.ythibos.edi.domain.event.DomainEvent.DraftRecorded;
import io.github.ythibos.edi.domain.event.DomainEvent.FindingsAnswered;
import io.github.ythibos.edi.domain.event.DomainEvent.FindingsRaised;
import io.github.ythibos.edi.domain.event.DomainEvent.FollowUpHeldBack;
import io.github.ythibos.edi.domain.event.DomainEvent.HeavyRunsAtOnce;
import io.github.ythibos.edi.domain.event.DomainEvent.HoldDateArrived;
import io.github.ythibos.edi.domain.event.DomainEvent.ItemRead;
import io.github.ythibos.edi.domain.event.DomainEvent.LimitResumeHeldBack;
import io.github.ythibos.edi.domain.event.DomainEvent.LimitResumeTyped;
import io.github.ythibos.edi.domain.event.DomainEvent.LostInOutage;
import io.github.ythibos.edi.domain.event.DomainEvent.MechanicalChangeAccepted;
import io.github.ythibos.edi.domain.event.DomainEvent.MechanicalChangeRefused;
import io.github.ythibos.edi.domain.event.DomainEvent.PrimaryTaskChanging;
import io.github.ythibos.edi.domain.event.DomainEvent.RecheckAsked;
import io.github.ythibos.edi.domain.event.DomainEvent.RecoveryChosen;
import io.github.ythibos.edi.domain.event.DomainEvent.RecoveryCostRecorded;
import io.github.ythibos.edi.domain.event.DomainEvent.RecoveryFailed;
import io.github.ythibos.edi.domain.event.DomainEvent.RequestTextRefused;
import io.github.ythibos.edi.domain.event.DomainEvent.ResearchQueuedFirst;
import io.github.ythibos.edi.domain.event.DomainEvent.ReviewCounted;
import io.github.ythibos.edi.domain.event.DomainEvent.ScoutPromoted;
import io.github.ythibos.edi.domain.event.DomainEvent.SliceDispatched;
import io.github.ythibos.edi.domain.event.DomainEvent.SliceNotDispatched;
import io.github.ythibos.edi.domain.event.DomainEvent.SlicePlanned;
import io.github.ythibos.edi.domain.event.DomainEvent.StageChanged;
import io.github.ythibos.edi.domain.event.DomainEvent.ReviewCutOff;
import io.github.ythibos.edi.domain.event.DomainEvent.ReviewerLaunched;
import io.github.ythibos.edi.domain.event.DomainEvent.ReviewerParked;
import io.github.ythibos.edi.domain.event.DomainEvent.ReviewerResumed;
import io.github.ythibos.edi.domain.event.DomainEvent.StageFinished;
import io.github.ythibos.edi.domain.event.DomainEvent.StatusReported;
import io.github.ythibos.edi.domain.event.DomainEvent.SteerAcknowledged;
import io.github.ythibos.edi.domain.event.DomainEvent.SteerNotReceived;
import io.github.ythibos.edi.domain.event.DomainEvent.SteerReceived;
import io.github.ythibos.edi.domain.event.DomainEvent.SteerSent;
import io.github.ythibos.edi.domain.event.DomainEvent.StoryNotPushed;
import io.github.ythibos.edi.domain.event.DomainEvent.StoryPushed;
import io.github.ythibos.edi.domain.event.DomainEvent.TaskAdded;
import io.github.ythibos.edi.domain.event.DomainEvent.TaskAdopted;
import io.github.ythibos.edi.domain.event.DomainEvent.TaskCleanedUp;
import io.github.ythibos.edi.domain.event.DomainEvent.TaskRetiredOnItsOwn;
import io.github.ythibos.edi.domain.event.DomainEvent.TaskCostRecorded;
import io.github.ythibos.edi.domain.event.DomainEvent.TaskCostRecounted;
import io.github.ythibos.edi.domain.event.DomainEvent.TaskDispatched;
import io.github.ythibos.edi.domain.event.DomainEvent.TaskDone;
import io.github.ythibos.edi.domain.event.DomainEvent.TaskDropped;
import io.github.ythibos.edi.domain.event.DomainEvent.TaskHeld;
import io.github.ythibos.edi.domain.event.DomainEvent.TaskImported;
import io.github.ythibos.edi.domain.event.DomainEvent.TaskKeyed;
import io.github.ythibos.edi.domain.event.DomainEvent.TaskNoted;
import io.github.ythibos.edi.domain.event.DomainEvent.TaskReleased;
import io.github.ythibos.edi.domain.event.DomainEvent.TaskRetitled;
import io.github.ythibos.edi.domain.event.DomainEvent.TicketAddedToSprint;
import io.github.ythibos.edi.domain.event.DomainEvent.TicketChoiceRefused;
import io.github.ythibos.edi.domain.event.DomainEvent.TicketCreated;
import io.github.ythibos.edi.domain.event.DomainEvent.TicketLinked;
import io.github.ythibos.edi.domain.event.DomainEvent.TicketTransitioned;
import io.github.ythibos.edi.domain.event.DomainEvent.TicketUpdateRefused;
import io.github.ythibos.edi.domain.event.DomainEvent.ToolCallRefused;
import io.github.ythibos.edi.domain.event.DomainEvent.UsageLimitReached;
import io.github.ythibos.edi.domain.event.DomainEvent.ValidationFailed;
import io.github.ythibos.edi.domain.event.DomainEvent.ValidationPassed;
import io.github.ythibos.edi.domain.event.DomainEvent.ValidationStarted;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkBooked;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkDiscarded;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerAskedToTrust;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerBusyTooLong;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerDied;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerLaunchFailed;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerNotified;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerRanOnAnotherLogin;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerRelaunched;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerRetired;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerSessionEnded;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerStale;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerStarted;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerStopMissed;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerStopRequested;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerSilentSinceLaunch;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerStillStoppedOnAnError;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerStoppedOnAnError;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerQuestionUnanswered;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerTurnEnded;
import io.github.ythibos.edi.domain.exchange.ExchangeMessage;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.status.StatusReport;
import io.github.ythibos.edi.domain.status.WorkerWords;
import io.github.ythibos.edi.domain.worker.ErrorStop;
import io.github.ythibos.edi.domain.worker.WorkerId;

public final class WakeRule {

    private WakeRule() {
    }

    public static Optional<Wake> wakeFor(DomainEvent event, Actor actor) {
        if (actor.equals(Actor.PRIMARY)) {
            return Optional.empty();
        }
        return switch (event) {
            case StatusReported reported -> statusWake(reported);
            case WorkerLaunchFailed failed -> wake(WakeKind.LAUNCH_FAILED, failed, failed.worker(), failed.pane().word());
            case WorkerAskedToTrust asked -> wake(WakeKind.ASKED_TO_TRUST, asked, asked.worker(), asked.directory());
            case DeferredLaunchFailed failed -> wake(WakeKind.DEFERRED_LAUNCH_FAILED, failed, null, failed.because());
            case UsageLimitReached reached -> Optional.of(new Wake(WakeKind.USAGE_LIMIT, reached.task(), reached.worker(),
                    reached.limit().name(), reached.limit().resetsAt()));
            case ContextLimitReached reached -> Optional.of(new Wake(WakeKind.CONTEXT_FULL, reached.task(), reached.worker(), "", reached.fullSince()));
            case WorkerStopMissed missed -> Optional.of(new Wake(stopMissedKindOf(missed), missed.task(), missed.worker(),
                    String.valueOf(missed.message()), missed.stoppedAt()));
            case LimitResumeHeldBack heldBack -> wake(WakeKind.LIMIT_RESUME_HELD_BACK, heldBack, heldBack.worker(), heldBack.pane().word());
            case WorkerDied died -> wake(WakeKind.WORKER_DIED, died, died.worker(), died.cause().sentence());
            case WorkerStoppedOnAnError stopped -> errorStopWake(stopped, stopped.worker(), stopped.stop());
            case WorkerStillStoppedOnAnError stopped -> errorStopWake(stopped, stopped.worker(), stopped.stop());
            case WorkerSilentSinceLaunch silent -> Optional.of(new Wake(WakeKind.SILENT_SINCE_LAUNCH, silent.task(), silent.worker(), "",
                    silent.launchedAt()));
            case WorkerRanOnAnotherLogin ran -> wake(WakeKind.ON_ANOTHER_LOGIN, ran, ran.worker(),
                    ran.ranIn() + " instead of the Claude login " + ran.login() + "'s " + ran.shouldHaveRunIn());
            case LostInOutage lost -> wake(WakeKind.LOST_IN_OUTAGE, lost, lost.worker(), lost.number() + ": " + lost.cause().sentence());
            case WorkerStale stale -> Optional.of(new Wake(WakeKind.WORKER_STALE, stale.task(), stale.worker(), "", stale.quietSince()));
            case WorkerBusyTooLong busy -> Optional.of(new Wake(WakeKind.BUSY_TOO_LONG, busy.task(), busy.worker(), "", busy.busySince()));
            case UrgentOnASmallerModel below -> wake(kindOf(below), below, below.worker(),
                    below.runsOn() + ", below " + below.urgent());
            case HeavyRunsAtOnce atOnce -> wake(WakeKind.HEAVY_RUNS_AT_ONCE, atOnce, atOnce.worker(), runsOf(atOnce));
            case DeclaredWaitEnded ended -> Optional.of(new Wake(WakeKind.WAIT_ENDED, ended.task(), ended.worker(),
                    WorkerWords.quoted(ended.pause().text()), ended.pause().until()));
            case WorkerQuestionUnanswered unanswered -> Optional.of(new Wake(WakeKind.QUESTION_UNANSWERED, unanswered.task(), unanswered.worker(),
                    "(" + unanswered.question().key() + ") " + WorkerWords.quoted(unanswered.question().text()), unanswered.askedAt()));
            case ReviewCutOff cutOff -> cutOffWake(cutOff);
            case HoldDateArrived due -> wake(WakeKind.HOLD_DUE, due, null, due.until().toString());
            case DraftMerged merged -> wake(WakeKind.DRAFT_MERGED, merged, null, merged.address().url());
            case ChecksLeftToThePrimary left -> wake(WakeKind.CHECKS_TO_RUN, left, null, checksOf(left));
            case AskAnswered answered -> wordGivenWake(answered);
            case DraftClosed closed -> wake(WakeKind.DRAFT_CLOSED, closed, null, closed.address().url());
            case BranchDeliveryFailed failed -> wake(WakeKind.DELIVERY_FAILED, failed, null, failed.because());
            case ChangeNotApplied notApplied -> wake(WakeKind.DELIVERY_FAILED, notApplied, null, notApplied.because());
            case CleanupRefused refused -> wake(WakeKind.CLEANUP_REFUSED, refused, null, String.join("; ", refused.findings()));
            case TaskRetiredOnItsOwn retired -> wake(retiredKindOf(retired), retired, null, retired.reason());
            case PrimaryTaskChanging changing -> wake(WakeKind.PRIMARY_TASK_CHANGING, changing, null, changing.because());
            case FollowUpHeldBack heldBack -> wake(WakeKind.FOLLOW_UP_HELD_BACK, heldBack, null, heldBackOf(heldBack));
            case DecisionRaised raised -> wake(WakeKind.DECISION_RAISED, raised, null, raised.number() + " " + raised.card().title());
            case DecisionRoundClosed closed -> wake(WakeKind.DECISION_ROUND, closed, null, closed.number() + " " + closed.title());
            case TicketUpdateRefused refused -> wake(WakeKind.TICKET_REFUSED, refused, null,
                    refused.update() + " of " + refused.key() + ": " + refused.because());
            case TaskKeyed keyed -> wake(WakeKind.TASK_KEYED, keyed, null, keyed.key().toString());
            case DecisionAnswered answered -> wake(WakeKind.DECISION_ANSWERED, answered, null,
                    answered.number() + " in the " + answered.answer().channel().word() + ": " + answered.answer().verbatim());
            case RecheckAsked asked -> wake(WakeKind.RECHECK_ASKED, asked, null, recheckOf(asked));
            case DecisionMaybeOvertaken maybe -> wake(WakeKind.MAYBE_OVERTAKEN, maybe, null, overtakingOf(maybe));
            case BoardAnswered answered -> wake(boardAnsweredKindOf(answered), answered, null, roundOf(answered));
            case BoardAnswerRefused refused -> wake(WakeKind.BOARD_ANSWER_REFUSED, refused, null, refusalOf(refused));
            case BoardReceiptNotSent unsent -> wake(WakeKind.BOARD_RECEIPT_NOT_SENT, unsent, null, receiptOf(unsent));
            case SliceDispatched dispatched -> wake(WakeKind.SLICE_DISPATCHED, dispatched, dispatched.worker(),
                    sliceOf(dispatched.number(), dispatched.plan()));
            case SliceNotDispatched refused -> wake(WakeKind.SLICE_NOT_DISPATCHED, refused, null,
                    sliceOf(refused.number(), refused.plan()) + ": " + refused.because());
            case ExchangeMessageArrived arrived -> Optional.of(new Wake(arrivalKindOf(arrived.message()), null, null, arrivalOf(arrived.message()),
                    arrived.message().sent()));
            case ExchangeOutageBegan began -> Optional.of(new Wake(WakeKind.EXCHANGE_UNREACHABLE, null, null, began.outage().cause(),
                    began.outage().since()));
            case TaskAdded _, TaskNoted _, TaskRetitled _, ItemRead _, TaskHeld _, TaskReleased _, TaskDone _, StageChanged _, DispatchDeferred _,
                    TaskDispatched _, WorkerStarted _, WorkerRetired _, SteerSent _, SteerReceived _, SteerAcknowledged _, SteerNotReceived _,
                    ToolCallRefused _, MechanicalChangeAccepted _, MechanicalChangeRefused _, BranchDeliveredToCaptain _, WorkerRelaunched _,
                    WorkerNotified _, WorkerSessionEnded _, WorkerTurnEnded _, LimitResumeTyped _, RecoveryChosen _, RecoveryFailed _,
                    WorkerStopRequested _, RecoveryCostRecorded _, DeliveryRefused _, DraftRecorded _, DraftOpened _, RequestTextRefused _, CloneRefreshed _,
                    ChangeAppliedToCaptain _, TaskCleanedUp _, TaskCostRecorded _, TaskCostRecounted _,
                    ValidationStarted _, StageFinished _, FindingsRaised _, FindingsAnswered _, ValidationPassed _, ValidationFailed _,
                    ReviewerLaunched _, ReviewerParked _, ReviewerResumed _,
                    TicketCreated _, TicketChoiceRefused _, TicketAddedToSprint _, TicketLinked _, TicketTransitioned _, WorkBooked _,
                    StoryPushed _, StoryNotPushed _, ResearchQueuedFirst _,
                    ReviewCounted _, BoardArmed _, BoardRoundPosted _, BoardClosed _, BoardRetired _, CaptainSaid _, ScoutPromoted _, SlicePlanned _, TaskDropped _,
                    WorkDiscarded _, TaskImported _, TaskAdopted _, StepAfterLandingClosed _, StepAfterLandingChecked _,
                    StepAfterLandingNotChecked _, StepAfterLandingPutBack _, StepsAfterLandingListed _, StepAfterLandingMet _, StepFactUnreadable _, StepFactReadable _,
                    StopReplaced _, DecisionKeptOpen _, ExchangeMessageConfirmed _ -> Optional.empty();
        };
    }

    private static Optional<Wake> errorStopWake(DomainEvent event, WorkerId worker, ErrorStop stop) {
        return Optional.of(new Wake(WakeKind.STOPPED_ON_AN_ERROR, event.task(), worker, stop.error(), stop.endedAt()));
    }

    private static WakeKind kindOf(UrgentOnASmallerModel below) {
        return below.heldByAnOverride() ? WakeKind.URGENT_ON_AN_OVERRIDE_TO_A_SMALLER_MODEL : WakeKind.URGENT_ON_A_SMALLER_MODEL;
    }

    private static WakeKind stopMissedKindOf(WorkerStopMissed missed) {
        return missed.noticeTyped() ? WakeKind.STOP_MISSED : WakeKind.STOP_MISSED_NOTICE_WAITING;
    }

    private static String runsOf(HeavyRunsAtOnce atOnce) {
        return "a " + atOnce.run().words() + " while " + atOnce.beside().stream()
                .map(other -> other.worker() + " runs a " + other.run().words())
                .collect(Collectors.joining(" and "));
    }

    private static Optional<Wake> cutOffWake(ReviewCutOff cutOff) {
        if (!cutOff.reviewer().fellSilent()) {
            return Optional.empty();
        }
        return wake(cutOff.startsAgain() ? WakeKind.REVIEW_CUT_OFF : WakeKind.REVIEW_CUT_OFF_TWICE, cutOff, null,
                cutOff.validation().id() + ": " + cutOff.reviewer().cutOff().reason());
    }

    private static WakeKind retiredKindOf(TaskRetiredOnItsOwn retired) {
        return retired.promotionOwed() ? WakeKind.RETIRED_OWING_ITS_PROMOTION : WakeKind.RETIRED_ON_ITS_OWN;
    }

    private static String checksOf(ChecksLeftToThePrimary left) {
        return left.checks().stream().map(check -> check.call() + " " + WorkerWords.quoted(check.written().text())).collect(Collectors.joining(", "));
    }

    private static Optional<Wake> wordGivenWake(AskAnswered answered) {
        return answered.answer() == AnswerToAnAsk.DO_IT
                ? wake(WakeKind.WORD_GIVEN, answered, null, new CallKey.OfAStep(answered.task(), answered.step()) + " " + WorkerWords.quoted(answered.asked()))
                : Optional.empty();
    }

    private static String heldBackOf(FollowUpHeldBack heldBack) {
        return heldBack.notLanded().stream().map(commit -> commit.shortId() + " " + WorkerWords.quoted(commit.subject())).collect(Collectors.joining(", "))
                + ", while it is held: " + heldBack.heldBy();
    }

    private static String recheckOf(RecheckAsked asked) {
        return asked.note().isEmpty() ? asked.number().toString() : asked.number() + " (\"" + asked.note() + "\")";
    }

    private static String overtakingOf(DecisionMaybeOvertaken maybe) {
        return maybe.number() + " is still open, and the answer to " + maybe.namedBy() + " names it: " + closingOf(maybe) + "; otherwise edi decision keep "
                + maybe.number() + " --despite " + maybe.namedBy() + " keeps it open";
    }

    private static String closingOf(DecisionMaybeOvertaken maybe) {
        return maybe.asksForTheTicket()
                ? maybe.number() + " chooses the ticket of " + maybe.task() + ", so if that answer settled it, key the task with edi task key " + maybe.task()
                        + " <KEY> or drop it with edi task drop " + maybe.task() + " on the captain's drop word"
                : "if that answer settled it, edi decision answer " + maybe.number() + " --overtaken-by " + maybe.namedBy() + " closes it on the captain's words";
    }

    private static WakeKind boardAnsweredKindOf(BoardAnswered answered) {
        return answered.workerGone() ? WakeKind.BOARD_ANSWERED_WORKER_GONE : WakeKind.BOARD_ANSWERED;
    }

    private static String roundOf(BoardAnswered answered) {
        String ending = answered.sessionEnded() ? ", and the captain ended the session" : "";
        return "board " + answered.board() + " round " + answered.round() + ": " + answered.prompts() + " prompt" + (answered.prompts() == 1 ? "" : "s")
                + ending;
    }

    private static String refusalOf(BoardAnswerRefused refused) {
        return "board " + refused.board() + " round " + refused.round() + ": " + refused.number() + " (\"" + refused.verbatim() + "\"): " + refused.because();
    }

    private static String receiptOf(BoardReceiptNotSent unsent) {
        return "board " + unsent.board() + " at " + unsent.file() + " round " + unsent.round() + ": " + unsent.because();
    }

    private static String sliceOf(int number, WorkKey plan) {
        return number + " of the " + plan + " plan";
    }

    private static WakeKind arrivalKindOf(ExchangeMessage message) {
        return message.wantsAReply() ? WakeKind.EXCHANGE_REPLY_WANTED : WakeKind.EXCHANGE_MESSAGE;
    }

    private static String arrivalOf(ExchangeMessage message) {
        return message.name() + " from " + message.sender() + (message.wantsAReply() ? ", which wants a reply" : ", which wants no reply");
    }

    private static Optional<Wake> statusWake(StatusReported reported) {
        StatusReport report = reported.report();
        WakeKind kind = switch (report.state()) {
            case NEEDS_DECISION -> WakeKind.NEEDS_DECISION;
            case BLOCKED -> WakeKind.BLOCKED;
            case FAILED -> WakeKind.FAILED;
            case DONE -> WakeKind.DONE;
            case WORKING, PAUSED, RESOLVED -> null;
        };
        String key = report.key() == null ? "" : "(" + report.key() + ") ";
        return kind == null ? Optional.empty() : wake(kind, reported, reported.worker(), key + WorkerWords.quoted(report.text()));
    }

    private static Optional<Wake> wake(WakeKind kind, DomainEvent event, WorkerId worker, String detail) {
        return Optional.of(new Wake(kind, event.task(), worker, detail, null));
    }
}
