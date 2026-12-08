package io.github.ythibos.edi.application.delivery;

import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.process.ProgramFailure;
import io.github.ythibos.edi.adapter.store.BoardStore;
import io.github.ythibos.edi.adapter.store.DecisionStore;
import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.LoggedEvent;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.application.worker.WorkerContext;
import io.github.ythibos.edi.application.worker.WorkerContext.Workplace;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.authority.CaptainWordAct;
import io.github.ythibos.edi.domain.board.Board;
import io.github.ythibos.edi.domain.decision.Decision;
import io.github.ythibos.edi.domain.event.DomainEvent.BranchDeliveredToCaptain;
import io.github.ythibos.edi.domain.event.DomainEvent.BranchDeliveryFailed;
import io.github.ythibos.edi.domain.event.DomainEvent.ChangeAppliedToCaptain;
import io.github.ythibos.edi.domain.event.DomainEvent.ChangeNotApplied;
import io.github.ythibos.edi.domain.event.DomainEvent.ScoutPromoted;
import io.github.ythibos.edi.domain.task.FinishedWork;
import io.github.ythibos.edi.domain.task.ReasonToRetire;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskStage;
import io.github.ythibos.edi.domain.task.TaskState;

@Service
public class RetireFinishedWork {

    private static final Logger LOG = LoggerFactory.getLogger(RetireFinishedWork.class);
    private static final Set<String> DELIVERIES_TO_THE_CAPTAIN = Set.of(BranchDeliveredToCaptain.class.getSimpleName(),
            BranchDeliveryFailed.class.getSimpleName(), ChangeAppliedToCaptain.class.getSimpleName(), ChangeNotApplied.class.getSimpleName());
    private static final Set<String> CONFIRMED_DELIVERIES = Set.of(BranchDeliveredToCaptain.class.getSimpleName(),
            ChangeAppliedToCaptain.class.getSimpleName());

    private final TaskStore tasks;
    private final DecisionStore decisions;
    private final BoardStore boards;
    private final EventLog events;
    private final WorkerContext context;
    private final CleanUpTask cleanUp;
    private final TransactionTemplate transaction;

    public RetireFinishedWork(TaskStore tasks, DecisionStore decisions, BoardStore boards, EventLog events, WorkerContext context, CleanUpTask cleanUp,
            TransactionTemplate transaction) {
        this.tasks = tasks;
        this.decisions = decisions;
        this.boards = boards;
        this.events = events;
        this.context = context;
        this.cleanUp = cleanUp;
        this.transaction = transaction;
    }

    public void retire() {
        deliveredTasks().forEach(this::retiredOnItsOwn);
    }

    private List<Task> deliveredTasks() {
        return transaction.execute(_ -> tasks.inState(TaskState.IN_FLIGHT)).stream()
                .filter(task -> task.stage() == TaskStage.DELIVERED && !task.isHeld())
                .toList();
    }

    private void retiredOnItsOwn(Task task) {
        try {
            reasonToRetire(task.id()).ifPresent(reason -> cleanUp.retireOnItsOwn(task.id(), reason));
        } catch (Refusal refused) {
            LOG.debug("{} stays as it is: {}", task.id(), refused.getMessage());
        } catch (ProgramFailure | UncheckedIOException failed) {
            LOG.warn("Could not retire {} on its own: {}", task.id(), failed.getMessage());
        }
    }

    private Optional<ReasonToRetire> reasonToRetire(TaskId task) {
        return transaction.execute(_ -> finishedWorkOf(context.of(task)).reasonToRetire());
    }

    private FinishedWork finishedWorkOf(Workplace workplace) {
        TaskId task = workplace.task().id();
        List<LoggedEvent> history = events.ofTask(task);
        List<Decision> raised = decisions.everyOneOfTask(task);
        return new FinishedWork(workplace.kind(), workplace.task().stage(), workplace.delivery(), Files.isRegularFile(workplace.report()),
                wasPromoted(history), promotionWasAuthorisedBy(raised), somethingIsOpenOn(task, raised), isDeliveryConfirmedBy(history));
    }

    private static boolean wasPromoted(List<LoggedEvent> history) {
        return history.stream().anyMatch(event -> event.isA(ScoutPromoted.class));
    }

    private static boolean promotionWasAuthorisedBy(List<Decision> raised) {
        return raised.stream().anyMatch(decision -> decision.authorises(CaptainWordAct.PROMOTE));
    }

    private boolean somethingIsOpenOn(TaskId task, List<Decision> raised) {
        return raised.stream().anyMatch(Decision::isOpen) || boards.listeningOf(task).stream().anyMatch(Board::waitsOnTheCaptain);
    }

    private static boolean isDeliveryConfirmedBy(List<LoggedEvent> history) {
        return history.stream().filter(event -> DELIVERIES_TO_THE_CAPTAIN.contains(event.type())).reduce((_, latest) -> latest)
                .filter(latest -> CONFIRMED_DELIVERIES.contains(latest.type())).isPresent();
    }
}
