package io.github.ythibos.edi.application.worker;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.build.ProjectBuild;
import io.github.ythibos.edi.adapter.git.Git;
import io.github.ythibos.edi.adapter.git.WorkersCopies;
import io.github.ythibos.edi.adapter.git.WorkersCopy;
import io.github.ythibos.edi.adapter.store.DispatchStore;
import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.RuleFirings;
import io.github.ythibos.edi.adapter.store.WorkerStore;
import io.github.ythibos.edi.application.delivery.DeliverAcceptedWork;
import io.github.ythibos.edi.application.delivery.DoneClaims;
import io.github.ythibos.edi.application.delivery.DoneClaims.ClaimedDone;
import io.github.ythibos.edi.application.dispatch.LaunchWorker;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.port.WorkerRuntime;
import io.github.ythibos.edi.application.worker.WorkerContext.Workplace;
import io.github.ythibos.edi.domain.dispatch.Deferral;
import io.github.ythibos.edi.domain.dispatch.Dispatch;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.MechanicalChangeAccepted;
import io.github.ythibos.edi.domain.event.DomainEvent.MechanicalChangeRefused;
import io.github.ythibos.edi.domain.mechanical.ExpectedChange;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.rule.RuleFired;
import io.github.ythibos.edi.domain.task.StageTrigger.DoneReported;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.domain.worker.WorkerId;

@Service
public class CheckMechanicalChange {

    private static final Logger LOG = LoggerFactory.getLogger(CheckMechanicalChange.class);
    private static final String VERIFY_LOG = "mechanical-verify.log";

    private final WorkerStore workers;
    private final DispatchStore dispatches;
    private final WorkerContext context;
    private final Git git;
    private final WorkersCopies copies;
    private final ProjectBuild build;
    private final WorkerRuntime runtime;
    private final LaunchWorker launcher;
    private final DeliverAcceptedWork acceptedWork;
    private final DoneClaims claims;
    private final EventLog events;
    private final HandoverStages handovers;
    private final RuleFirings firings;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public CheckMechanicalChange(WorkerStore workers, DispatchStore dispatches, WorkerContext context, Git git, WorkersCopies copies,
            ProjectBuild build, WorkerRuntime runtime, LaunchWorker launcher, DeliverAcceptedWork acceptedWork, DoneClaims claims, EventLog events, HandoverStages handovers, RuleFirings firings,
            Clock clock, TransactionTemplate transaction) {
        this.workers = workers;
        this.dispatches = dispatches;
        this.context = context;
        this.git = git;
        this.copies = copies;
        this.build = build;
        this.runtime = runtime;
        this.launcher = launcher;
        this.acceptedWork = acceptedWork;
        this.claims = claims;
        this.events = events;
        this.handovers = handovers;
        this.firings = firings;
        this.clock = clock;
        this.transaction = transaction;
    }

    public List<WorkerId> awaitingTheirCheck() {
        return transaction.execute(_ -> workers.serving().stream().filter(Worker::awaitsItsDoneCheck).map(Worker::id).toList());
    }

    public void check(WorkerId id) {
        Workplace workplace = transaction.execute(_ -> context.of(id.task()));
        ClaimedDone claimed = claims.claimsOf(id);
        Optional<String> refusal = refusalOf(workplace, claimed.done());
        if (refusal.isEmpty()) {
            accept(id, claimed);
            acceptedWork.deliver(id.task(), claimed.request());
        } else {
            refuse(id, refusal.get());
            handToAnImplementationWorker(id, workplace, refusal.get());
        }
    }

    private Optional<String> refusalOf(Workplace workplace, DoneReported done) {
        return refusalOfTheDiff(workplace).or(() -> refusalOfTheClaims(workplace, done)).or(() -> refusalOfTheBuild(workplace));
    }

    private Optional<String> refusalOfTheDiff(Workplace workplace) {
        ExpectedChange expected = workplace.dispatch().expectedChange();
        Set<String> changed = filesChangedIn(workplace);
        List<String> beyond = expected.filesBeyond(changed);
        if (!beyond.isEmpty()) {
            return Optional.of("the change touches " + beyond + ", which the brief did not name");
        }
        if (expected.isAbsentFrom(changed)) {
            return Optional.of("the change touches none of " + expected.files() + ", the files the brief named");
        }
        return Optional.empty();
    }

    private Set<String> filesChangedIn(Workplace workplace) {
        WorkersCopy copy = workplace.copy();
        String head = copies.headOf(copy);
        Set<String> changed = new TreeSet<>(git.filesChangedSince(copy.projectClone(), workplace.baseRef(), head));
        changed.addAll(copies.uncommittedWorkIn(copy, head).everyPath());
        return changed;
    }

    private static Optional<String> refusalOfTheClaims(Workplace workplace, DoneReported done) {
        List<String> gaps = workplace.task().transitions().deliveryGapsOf(done);
        return gaps.isEmpty() ? Optional.empty() : Optional.of("its done's claims do not hold: " + String.join("; ", gaps));
    }

    private Optional<String> refusalOfTheBuild(Workplace workplace) {
        Path log = workplace.taskDirectory().resolve(VERIFY_LOG);
        if (!build.verifies(workplace.worktree(), workplace.project().verify(), log)) {
            return Optional.of("the verify command failed; its output is in " + log);
        }
        return Optional.empty();
    }

    private void accept(WorkerId id, ClaimedDone claimed) {
        transaction.executeWithoutResult(_ -> {
            Instant now = clock.now();
            workers.update(WorkerLookup.serving(workers, id).doneChecked(true));
            events.record(new MechanicalChangeAccepted(id.task(), id), Actor.CORE, now);
            handovers.delivered(id, claimed, Actor.CORE, now);
        });
    }

    private void refuse(WorkerId id, String because) {
        Worker refused = transaction.execute(_ -> {
            Instant now = clock.now();
            Worker checked = WorkerLookup.serving(workers, id).doneChecked(false);
            workers.update(checked);
            events.record(new MechanicalChangeRefused(id.task(), id, because), Actor.CORE, now);
            firings.record(RuleFired.refused(Rule.CHANGE_MATCHES_ITS_BRIEF, Actor.worker(id), id.task(), because), now);
            return checked;
        });
        runtime.close(refused.window());
    }

    private void handToAnImplementationWorker(WorkerId id, Workplace workplace, String because) {
        Dispatch handedOver = workplace.dispatch().asImplementationBecause(because);
        String launchReason = "the mechanical change of " + id + " was refused: " + because;
        try {
            launcher.launch(handedOver, launchReason, Actor.CORE);
        } catch (RuntimeException failed) {
            LOG.warn("The implementation worker that takes over from {} could not start, so its launch is deferred: {}", id, failed.getMessage());
            Deferral untilTheNextRound = new Deferral(clock.now(), launchReason + "; its first launch failed: " + failed.getMessage());
            transaction.executeWithoutResult(_ -> dispatches.save(handedOver.deferred(untilTheNextRound)));
        }
    }
}
