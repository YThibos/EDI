package io.github.ythibos.edi.application.validation;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.adapter.git.Git;
import io.github.ythibos.edi.adapter.store.DeliveryStore;
import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.ValidationStore;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.worker.WorkerContext;
import io.github.ythibos.edi.application.worker.WorkerContext.Workplace;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.delivery.PipelineIntent;
import io.github.ythibos.edi.domain.delivery.PipelineRun;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.ValidationStarted;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.validation.CommandEvidence;
import io.github.ythibos.edi.domain.validation.DroppedCommits;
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
    private final EdiHome home;
    private final ValidationQueue queue;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public StartValidation(WorkerContext context, DeliveryStore deliveries, ValidationStore validations, EventLog events, Git git, EdiHome home,
            ValidationQueue queue, Clock clock, TransactionTemplate transaction) {
        this.context = context;
        this.deliveries = deliveries;
        this.validations = validations;
        this.events = events;
        this.git = git;
        this.home = home;
        this.queue = queue;
        this.clock = clock;
        this.transaction = transaction;
    }

    public Validation validateTheCopyOf(TaskId task, Actor actor) {
        Workplace workplace = transaction.execute(_ -> context.of(task));
        ValidationRole role = workplace.project().validation().roleOfEdisValidations().orElseThrow(() -> new Refusal(Rule.VALIDATED_BY_EDI,
                workplace.project().project().name() + " is validated by no-mistakes; I validate it once its registry entry sets validation: shadow"
                        + " or edi."));
        return validate(workplace, git.head(workplace.worktree()), role, actor);
    }

    public void shadow(Workplace workplace, PipelineRun run) {
        if (workplace.project().validation() != ValidationSetting.SHADOW || run.headCommit() == null) {
            return;
        }
        try {
            validate(workplace, run.headCommit(), ValidationRole.SHADOW, Actor.CORE);
        } catch (RuntimeException refused) {
            LOG.warn("No shadow validation of {} at {}: {}", workplace.task().id(), run.headCommit(), refused.getMessage());
        }
    }

    private Validation validate(Workplace workplace, String head, ValidationRole role, Actor actor) {
        Optional<Validation> previous = transaction.execute(_ -> validations.latestOf(workplace.task().id()));
        if (previous.filter(latest -> latest.validates(head)).isPresent()) {
            return previous.get();
        }
        Path clone = workplace.project().projectClone();
        git.fetchOrigin(clone);
        previous.ifPresent(latest -> requireEveryCommitKept(clone, latest, head));
        BaseBranch target = transaction.execute(_ -> targetOf(workplace));
        Subject subject = new Subject(workplace, head, target, baseCommitOf(clone, head, target), role);
        Validation started = transaction.execute(_ -> recorded(subject, actor));
        previous.filter(Validation::isRunning).ifPresent(superseded -> queue.verify(superseded.id()));
        queue.verify(started.id());
        return started;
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

    private Validation recorded(Subject subject, Actor actor) {
        Instant now = clock.now();
        TaskId task = subject.workplace().task().id();
        validations.latestOf(task).filter(Validation::isRunning).map(Validation::superseded).ifPresent(validations::save);
        Validation begun = new Validation(validations.nextId(), task, subject.head(), subject.target(), subject.baseCommit(),
                intentOf(subject.workplace()), subject.role(), List.of(), ValidationOutcome.RUNNING, now);
        Validation started = begun.startingItsStage(ValidationStage.reviewing())
                .startingItsStage(ValidationStage.verifying(plannedEvidence(subject.workplace(), begun)));
        validations.save(started);
        events.record(new ValidationStarted(started), actor, now);
        return started;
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
        Path logs = home.validationDirectory(validation.task(), validation.id());
        return workplace.project().verifyPlan().commands(validation).stream()
                .map(command -> CommandEvidence.planned(command, logs.resolve(command.check().logFile()).toString()))
                .toList();
    }

    private record Subject(Workplace workplace, String head, BaseBranch target, String baseCommit, ValidationRole role) {
    }
}
