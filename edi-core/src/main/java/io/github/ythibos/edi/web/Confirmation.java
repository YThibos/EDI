package io.github.ythibos.edi.web;

import java.util.List;
import java.util.Optional;

import io.github.ythibos.edi.application.delivery.DeliverDraft.DeliveredDraft;
import io.github.ythibos.edi.application.delivery.DiscardedWork;
import io.github.ythibos.edi.application.delivery.DroppedTask;
import io.github.ythibos.edi.application.delivery.FollowMerges.MergedWork;
import io.github.ythibos.edi.application.delivery.PushBranch.PushedBranch;
import io.github.ythibos.edi.application.delivery.RecountedCosts;
import io.github.ythibos.edi.application.dispatch.DispatchOutcome;
import io.github.ythibos.edi.application.migration.AdoptedTask;
import io.github.ythibos.edi.application.primary.TakeTaskItself.TakenTask;
import io.github.ythibos.edi.application.task.AddedTask;
import io.github.ythibos.edi.application.task.PromotedScout;
import io.github.ythibos.edi.application.tracker.KeyedTask;
import io.github.ythibos.edi.application.worker.SteerWorker;
import io.github.ythibos.edi.application.worker.StopWorker;
import io.github.ythibos.edi.domain.authority.Authorisation;
import io.github.ythibos.edi.domain.board.Board;
import io.github.ythibos.edi.domain.call.CallKey;
import io.github.ythibos.edi.domain.decision.Decision;
import io.github.ythibos.edi.domain.decision.DecisionNumber;
import io.github.ythibos.edi.domain.delivery.AnswerToAnAsk;
import io.github.ythibos.edi.domain.delivery.StepCheck;
import io.github.ythibos.edi.domain.dispatch.ItemReading;
import io.github.ythibos.edi.domain.inbox.InboxMessage;
import io.github.ythibos.edi.domain.look.CaptainsLook;
import io.github.ythibos.edi.domain.plan.Plan;
import io.github.ythibos.edi.domain.task.HoldKind;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.tracker.TicketSettlement;
import io.github.ythibos.edi.domain.validation.FindingAnswer;
import io.github.ythibos.edi.domain.validation.StageName;
import io.github.ythibos.edi.domain.validation.ReviewAtWork;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.worker.Worker;

public sealed interface Confirmation {

    record Queued(AddedTask added) implements Confirmation {
    }

    record Noted(TaskId task) implements Confirmation {
    }

    record Retitled(Task task) implements Confirmation {
    }

    record ItemRead(TaskId task, ItemReading reading) implements Confirmation {
    }

    record Held(Task task, HoldKind kind) implements Confirmation {
    }

    record Released(Task task) implements Confirmation {
    }

    record Raised(DecisionNumber number) implements Confirmation {
    }

    record Answered(Decision decision, Task task, TicketSettlement ticket, Optional<SteerWorker.Steered> carried) implements Confirmation {
    }

    record Dispatched(DispatchOutcome.Launched launched) implements Confirmation {
    }

    record PlannedFirst(DispatchOutcome research) implements Confirmation {
    }

    record Deferred(DispatchOutcome.Deferred deferred) implements Confirmation {
    }

    record StatusRecorded(Worker worker) implements Confirmation {
    }

    record Acknowledged(InboxMessage message) implements Confirmation {
    }

    record Steered(SteerWorker.Steered steered) implements Confirmation {
    }

    record Relaunched(DispatchOutcome.Launched launched) implements Confirmation {
    }

    record StopRequested(StopWorker.StoppedWorker stopped) implements Confirmation {
    }

    record BranchPushed(PushedBranch pushed) implements Confirmation {
    }

    record DraftDelivered(DeliveredDraft delivered) implements Confirmation {
    }

    record MergedWorkFollowedUp(MergedWork work) implements Confirmation {
    }

    record CleanedUp(Task task) implements Confirmation {
    }

    record BoardArmed(Board board) implements Confirmation {
    }

    record BoardRoundPosted(Board board) implements Confirmation {
    }

    record KeptOpen(Decision decision, DecisionNumber despite) implements Confirmation {
    }

    record RecheckAsked(DecisionNumber number) implements Confirmation {
    }

    record Ticked(CallKey call) implements Confirmation {
    }

    record StepChecked(CallKey call, StepCheck check) implements Confirmation {
    }

    record StepNotChecked(CallKey call) implements Confirmation {
    }

    record StepPutBack(CallKey call) implements Confirmation {
    }

    record AskAnswered(CallKey call, AnswerToAnAsk answer) implements Confirmation {
    }

    record CaptainHeard(Authorisation word) implements Confirmation {
    }

    record Looked(CaptainsLook look) implements Confirmation {
    }

    record Promoted(PromotedScout promoted) implements Confirmation {
    }

    record Planned(Plan plan) implements Confirmation {
    }

    record Dropped(DroppedTask dropped) implements Confirmation {
    }

    record Taken(TakenTask taken) implements Confirmation {
    }

    record Finished(Task finished) implements Confirmation {
    }

    record Keyed(KeyedTask keyed) implements Confirmation {
    }

    record Adopted(AdoptedTask adopted) implements Confirmation {
    }

    record CostsRecounted(RecountedCosts recounted) implements Confirmation {
    }

    record WorkDiscarded(DiscardedWork discarded) implements Confirmation {
    }

    record Validating(Validation validation) implements Confirmation {
    }

    record ReviewReported(Validation validation) implements Confirmation {
    }

    record FindingsAnswered(Validation validation, StageName stage, List<Integer> numbers, FindingAnswer answer) implements Confirmation {
    }

    record CoreRestarting(List<ReviewAtWork> reviewsAtWork) implements Confirmation {

        public CoreRestarting {
            reviewsAtWork = List.copyOf(reviewsAtWork);
        }
    }

    record CoreStopping(List<Worker> stoppedWorkers) implements Confirmation {

        public CoreStopping {
            stoppedWorkers = List.copyOf(stoppedWorkers);
        }
    }
}
