package io.github.ythibos.edi.application.validation;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.OptionalInt;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.adapter.build.ProjectBuild;
import io.github.ythibos.edi.adapter.git.Git;
import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.ValidationStore;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.publish.PublishCheck;
import io.github.ythibos.edi.application.worker.WorkerContext;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.FindingsRaised;
import io.github.ythibos.edi.domain.event.DomainEvent.StageFinished;
import io.github.ythibos.edi.domain.event.DomainEvent.ValidationFailed;
import io.github.ythibos.edi.domain.event.DomainEvent.ValidationPassed;
import io.github.ythibos.edi.domain.publish.PublishVerdict;
import io.github.ythibos.edi.domain.publish.RevisionRange;
import io.github.ythibos.edi.domain.validation.CommandEvidence;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.validation.ValidationId;
import io.github.ythibos.edi.domain.validation.ValidationStage;

@Service
public class VerifyStage {

    private static final int PASSED = 0;
    private static final int REFUSED = 1;

    private final ValidationStore validations;
    private final WorkerContext context;
    private final ProjectBuild build;
    private final PublishCheck publishCheck;
    private final Git git;
    private final EdiHome home;
    private final EventLog events;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public VerifyStage(ValidationStore validations, WorkerContext context, ProjectBuild build, PublishCheck publishCheck, Git git, EdiHome home,
            EventLog events, Clock clock, TransactionTemplate transaction) {
        this.validations = validations;
        this.context = context;
        this.build = build;
        this.publishCheck = publishCheck;
        this.git = git;
        this.home = home;
        this.events = events;
        this.clock = clock;
        this.transaction = transaction;
    }

    public void verify(ValidationId id) {
        Validation validation = read(id);
        Path clone = cloneOf(validation);
        try {
            runWhileRunning(validation, clone);
        } finally {
            discardUnlessTheCoreStops(clone, id);
        }
        finishUnlessTheCoreStops(id);
    }

    public void couldNotRun(ValidationId id, String why) {
        transaction.executeWithoutResult(_ -> {
            Validation validation = validations.get(id);
            if (validation.isRunning()) {
                concluded(validation.withStage(validation.verify().couldNotRun(why)).concluded());
            }
        });
    }

    private Validation read(ValidationId id) {
        return transaction.execute(_ -> validations.get(id));
    }

    private Path cloneOf(Validation validation) {
        return transaction.execute(_ -> context.of(validation.task())).project().projectClone();
    }

    private void runWhileRunning(Validation validation, Path clone) {
        if (validation.isRunning()) {
            Path worktree = pinnedAt(clone, validation);
            validation.verify().commandsToRun().forEach(command -> runWhileCurrent(validation.id(), command, clone, worktree));
        }
    }

    private Path pinnedAt(Path clone, Validation validation) {
        Path worktree = home.pinnedWorktreeOf(validation.id());
        if (!Files.isDirectory(worktree)) {
            git.addWorktreePinnedAt(clone, worktree, validation.head());
        }
        return worktree;
    }

    private void runWhileCurrent(ValidationId id, CommandEvidence planned, Path clone, Path worktree) {
        Validation current = read(id);
        if (current.isRunning()) {
            CommandEvidence started = recorded(id, planned.startedAt(clock.now()));
            exitOf(current, started, clone, worktree).ifPresent(exit -> recorded(id, started.exitedWith(exit, clock.now())));
        }
    }

    private CommandEvidence recorded(ValidationId id, CommandEvidence evidence) {
        transaction.executeWithoutResult(_ -> {
            Validation validation = validations.get(id);
            validations.save(validation.withStage(validation.verify().withEvidence(evidence)));
        });
        return evidence;
    }

    private OptionalInt exitOf(Validation validation, CommandEvidence command, Path clone, Path worktree) {
        Path log = Path.of(command.log());
        try {
            return OptionalInt.of(switch (command.command().check()) {
                case PUBLISH_CHECK -> publishCheckExit(validation, clone, log);
                case QUICK_CHECKS, VERIFY, NATIVE_BUILD -> build.exitOf(worktree, command.command().commandLine(), log);
            });
        } catch (RuntimeException unfinished) {
            if (Thread.currentThread().isInterrupted()) {
                throw unfinished;
            }
            written(log, unfinished.getMessage() + "\n");
            return OptionalInt.empty();
        }
    }

    private int publishCheckExit(Validation validation, Path clone, Path log) {
        RevisionRange outgoing = new RevisionRange(validation.outgoing());
        PublishVerdict verdict = publishCheck.check(clone, outgoing);
        written(log, verdict.report(outgoing));
        return verdict.allowsPush() ? PASSED : REFUSED;
    }

    private static void written(Path log, String text) {
        try {
            Files.createDirectories(log.getParent());
            Files.writeString(log, text, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException unwritable) {
            throw new UncheckedIOException(unwritable);
        }
    }

    private void discardUnlessTheCoreStops(Path clone, ValidationId id) {
        Path worktree = home.pinnedWorktreeOf(id);
        if (!theCoreStops() && Files.isDirectory(worktree)) {
            git.discardWorktree(clone, worktree);
        }
    }

    private static boolean theCoreStops() {
        return Thread.currentThread().isInterrupted();
    }

    private void finishUnlessTheCoreStops(ValidationId id) {
        if (!theCoreStops()) {
            transaction.executeWithoutResult(_ -> finish(validations.get(id)));
        }
    }

    private void finish(Validation validation) {
        if (validation.isRunning()) {
            concluded(validation.withStage(validation.verify().finished()).concluded());
        }
    }

    private void concluded(Validation validation) {
        Instant now = clock.now();
        ValidationStage verify = validation.verify();
        validations.save(validation);
        events.record(new StageFinished(validation, verify), Actor.CORE, now);
        if (!verify.findings().isEmpty()) {
            events.record(new FindingsRaised(validation, verify), Actor.CORE, now);
        }
        events.record(validation.passed() ? new ValidationPassed(validation) : new ValidationFailed(validation), Actor.CORE, now);
    }
}
