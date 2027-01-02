package io.github.ythibos.edi.application.validation;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.git.Git;
import io.github.ythibos.edi.adapter.registry.ProjectEntry;
import io.github.ythibos.edi.adapter.store.DeliveryStore;
import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.adapter.store.ValidationStore;
import io.github.ythibos.edi.application.delivery.FollowMerges;
import io.github.ythibos.edi.application.delivery.Forges;
import io.github.ythibos.edi.application.delivery.ProjectOrigins;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.worker.SteerWorker;
import io.github.ythibos.edi.application.worker.SteerWorker.StoredSteer;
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
    private final ProjectOrigins origins;
    private final FinishedStages finishedStages;
    private final SteerWorker steering;
    private final TargetMoves targetMoves;
    private final ValidationToTheWorker toTheWorker;
    private final EventLog events;
    private final Duration longestWait;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public ChecksStage(ValidationStore validations, DeliveryStore deliveries, TaskStore tasks, WorkerContext context, Forges forges, FollowMerges merges,
            Git git, ProjectOrigins origins, FinishedStages finishedStages, SteerWorker steering, TargetMoves targetMoves, ValidationToTheWorker toTheWorker,
            EventLog events, @Value("${edi.validation.longest-wait-for-checks:PT2H}") Duration longestWait, Clock clock, TransactionTemplate transaction) {
        this.validations = validations;
        this.deliveries = deliveries;
        this.tasks = tasks;
        this.context = context;
        this.forges = forges;
        this.merges = merges;
        this.git = git;
        this.origins = origins;
        this.finishedStages = finishedStages;
        this.steering = steering;
        this.targetMoves = targetMoves;
        this.toTheWorker = toTheWorker;
        this.events = events;
        this.longestWait = longestWait;
        this.clock = clock;
        this.transaction = transaction;
    }

    public void readThePublishedRequests() {
        transaction.execute(_ -> validations.readingTheirChecks()).forEach(this::readOrLogWhyNot);
    }

    private void readOrLogWhyNot(ValidationId id) {
        try {
            readUntilItsLongestWait(id);
        } catch (RuntimeException failed) {
            LOG.warn("Could not settle the checks of validation {}: {}", id.value(), failed.getMessage());
        }
    }

    private void readUntilItsLongestWait(ValidationId id) {
        Validation validation = transaction.execute(_ -> validations.get(id));
        if (validation.isReadingItsChecks()) {
            whatItStillAwaits(validation).filter(_ -> waitedTooLong(validation)).ifPresent(awaited -> sentBackAfterItsWait(id, awaited));
        }
    }

    private Optional<String> whatItStillAwaits(Validation validation) {
        try {
            return read(validation);
        } catch (RuntimeException failed) {
            LOG.warn("Could not read the checks of validation {}: {}", validation.id().value(), failed.getMessage());
            return Optional.of("a reading that does not fail, as the last one did: " + failed.getMessage());
        }
    }

    private Optional<String> read(Validation validation) {
        Task task = transaction.execute(_ -> tasks.get(validation.task()));
        if (task.isClosed()) {
            finished(validation, validation.checks().couldNotRun(noLongerInFlight(task)));
            return Optional.empty();
        }
        return readTheStoredRequest(validation);
    }

    private static String noLongerInFlight(Task task) {
        return task.id() + " is " + task.stage().word() + ", so the checks of its request are no longer read";
    }

    private Optional<String> readTheStoredRequest(Validation validation) {
        Workplace workplace = transaction.execute(_ -> context.of(validation.task()));
        return transaction.execute(_ -> deliveries.of(validation.task()))
                .map(request -> judged(workplace, validation, request))
                .orElse(Optional.of("a recorded merge request of " + validation.task()));
    }

    private Optional<String> judged(Workplace workplace, Validation validation, Delivery request) {
        return switch (ChecksVerdict.on(request, validation.head(), workplace.project().checksRule())) {
            case HEAD_AWAITED -> Optional.of(request.address() + " to show the published head " + validation.head());
            case CHECKS_AWAITED -> Optional.of("the checks of " + request.address() + " at " + validation.head() + " to finish");
            case MERGEABILITY_AWAITED -> Optional.of("the forge to say whether " + request.address() + " merges cleanly");
            case CONFLICTING -> sentBackWithItsConflict(workplace, validation, request);
            case READY_FOR_REVIEW -> settled(() -> readyForReview(workplace, validation, request));
            case FAILING -> settled(() -> sentBackWithItsFailingChecks(validation, request));
            case SKIPPED -> settled(() -> sentBack(validation, Finding.ofASkippedPipeline(request.address(), validation.head())));
            case WITHOUT_ITS_RELEASE_LABEL -> settled(() -> sentBack(validation, missingLabelOf(workplace, request)));
            case NO_LONGER_OPEN -> settled(() -> finished(validation, validation.checks().couldNotRun(noLongerOpen(request))));
        };
    }

    private Optional<String> sentBackWithItsConflict(Workplace workplace, Validation validation, Delivery request) {
        String targetRef = "origin/" + validation.target();
        Optional<String> moved = movedTargetOf(workplace.project(), targetRef, validation.head());
        moved.ifPresent(targetCommit -> sentBackBehindTheTarget(workplace, validation, request, targetRef, targetCommit));
        return moved.isPresent() ? Optional.empty()
                : Optional.of(request.address() + " to settle its conflict with " + targetRef + ", which " + validation.head() + " already holds or the origin lacks");
    }

    private Optional<String> movedTargetOf(ProjectEntry project, String targetRef, String head) {
        origins.fetch(project);
        Path clone = project.projectClone();
        return git.commitAt(clone, targetRef).filter(tip -> !git.isAncestor(clone, tip, head));
    }

    private void sentBackBehindTheTarget(Workplace workplace, Validation validation, Delivery request, String targetRef, String targetCommit) {
        finished(validation, validation.checks().failedOnTheRequest(Finding.ofAConflictWithTheTarget(request.address(), targetRef, targetCommit)));
        targetMoves.steerTheWorkerOf(workplace, validation.target(), targetCommit, Actor.CORE);
    }

    private static Optional<String> settled(Runnable ending) {
        ending.run();
        return Optional.empty();
    }

    private void readyForReview(Workplace workplace, Validation validation, Delivery request) {
        finished(validation, outOfDraftUnlessAPersonPutItBack(workplace, validation, request));
        merges.followTheRequestOf(validation.task());
        toTheWorker.tellAfter(transaction.execute(_ -> validations.get(validation.id())), StageName.CHECKS);
    }

    private ValidationStage outOfDraftUnlessAPersonPutItBack(Workplace workplace, Validation validation, Delivery request) {
        if (request.wasPutBackToDraft()) {
            return validation.checks().passedLeavingADraft(Finding.ofARequestPutBackToDraft(request.address()));
        }
        if (request.draft()) {
            RegisteredForge forge = workplace.project().requireForge();
            forges.serving(forge).markReady(forge, request.address());
        }
        return validation.checks().readyForReview();
    }

    private void sentBackWithItsFailingChecks(Validation validation, Delivery request) {
        finished(validation, validation.checks().failedOnTheRequest(Finding.ofFailingChecks(request.address(), validation.head())));
        told(validation, () -> steering.checksFailOn(validation.task(), request.address(), validation.head(), Actor.CORE));
    }

    private void told(Validation validation, Supplier<Optional<StoredSteer>> steer) {
        try {
            transaction.execute(_ -> steer.get()).ifPresent(steering::announced);
        } catch (RuntimeException unsteered) {
            LOG.warn("The worker of {} could not be told what the checks of {} found: {}", validation.task(), validation.id(), unsteered.getMessage());
        }
    }

    private void sentBack(Validation validation, Finding finding) {
        finished(validation, validation.checks().failedOnTheRequest(finding));
        told(validation, () -> steering.requestHeldBack(validation.task(), finding.description(), Actor.CORE));
    }

    private static Finding missingLabelOf(Workplace workplace, Delivery request) {
        return Finding.ofAMissingReleaseLabel(request.address(), workplace.project().labelsForItsRelease().orElseThrow());
    }

    private static String noLongerOpen(Delivery request) {
        return request.address() + " is " + request.state().word() + ", so its checks are no longer read";
    }

    private boolean waitedTooLong(Validation validation) {
        Instant published = transaction.execute(_ -> events.finishOf(validation, StageName.PUBLISH)).orElse(validation.started());
        return Duration.between(published, clock.now()).compareTo(longestWait) > 0;
    }

    private void sentBackAfterItsWait(ValidationId id, String awaited) {
        Validation asItStands = transaction.execute(_ -> validations.get(id));
        if (asItStands.isReadingItsChecks()) {
            sentBack(asItStands, Finding.ofAWaitThatRanOut(StageName.CHECKS, longestWait, awaited));
        }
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
