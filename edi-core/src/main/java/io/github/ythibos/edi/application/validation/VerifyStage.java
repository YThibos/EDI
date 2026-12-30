package io.github.ythibos.edi.application.validation;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Optional;
import java.util.OptionalInt;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.build.ProjectBuild;
import io.github.ythibos.edi.adapter.store.ValidationStore;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.publish.PublishCheck;
import io.github.ythibos.edi.domain.publish.PublishVerdict;
import io.github.ythibos.edi.domain.publish.RevisionRange;
import io.github.ythibos.edi.domain.validation.CommandEvidence;
import io.github.ythibos.edi.domain.validation.StageName;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.validation.ValidationId;

@Service
public class VerifyStage {

    private static final int PASSED = 0;
    private static final int REFUSED = 1;

    private final ValidationStore validations;
    private final PinnedWorktrees worktrees;
    private final ProjectBuild build;
    private final PublishCheck publishCheck;
    private final FinishedStages finishedStages;
    private final ValidationToTheWorker toTheWorker;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public VerifyStage(ValidationStore validations, PinnedWorktrees worktrees, ProjectBuild build, PublishCheck publishCheck,
            FinishedStages finishedStages, ValidationToTheWorker toTheWorker, Clock clock, TransactionTemplate transaction) {
        this.validations = validations;
        this.worktrees = worktrees;
        this.build = build;
        this.publishCheck = publishCheck;
        this.finishedStages = finishedStages;
        this.toTheWorker = toTheWorker;
        this.clock = clock;
        this.transaction = transaction;
    }

    public void verify(ValidationId id) {
        Validation validation = read(id);
        if (isVerifying(validation)) {
            runEachCommand(validation, worktrees.cloneOf(validation), worktrees.pinnedAtTheHeadOf(validation));
        }
        if (!theCoreStops()) {
            Optional<Validation> verified = transaction.execute(_ -> finish(validations.get(id)));
            worktrees.discardOnceNoLongerRead(id);
            verified.ifPresent(finished -> toTheWorker.tellAfter(finished, StageName.VERIFY));
        }
    }

    public void couldNotRun(ValidationId id, String why) {
        transaction.executeWithoutResult(_ -> {
            Validation validation = validations.get(id);
            if (isVerifying(validation)) {
                finishedStages.recorded(validation.withStage(validation.verify().couldNotRun(why)), StageName.VERIFY);
            }
        });
        worktrees.discardOnceNoLongerRead(id);
    }

    private Validation read(ValidationId id) {
        return transaction.execute(_ -> validations.get(id));
    }

    private static boolean isVerifying(Validation validation) {
        return validation.isRunning() && validation.verify().isRunning() && !validation.verify().awaitsItsEndToEndSession();
    }

    private void runEachCommand(Validation validation, Path clone, Path worktree) {
        validation.verify().commandsToRun().forEach(command -> runWhileCurrent(validation.id(), command, clone, worktree));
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

    private static boolean theCoreStops() {
        return Thread.currentThread().isInterrupted();
    }

    private Optional<Validation> finish(Validation validation) {
        if (!isVerifying(validation)) {
            return Optional.empty();
        }
        return Optional.of(finishedStages.recorded(validation.withStage(validation.verify().finished()), StageName.VERIFY));
    }
}
