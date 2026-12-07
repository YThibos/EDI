package io.github.ythibos.edi.application.validation;

import java.nio.file.Path;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.git.Git;
import io.github.ythibos.edi.adapter.store.DeliveryStore;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.adapter.store.ValidationStore;
import io.github.ythibos.edi.application.delivery.FollowMerges;
import io.github.ythibos.edi.application.delivery.Forges;
import io.github.ythibos.edi.application.worker.SteerWorker;
import io.github.ythibos.edi.application.worker.WorkerContext;
import io.github.ythibos.edi.application.worker.WorkerContext.Workplace;
import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.delivery.RegisteredForge;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.validation.ChecksVerdict;
import io.github.ythibos.edi.domain.validation.Finding;
import io.github.ythibos.edi.domain.validation.StageName;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.validation.ValidationId;
import io.github.ythibos.edi.domain.validation.ValidationStage;

@Service
public class ChecksStage {

    private static final Logger LOG = LoggerFactory.getLogger(ChecksStage.class);

    private final ValidationStore validations;
    private final DeliveryStore deliveries;
    private final TaskStore tasks;
    private final WorkerContext context;
    private final Forges forges;
    private final FollowMerges merges;
    private final Git git;
    private final FinishedStages finishedStages;
    private final SteerWorker steering;
    private final TargetMoves targetMoves;
    private final ValidationToTheWorker toTheWorker;
    private final TransactionTemplate transaction;

    public ChecksStage(ValidationStore validations, DeliveryStore deliveries, TaskStore tasks, WorkerContext context, Forges forges, FollowMerges merges,
            Git git, FinishedStages finishedStages, SteerWorker steering, TargetMoves targetMoves, ValidationToTheWorker toTheWorker,
            TransactionTemplate transaction) {
        this.validations = validations;
        this.deliveries = deliveries;
        this.tasks = tasks;
        this.context = context;
        this.forges = forges;
        this.merges = merges;
        this.git = git;
        this.finishedStages = finishedStages;
        this.steering = steering;
        this.targetMoves = targetMoves;
        this.toTheWorker = toTheWorker;
        this.transaction = transaction;
    }

    public void readThePublishedRequests() {
        transaction.execute(_ -> validations.readingTheirChecks()).forEach(this::readOrLogWhyNot);
    }

    private void readOrLogWhyNot(ValidationId id) {
        try {
            read(id);
        } catch (RuntimeException failed) {
            LOG.warn("Could not read the checks of validation {}: {}", id.value(), failed.getMessage());
        }
    }

    private void read(ValidationId id) {
        Validation validation = transaction.execute(_ -> validations.get(id));
        if (!validation.isReadingItsChecks()) {
            return;
        }
        Task task = transaction.execute(_ -> tasks.get(validation.task()));
        if (task.isClosed()) {
            finished(validation, validation.checks().couldNotRun(noLongerInFlight(task)));
        } else {
            readTheStoredRequest(validation);
        }
    }

    private static String noLongerInFlight(Task task) {
        return task.id() + " is " + task.stage().word() + ", so the checks of its request are no longer read";
    }

    private void readTheStoredRequest(Validation validation) {
        Workplace workplace = transaction.execute(_ -> context.of(validation.task()));
        transaction.execute(_ -> deliveries.of(validation.task())).ifPresent(request -> judged(workplace, validation, request));
    }

    private void judged(Workplace workplace, Validation validation, Delivery request) {
        switch (ChecksVerdict.on(request, validation.head(), workplace.project().ciRuns())) {
            case READY_FOR_REVIEW -> markedReady(workplace, validation, request);
            case FAILING -> sentBackWithItsFailingChecks(validation, request);
            case CONFLICTING -> sentBackWithItsConflict(workplace, validation, request);
            case NO_LONGER_OPEN -> finished(validation, validation.checks().couldNotRun(noLongerOpen(request)));
            case AWAITED -> LOG.debug("The checks of {} at {} are not settled yet.", request.address(), validation.head());
        }
    }

    private void markedReady(Workplace workplace, Validation validation, Delivery request) {
        if (validation.isOfRecord() && request.draft()) {
            RegisteredForge forge = workplace.project().requireForge();
            forges.serving(forge).markReady(forge, request.address());
        }
        finished(validation, validation.checks().readyForReview());
        if (validation.isOfRecord()) {
            merges.followTheRequestOf(validation.task());
            toTheWorker.tellAfter(transaction.execute(_ -> validations.get(validation.id())), StageName.CHECKS);
        }
    }

    private void sentBackWithItsFailingChecks(Validation validation, Delivery request) {
        finished(validation, validation.checks().failedOnTheRequest(Finding.ofFailingChecks(request.address(), validation.head())));
        if (validation.isOfRecord()) {
            toldItsChecksFail(validation, request);
        }
    }

    private void toldItsChecksFail(Validation validation, Delivery request) {
        try {
            transaction.execute(_ -> steering.checksFailOn(validation.task(), request.address(), validation.head(), Actor.CORE))
                    .ifPresent(steering::announced);
        } catch (RuntimeException unsteered) {
            LOG.warn("The worker of {} could not be told that the checks of {} fail: {}", validation.task(), request.address(), unsteered.getMessage());
        }
    }

    private void sentBackWithItsConflict(Workplace workplace, Validation validation, Delivery request) {
        String targetRef = "origin/" + validation.target();
        movedTargetOf(workplace.project().projectClone(), targetRef, validation.head()).ifPresentOrElse(
                targetCommit -> sentBackBehindTheTarget(workplace, validation, request, targetRef, targetCommit),
                () -> LOG.debug("{} shows a conflict with {}, which {} already holds or the origin lacks; the next reading settles it.",
                        request.address(), targetRef, validation.head()));
    }

    private Optional<String> movedTargetOf(Path clone, String targetRef, String head) {
        git.fetchOrigin(clone);
        return git.commitAt(clone, targetRef).filter(tip -> !git.isAncestor(clone, tip, head));
    }

    private void sentBackBehindTheTarget(Workplace workplace, Validation validation, Delivery request, String targetRef, String targetCommit) {
        finished(validation, validation.checks().failedOnTheRequest(Finding.ofAConflictWithTheTarget(request.address(), targetRef, targetCommit)));
        if (validation.isOfRecord()) {
            targetMoves.steerTheWorkerOf(workplace, validation.target(), targetCommit, Actor.CORE);
        }
    }

    private static String noLongerOpen(Delivery request) {
        return request.address() + " is " + request.state().word() + ", so its checks are no longer read";
    }

    private void finished(Validation read, ValidationStage checks) {
        transaction.executeWithoutResult(_ -> {
            Validation validation = validations.get(read.id());
            if (validation.isReadingItsChecks()) {
                finishedStages.recorded(validation.withStage(checks), StageName.CHECKS);
            }
        });
    }
}
