package io.github.ythibos.edi.application.delivery;

import java.io.UncheckedIOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.process.ProgramFailure;
import io.github.ythibos.edi.adapter.registry.ProjectEntry;
import io.github.ythibos.edi.adapter.registry.ProjectRegistry;
import io.github.ythibos.edi.adapter.store.DeliveryStore;
import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.task.TaskStages;
import io.github.ythibos.edi.application.tracker.PushStory;
import io.github.ythibos.edi.application.worker.SteerWorker;
import io.github.ythibos.edi.application.worker.SteerWorker.StoredSteer;
import io.github.ythibos.edi.application.worker.WorkerContext;
import io.github.ythibos.edi.application.worker.WorkerContext.Workplace;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.delivery.CloneRefresh;
import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.delivery.FactReadings;
import io.github.ythibos.edi.domain.delivery.MergeRequestState;
import io.github.ythibos.edi.domain.delivery.MergeRequestView;
import io.github.ythibos.edi.domain.delivery.RegisteredForge;
import io.github.ythibos.edi.domain.delivery.StepAfterLanding;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.DraftClosed;
import io.github.ythibos.edi.domain.event.DomainEvent.DraftMerged;
import io.github.ythibos.edi.domain.event.DomainEvent.FollowUpHeldBack;
import io.github.ythibos.edi.domain.landing.WorkAfterTheMergedHead;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.task.ChangeCause;
import io.github.ythibos.edi.domain.task.StageChange;
import io.github.ythibos.edi.domain.task.StageTrigger.RequestMerged;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskState;
import io.github.ythibos.edi.domain.ticket.StepsOfATicket;
import io.github.ythibos.edi.domain.tracker.StoryPush;

@Service
public class FollowMerges {

    private static final Logger LOG = LoggerFactory.getLogger(FollowMerges.class);
    private static final String WEB_ADDRESS = "https://";

    private final TaskStore tasks;
    private final DeliveryStore deliveries;
    private final EventLog events;
    private final ProjectRegistry registry;
    private final WorkerContext context;
    private final Forges forges;
    private final DeliveryRecords records;
    private final CloneRefreshes refreshes;
    private final CleanUpTask cleanUp;
    private final LandedWorkCheck landedWork;
    private final TaskStages stages;
    private final RequestStages requestStages;
    private final SteerWorker steering;
    private final BaseMoves baseMoves;
    private final FollowUpDecision followUp;
    private final RequestTextWatch requestTexts;
    private final PushStory stories;
    private final ListStepsOnceMerged listing;
    private final StepsAfterLanding steps;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public FollowMerges(TaskStore tasks, DeliveryStore deliveries, EventLog events, ProjectRegistry registry, WorkerContext context, Forges forges,
            DeliveryRecords records, CloneRefreshes refreshes, CleanUpTask cleanUp, LandedWorkCheck landedWork, TaskStages stages,
            RequestStages requestStages, SteerWorker steering, BaseMoves baseMoves, FollowUpDecision followUp, RequestTextWatch requestTexts, PushStory stories,
            ListStepsOnceMerged listing, StepsAfterLanding steps, Clock clock, TransactionTemplate transaction) {
        this.tasks = tasks;
        this.deliveries = deliveries;
        this.events = events;
        this.registry = registry;
        this.context = context;
        this.forges = forges;
        this.records = records;
        this.refreshes = refreshes;
        this.cleanUp = cleanUp;
        this.landedWork = landedWork;
        this.stages = stages;
        this.requestStages = requestStages;
        this.steering = steering;
        this.baseMoves = baseMoves;
        this.followUp = followUp;
        this.requestTexts = requestTexts;
        this.stories = stories;
        this.listing = listing;
        this.steps = steps;
        this.clock = clock;
        this.transaction = transaction;
    }

    public MergedWork mergedSaysTheCaptain(String reference, Actor actor) {
        return transaction.execute(_ -> deliveryNamedBy(reference))
                .map(delivery -> deliveryFollowed(delivery, actor))
                .orElseGet(() -> requestFollowedFromTheForge(reference, actor));
    }

    public void followTheRequestOf(TaskId task) {
        try {
            followedAsTheForgeShowsIt(transaction.execute(_ -> context.of(task)));
        } catch (Refusal | ProgramFailure unfollowable) {
            LOG.warn("Could not look up the merge request of {}: {}", task, unfollowable.getMessage());
        }
    }

    public void followTheAcceptedRequest(TaskId task, MergeRequestView request) {
        transaction.execute(_ -> deliveries.of(task)).filter(delivery -> delivery.address().equals(request.address()))
                .ifPresentOrElse(recorded -> followedOnceAccepted(recorded, request),
                        () -> firstFollowedOnceAccepted(task, request));
    }

    public void watchTheOpenDrafts() {
        followedThrough(transaction.execute(_ -> deliveries.inState(MergeRequestState.OPEN)).stream()
                .filter(this::isInFlight)
                .flatMap(delivery -> observedOnItsOwn(delivery).stream())
                .toList());
    }

    public void finishEarlierMerges() {
        refreshes.refreshEveryClone();
        cleanUpWhatTheClonesHold(_ -> Actor.CORE);
    }

    public void raiseTheFollowUpsHeldBack() {
        followUp.heldBackOfFreeTasks().forEach(this::raisedOnItsOwn);
    }

    private void raisedOnItsOwn(FollowUpHeldBack heldBack) {
        try {
            transaction.execute(_ -> deliveries.of(heldBack.task())).filter(Delivery::isLanded)
                    .ifPresent(merged -> followUp.raise(new WorkAfterTheMergedHead(heldBack.task(), viewOf(merged), heldBack.notLanded())));
        } catch (Refusal | ProgramFailure unraised) {
            LOG.warn("Could not raise the follow-up decision of {}: {}", heldBack.task(), unraised.getMessage());
        }
    }

    private Optional<Delivery> deliveryNamedBy(String reference) {
        return reference.startsWith(WEB_ADDRESS)
                ? deliveries.at(reference)
                : records.followedDeliveryOf(tasks.get(TaskReference.parse(reference)).id());
    }

    private MergedWork deliveryFollowed(Delivery delivery, Actor actor) {
        if (delivery.isLanded()) {
            return followedBefore(delivery, actor);
        }
        MergeRequestView view = viewOf(delivery);
        if (!view.isMerged()) {
            noticeAClosure(delivery, view, actor);
            throw notMerged(view);
        }
        if (!landsOnTheBase(delivery.task(), view)) {
            keptAsTheForgeShowsIt(delivery, view);
            throw mergedIntoAnotherBranch(delivery.task(), view);
        }
        return followed(delivery, view, actor);
    }

    private MergedWork followedBefore(Delivery delivery, Actor actor) {
        refreshes.refreshEveryClone();
        return mergedWork(delivery.task(), delivery, cleanedUpOnceMore(delivery, actor));
    }

    private CleanUp cleanedUpOnceMore(Delivery delivery, Actor actor) {
        if (!isInFlight(delivery)) {
            return CleanUp.finished();
        }
        return refreshes.after(delivery.task()).filter(refresh -> !refresh.isPending())
                .map(refresh -> cleanedUpAfterTheRefresh(refresh, actor))
                .orElseGet(CleanUp::awaitingTheRefresh);
    }

    private boolean isInFlight(Delivery delivery) {
        return transaction.execute(_ -> !tasks.get(delivery.task()).isClosed());
    }

    private MergeRequestView viewOf(Delivery delivery) {
        RegisteredForge forge = forgeOf(delivery);
        return forges.serving(forge).view(forge, delivery.address());
    }

    private RegisteredForge forgeOf(Delivery delivery) {
        ProjectEntry project = transaction.execute(_ -> registry.entryOf(tasks.get(delivery.task()).intake().projects().getFirst()));
        RegisteredForge forge = project.requireForge();
        if (!forge.repository().equals(delivery.address().repository())) {
            throw new Refusal(Rule.REQUEST_FOLLOWED, delivery.address() + " is not in " + forge.repository() + ", the repository " + project.project().name()
                    + " registers now, so it is no longer watched.");
        }
        return forge;
    }

    private void noticeAClosure(Delivery delivery, MergeRequestView view, Actor actor) {
        if (view.state() != MergeRequestState.CLOSED || !delivery.changesWith(view)) {
            return;
        }
        transaction.execute(_ -> recordedAsClosed(delivery, view, actor)).ifPresent(steering::announced);
    }

    private Optional<StoredSteer> recordedAsClosed(Delivery delivery, MergeRequestView view, Actor actor) {
        Instant now = clock.now();
        records.observed(delivery, view, now);
        events.record(new DraftClosed(delivery.task(), delivery.address()), actor, now);
        return steering.changedWithoutItsWorker(delivery.task(), ChangeCause.REQUEST_CLOSED, actor, now);
    }

    private boolean landsOnTheBase(TaskId task, MergeRequestView view) {
        return transaction.execute(_ -> records.landsOnTheBase(task, view));
    }

    private static Refusal notLanded(TaskId task, MergeRequestView view) {
        return view.isMerged() ? mergedIntoAnotherBranch(task, view) : notMerged(view);
    }

    private static Refusal mergedIntoAnotherBranch(TaskId task, MergeRequestView view) {
        return new Refusal(Rule.REQUEST_FOLLOWED, "The forge shows " + view.address() + " merged into " + view.targetBranch()
                + ", not into the base branch, so the work did not land through its own request and the task stays in flight;"
                + " once " + view.targetBranch() + " lands on the base and its worker is stopped, edi cleanup " + task + " retires it.");
    }

    private static Refusal notMerged(MergeRequestView view) {
        return new Refusal(Rule.REQUEST_FOLLOWED, "The forge shows " + view.address() + " " + view.state().word() + ", not merged, so "
                + (view.state() == MergeRequestState.OPEN ? "it is still watched." : "the work is kept for the captain."));
    }

    private MergedWork followed(Delivery delivery, MergeRequestView view, Actor actor) {
        return followedOnceRecorded(recordedAsLanded(delivery, view, actor), view, actor);
    }

    private Delivery recordedAsLanded(Delivery delivery, MergeRequestView view, Actor actor) {
        RequestMerged merge = followedMergeOf(delivery.task(), view);
        FactReadings readings = listing.factsNamedBy(delivery.task());
        return transaction.execute(_ -> recordedAsMerged(delivery, view, merge, readings, actor));
    }

    private RequestMerged followedMergeOf(TaskId task, MergeRequestView view) {
        Workplace workplace = transaction.execute(_ -> context.of(task));
        return new RequestMerged(view.headCommit(), landedWork.commitsAfter(workplace, view.headCommit()));
    }

    private Delivery recordedAsMerged(Delivery delivery, MergeRequestView view, RequestMerged merge, FactReadings readings, Actor actor) {
        Instant now = clock.now();
        Delivery merged = records.observed(delivery, view, now);
        events.record(new DraftMerged(delivery.task(), view.address(), view.landedCommit()), actor, now);
        listing.listStepsOf(delivery.task(), view.address(), readings, actor, now);
        Task task = movedToMerged(delivery.task(), view, merge, actor, now);
        refreshes.awaitTheMergeOf(task, view, now);
        return merged;
    }

    private Task movedToMerged(TaskId id, MergeRequestView view, RequestMerged merge, Actor actor, Instant now) {
        Task task = tasks.get(id);
        StageChange change = task.transitions().move(task.stage(), merge);
        Task merged = stages.changed(task, change, actor, now);
        if (change.raisesAFollowUpDecision()) {
            followUp.askAbout(merged, new WorkAfterTheMergedHead(id, view, change.notLanded()), now);
        }
        return merged;
    }

    private MergedWork followedOnceRecorded(Delivery merged, MergeRequestView view, Actor actor) {
        othersSteeredOnTheirOwn(view, actor);
        return cleanedUpOnceMerged(merged, actor);
    }

    private void othersSteeredOnTheirOwn(MergeRequestView merged, Actor actor) {
        try {
            othersSteeredOnceTheBaseMoved(merged, actor);
        } catch (Refusal | ProgramFailure unsteered) {
            LOG.warn("Could not move the other tasks on the base {} moved: {}", merged.address(), unsteered.getMessage());
        }
    }

    private void othersSteeredOnceTheBaseMoved(MergeRequestView merged, Actor actor) {
        transaction.execute(_ -> baseMoves.afterTheMergeOf(merged, actor, clock.now())).forEach(steering::announced);
    }

    private MergedWork cleanedUpOnceMerged(Delivery merged, Actor actor) {
        refreshes.refreshEveryClone();
        CleanUp cleanUp = cleanUpWhatTheClonesHold(task -> cleanerOf(task, merged.task(), actor))
                .getOrDefault(merged.task(), CleanUp.awaitingTheRefresh());
        return mergedWork(merged.task(), merged, cleanUp);
    }

    private MergedWork mergedWork(TaskId task, Delivery delivery, CleanUp cleanUp) {
        return new MergedWork(task, delivery, cleanUp, stories.outcomeOf(task), steps.onTheCaptainsListOf(task),
                steps.openForThePrimaryOf(task), steps.ticketWaitingOnTheCaptainWith(task));
    }

    private static Actor cleanerOf(TaskId task, TaskId merged, Actor actor) {
        return task.equals(merged) ? actor : Actor.CORE;
    }

    private MergedWork requestFollowedFromTheForge(String reference, Actor actor) {
        return reference.startsWith(WEB_ADDRESS)
                ? requestFollowedAt(reference, actor)
                : requestFollowedFor(tasks.get(TaskReference.parse(reference)).id(), actor);
    }

    private MergedWork requestFollowedAt(String url, Actor actor) {
        FoundRequest found = requestAt(url).orElseThrow(() -> new Refusal(Rule.DELIVERY_RECORDED, "Nothing was delivered at " + url + "."));
        return requestFollowedOnTheCaptainsWord(found.task(), found.request(), actor);
    }

    private Optional<FoundRequest> requestAt(String url) {
        return transaction.execute(_ -> tasks.inState(TaskState.IN_FLIGHT)).stream()
                .flatMap(task -> requestOf(task.id(), url).stream())
                .findFirst();
    }

    private Optional<FoundRequest> requestOf(TaskId task, String url) {
        try {
            Workplace workplace = transaction.execute(_ -> context.of(task));
            return workplace.followsARequest() && workplace.project().forge().repository().holds(url)
                    ? records.requestFrom(workplace).filter(request -> request.address().url().equals(url))
                            .map(request -> new FoundRequest(task, request))
                    : Optional.empty();
        } catch (Refusal | ProgramFailure unfollowable) {
            LOG.warn("Could not look up the merge request of {}: {}", task, unfollowable.getMessage());
            return Optional.empty();
        }
    }

    private MergedWork requestFollowedFor(TaskId task, Actor actor) {
        Workplace workplace = transaction.execute(_ -> context.of(task));
        if (!workplace.followsARequest()) {
            return mergedWork(task, null, cleanedUpAfter(new TaskReference.ById(task), actor).triedAgainOnTheCaptainsWord());
        }
        return requestFollowedOnTheCaptainsWord(task, records.requireTheRequestFrom(workplace), actor);
    }

    private MergedWork requestFollowedOnTheCaptainsWord(TaskId task, MergeRequestView request, Actor actor) {
        if (!landsOnTheBase(task, request)) {
            recordedUnlessHeld(task, request, actor);
            throw notLanded(task, request);
        }
        return recordedAndFollowed(task, request, actor);
    }

    private void recordedUnlessHeld(TaskId task, MergeRequestView request, Actor actor) {
        transaction.execute(_ -> recordedUnlessTheForgeShowsItAsHeld(task, request, actor)).ifPresent(this::readAndStaged);
    }

    private Optional<Delivery> recordedUnlessTheForgeShowsItAsHeld(TaskId task, MergeRequestView request, Actor actor) {
        return records.holdsAsTheForgeShowsIt(task, request) ? Optional.empty() : Optional.of(records.recorded(task, request, actor));
    }

    private void readAndStaged(Delivery delivery) {
        requestTexts.readAgain(delivery);
        requestStages.observed(delivery.task());
    }

    private MergedWork recordedAndFollowed(TaskId task, MergeRequestView request, Actor actor) {
        RequestMerged merge = followedMergeOf(task, request);
        FactReadings readings = listing.factsNamedBy(task);
        Delivery merged = transaction.execute(_ -> recordedAsMerged(records.recorded(task, request, actor), request, merge, readings, actor));
        return followedOnceRecorded(merged, request, actor);
    }

    private void followedAsTheForgeShowsIt(Workplace workplace) {
        TaskId task = workplace.task().id();
        if (transaction.execute(_ -> records.awaitsTheRequestOf(workplace))) {
            records.requestFrom(workplace).ifPresent(request -> followedOnceFound(task, request, Actor.CORE));
        } else {
            followedThrough(transaction.execute(_ -> records.followedDeliveryOf(task)).filter(Delivery::isOpen)
                    .flatMap(this::observed).stream().toList());
        }
    }

    private void followedOnceFound(TaskId task, MergeRequestView request, Actor actor) {
        if (landsOnTheBase(task, request)) {
            recordedAndFollowed(task, request, actor);
        } else {
            recordedUnlessHeld(task, request, actor);
        }
    }

    private void followedOnceAccepted(Delivery recorded, MergeRequestView request) {
        transaction.executeWithoutResult(_ -> records.deliveredAt(recorded.task(), request));
        if (recorded.isLanded()) {
            followedBefore(recorded, Actor.CORE);
        } else if (landsOnTheBase(recorded.task(), request)) {
            followed(recorded, request, Actor.CORE);
        } else {
            keptAsTheForgeShowsIt(recorded, request);
        }
    }

    private void firstFollowedOnceAccepted(TaskId task, MergeRequestView request) {
        if (landsOnTheBase(task, request)) {
            recordedAndFollowed(task, request, Actor.CORE);
        } else {
            transaction.executeWithoutResult(_ -> records.recordedAsDelivered(task, request, Actor.CORE));
            transaction.execute(_ -> deliveries.of(task)).ifPresent(this::readAndStaged);
        }
    }

    private void keptAsTheForgeShowsIt(Delivery recorded, MergeRequestView request) {
        readAndStaged(transaction.execute(_ -> records.observed(recorded, request, clock.now())));
    }

    private Optional<MergeRequestView> observedOnItsOwn(Delivery delivery) {
        try {
            return observed(delivery);
        } catch (Refusal | ProgramFailure unobservable) {
            LOG.warn("Could not watch the draft of {}: {}", delivery.task(), unobservable.getMessage());
            return Optional.empty();
        }
    }

    private Optional<MergeRequestView> observed(Delivery delivery) {
        MergeRequestView view = viewOf(delivery);
        if (landsOnTheBase(delivery.task(), view)) {
            recordedAsLanded(delivery, view, Actor.CORE);
            return Optional.of(view);
        }
        if (view.state() == MergeRequestState.CLOSED) {
            noticeAClosure(delivery, view, Actor.CORE);
        } else {
            keptAsTheForgeShowsIt(delivery, view);
        }
        return Optional.empty();
    }

    private void followedThrough(List<MergeRequestView> recordedMerges) {
        recordedMerges.forEach(merged -> othersSteeredOnTheirOwn(merged, Actor.CORE));
        if (!recordedMerges.isEmpty()) {
            finishEarlierMerges();
        }
    }

    private Map<TaskId, CleanUp> cleanUpWhatTheClonesHold(Function<TaskId, Actor> cleaner) {
        return refreshes.awaitingCleanUp().stream()
                .collect(Collectors.toMap(CloneRefresh::task, refresh -> cleanedUpAfterTheRefresh(refresh, cleaner.apply(refresh.task()))));
    }

    private CleanUp cleanedUpAfterTheRefresh(CloneRefresh refresh, Actor actor) {
        stories.afterTheMergeOf(refresh);
        return cleanedUpAfter(new TaskReference.ById(refresh.task()), actor).triedAgainInTheNextRound();
    }

    private CleanUp cleanedUpAfter(TaskReference task, Actor actor) {
        try {
            cleanUp.cleanUp(task, actor);
            return CleanUp.finished();
        } catch (Refusal refused) {
            return CleanUp.refusedBecause(refused.getMessage());
        } catch (ProgramFailure | UncheckedIOException failed) {
            LOG.warn("The clean-up of {} stopped: {}", task, failed.getMessage());
            return CleanUp.stoppedBy(failed);
        }
    }

    private record FoundRequest(TaskId task, MergeRequestView request) {
    }

    public record MergedWork(TaskId task, Delivery delivery, CleanUp cleanUp, Optional<StoryPush> story, List<StepAfterLanding> stepsAfterLanding,
            List<StepAfterLanding> checksOfThePrimary, Optional<StepsOfATicket> ticketWaiting) {

        public MergedWork {
            stepsAfterLanding = List.copyOf(stepsAfterLanding);
            checksOfThePrimary = List.copyOf(checksOfThePrimary);
        }
    }

    public record CleanUp(boolean done, String refusal, boolean stopped) {

        static CleanUp finished() {
            return new CleanUp(true, null, false);
        }

        static CleanUp refusedBecause(String because) {
            return new CleanUp(false, because, false);
        }

        static CleanUp stoppedBy(RuntimeException failure) {
            return new CleanUp(false, "the clean-up stopped: " + failure.getMessage(), true);
        }

        static CleanUp awaitingTheRefresh() {
            return new CleanUp(false, "the clone has not fetched the merge yet; the cleanup follows once it has", false);
        }

        CleanUp triedAgainInTheNextRound() {
            return continuedWith("the next round tries again");
        }

        CleanUp triedAgainOnTheCaptainsWord() {
            return continuedWith("run edi merged or edi cleanup again once the failure clears");
        }

        private CleanUp continuedWith(String nextStep) {
            return stopped ? new CleanUp(false, refusal + "; " + nextStep, true) : this;
        }
    }
}
