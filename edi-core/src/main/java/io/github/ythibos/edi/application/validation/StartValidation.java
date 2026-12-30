package io.github.ythibos.edi.application.validation;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.git.Git;
import io.github.ythibos.edi.adapter.git.WorkersCopies;
import io.github.ythibos.edi.adapter.home.WorkersRoot;
import io.github.ythibos.edi.adapter.store.DeliveryStore;
import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.ValidationStore;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.worker.HandoverStages;
import io.github.ythibos.edi.application.worker.WorkerContext;
import io.github.ythibos.edi.application.worker.WorkerContext.Workplace;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.delivery.PipelineIntent;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.ValidationStarted;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.ChangeCause;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.validation.CommandEvidence;
import io.github.ythibos.edi.domain.validation.DroppedCommits;
import io.github.ythibos.edi.domain.validation.KeyedFinding;
import io.github.ythibos.edi.domain.validation.PipelineRun;
import io.github.ythibos.edi.domain.validation.ReviewHistory;
import io.github.ythibos.edi.domain.validation.ReviewPlan;
import io.github.ythibos.edi.domain.validation.StageName;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.validation.ValidationOutcome;
import io.github.ythibos.edi.domain.validation.ValidationRole;
import io.github.ythibos.edi.domain.validation.ValidationSetting;
import io.github.ythibos.edi.domain.validation.ValidationStage;

@Service
public class StartValidation {

    private static final Logger LOG = LoggerFactory.getLogger(StartValidation.class);

    private final WorkerContext context;
    private final DeliveryStore deliveries;
    private final ValidationStore validations;
    private final EventLog events;
    private final Git git;
    private final WorkersCopies copies;
    private final WorkersRoot workersRoot;
    private final ValidationQueue queue;
    private final ReviewScopes reviewScopes;
    private final FinishedStages finishedStages;
    private final TargetMoves targetMoves;
    private final HandoverStages handovers;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public StartValidation(WorkerContext context, DeliveryStore deliveries, ValidationStore validations, EventLog events, Git git,
            WorkersCopies copies, WorkersRoot workersRoot, 
            ValidationQueue queue, ReviewScopes reviewScopes, FinishedStages finishedStages, TargetMoves targetMoves, HandoverStages handovers,
            Clock clock, TransactionTemplate transaction) {
        this.context = context;
        this.deliveries = deliveries;
        this.validations = validations;
        this.events = events;
        this.git = git;
        this.copies = copies;
        this.workersRoot = workersRoot;
        this.queue = queue;
        this.reviewScopes = reviewScopes;
        this.finishedStages = finishedStages;
        this.targetMoves = targetMoves;
        this.handovers = handovers;
        this.clock = clock;
        this.transaction = transaction;
    }

    public Validation validateTheCopyOf(TaskId task, Actor actor) {
        Workplace workplace = transaction.execute(_ -> context.of(task));
        ValidationRole role = workplace.project().validation().roleOfEdisValidations().orElseThrow(() -> new Refusal(Rule.VALIDATED_BY_EDI,
                workplace.project().project().name() + " is validated by no-mistakes; I validate it once its registry entry sets validation: shadow"
                        + " or edi."));
        return validate(workplace, copies.headOf(workplace.copy()), role, actor);
    }

    public void shadow(Workplace workplace, PipelineRun run) {
        if (workplace.project().validation() != ValidationSetting.SHADOW || run.headCommit() == null) {
            return;
        }
        try {
            copies.headOf(workplace.copy());
            validate(workplace, run.headCommit(), ValidationRole.SHADOW, Actor.CORE);
        } catch (RuntimeException refused) {
            LOG.warn("No shadow validation of {} at {}: {}", workplace.task().id(), run.headCommit(), refused.getMessage());
        }
    }

    private Validation validate(Workplace workplace, String head, ValidationRole role, Actor actor) {
        List<Validation> earlier = transaction.execute(_ -> validations.of(workplace.task().id()));
        Optional<Validation> previous = earlier.isEmpty() ? Optional.empty() : Optional.of(earlier.getLast());
        if (previous.filter(latest -> latest.validates(head) && !startsAnotherRound(latest, role)).isPresent()) {
            return previous.get();
        }
        if (role == ValidationRole.RECORD) {
            requireEveryFixAnswered(ReviewHistory.of(earlier));
        }
        Path clone = workplace.project().projectClone();
        git.fetchOrigin(clone);
        previous.ifPresent(latest -> requireEveryCommitKept(clone, latest, head));
        BaseBranch target = transaction.execute(_ -> targetOf(workplace));
        Subject subject = new Subject(workplace, head, target, baseCommitOf(clone, head, target), role);
        Validation validated = role == ValidationRole.RECORD ? ofRecord(subject, clone, ReviewHistory.of(earlier), actor)
                : started(subject, ReviewPlan.FIRST_ROUND, actor);
        previous.filter(Validation::isRunning).ifPresent(superseded -> queue.verify(superseded.id()));
        return validated;
    }

    private static boolean startsAnotherRound(Validation latest, ValidationRole role) {
        return role == ValidationRole.RECORD && latest.isOfRecord() && latest.settledShortOfAPass();
    }

    private static void requireEveryFixAnswered(ReviewHistory history) {
        List<KeyedFinding> unanswered = history.ofRecord().isEmpty() ? List.of() : history.ofRecord().getLast().findingsAwaitingTheirFix();
        if (!unanswered.isEmpty()) {
            throw new Refusal(Rule.VALIDATION_ANSWER, "Answer every fix finding before validating again: "
                    + unanswered.stream().map(keyed -> keyed.key().text()).collect(Collectors.joining(", "))
                    + " awaits its answer, with edi validation answer and --fixed once a commit on top fixes it, or --dismiss with --why.");
        }
    }

    private void requireEveryCommitKept(Path clone, Validation previous, String head) {
        DroppedCommits dropped = new DroppedCommits(previous, head, git.commitsOnlyIn(clone, previous.head(), head));
        if (dropped.isAny()) {
            throw new Refusal(Rule.VALIDATION_LINEAGE, dropped.reason());
        }
    }

    private BaseBranch targetOf(Workplace workplace) {
        return deliveries.of(workplace.task().id()).map(request -> request.target(workplace.base())).orElse(workplace.base());
    }

    private String baseCommitOf(Path clone, String head, BaseBranch target) {
        String targetRef = "origin/" + target;
        return git.commonAncestor(clone, head, targetRef).orElseThrow(() -> new Refusal(Rule.VALIDATION_LINEAGE,
                head + " shares no history with " + targetRef + ", the branch its request targets, so it cannot be validated against it."));
    }

    private Validation ofRecord(Subject subject, Path clone, ReviewHistory history, Actor actor) {
        String targetRef = "origin/" + subject.target();
        String targetCommit = git.commitAt(clone, targetRef).orElseThrow(() -> new Refusal(Rule.VALIDATION_LINEAGE,
                targetRef + ", the branch the request targets, is not on the origin, so " + subject.head() + " cannot be validated against it."));
        if (!git.isAncestor(clone, targetCommit, subject.head())) {
            return behindTheTarget(subject, targetRef, targetCommit, actor);
        }
        return started(subject, reviewScopes.planFor(clone, history, subject.head(), subject.target()), actor);
    }

    private Validation behindTheTarget(Subject subject, String targetRef, String targetCommit, Actor actor) {
        Validation failed = transaction.execute(_ -> {
            Validation begun = begun(subject, ReviewPlan.FIRST_ROUND, actor);
            return finishedStages.recorded(begun.startingItsStage(ValidationStage.behindTheTarget(targetRef, targetCommit)), StageName.BASE_SYNC);
        });
        targetMoves.steerTheWorkerOf(subject.workplace(), subject.target(), targetCommit, actor);
        return failed;
    }

    private Validation started(Subject subject, ReviewPlan plan, Actor actor) {
        Validation started = transaction.execute(_ -> recorded(subject, plan, actor));
        queue.verify(started.id());
        return started;
    }

    private Validation recorded(Subject subject, ReviewPlan plan, Actor actor) {
        Validation begun = begun(subject, plan, actor);
        if (subject.role() == ValidationRole.RECORD) {
            begun = begun.startingItsStage(ValidationStage.syncedWithTheTarget());
        }
        Validation started = begun.startingItsStage(plan.reviewStage())
                .startingItsStage(ValidationStage.verifying(plannedEvidence(subject.workplace(), begun),
                        subject.workplace().project().endToEnd()));
        validations.save(started);
        return plan.keepsTheApproval() ? finishedStages.recorded(started, StageName.REVIEW) : started;
    }

    private Validation begun(Subject subject, ReviewPlan plan, Actor actor) {
        Instant now = clock.now();
        TaskId task = subject.workplace().task().id();
        validations.latestOf(task).filter(Validation::isRunning).map(Validation::superseded).ifPresent(validations::save);
        Validation begun = new Validation(validations.nextId(), task, subject.head(), subject.target(), subject.baseCommit(),
                intentOf(subject.workplace()), subject.role(), subject.workplace().followsARequest(), plan.round(), plan.scope(), List.of(), ValidationOutcome.RUNNING, now);
        validations.save(begun);
        events.record(new ValidationStarted(begun), actor, now);
        if (begun.isOfRecord()) {
            handovers.changed(task, ChangeCause.HEAD_VALIDATED_AGAIN, actor, now);
        }
        return begun;
    }

    private static PipelineIntent intentOf(Workplace workplace) {
        try {
            return new PipelineIntent(Files.readString(workplace.intent()));
        } catch (NoSuchFileException absent) {
            throw new Refusal(Rule.TASK_DISPATCHED, workplace.task().id() + " has no " + workplace.intent()
                    + ", so nothing says what its validation is judged against.");
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }

    private List<CommandEvidence> plannedEvidence(Workplace workplace, Validation validation) {
        Path logs = workersRoot.validationDirectory(validation.task(), validation.id());
        return workplace.project().verifyPlan().commands(validation).stream()
                .map(command -> CommandEvidence.planned(command, logs.resolve(command.check().logFile()).toString()))
                .toList();
    }

    private record Subject(Workplace workplace, String head, BaseBranch target, String baseCommit, ValidationRole role) {
    }
}
