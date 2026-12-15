package io.github.ythibos.edi.application.dispatch;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.home.DispatchRulesFile;
import io.github.ythibos.edi.adapter.home.MachineProfile;
import io.github.ythibos.edi.adapter.home.WorkerSettings;
import io.github.ythibos.edi.adapter.registry.ProjectEntry;
import io.github.ythibos.edi.adapter.registry.ProjectRegistry;
import io.github.ythibos.edi.adapter.store.AdoptionStore;
import io.github.ythibos.edi.adapter.store.DispatchStore;
import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.PlanStore;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.application.authority.CaptainsWordEvidence;
import io.github.ythibos.edi.application.delivery.CloneRefreshes;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.authority.CallingSession;
import io.github.ythibos.edi.domain.authority.CaptainWordAct;
import io.github.ythibos.edi.domain.branch.BranchKind;
import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.dispatch.CaptainOverride;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.dispatch.Dispatch;
import io.github.ythibos.edi.domain.dispatch.DispatchCategory;
import io.github.ythibos.edi.domain.dispatch.DispatchRules;
import io.github.ythibos.edi.domain.dispatch.EffortLevel;
import io.github.ythibos.edi.domain.dispatch.ResearchFirst;
import io.github.ythibos.edi.domain.dispatch.Route;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.DispatchDeferred;
import io.github.ythibos.edi.domain.mechanical.ExpectedChange;
import io.github.ythibos.edi.domain.plan.PlanHeading;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.task.Adoption;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.domain.task.TitleVocabulary;
import io.github.ythibos.edi.domain.task.Wait;

@Service
public class DispatchTask {

    private final TaskStore tasks;
    private final DispatchStore dispatches;
    private final AdoptionStore adoptions;
    private final PlanStore plans;
    private final EventLog events;
    private final ProjectRegistry registry;
    private final MachineProfile machine;
    private final DispatchRulesFile rulesFile;
    private final WorkerPlaces places;
    private final LaunchWorker launcher;
    private final CloneRefreshes refreshes;
    private final ResearchBeforeImplementation research;
    private final AwayLimit awayLimit;
    private final CaptainsWordEvidence captainsWord;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public DispatchTask(TaskStore tasks, DispatchStore dispatches, AdoptionStore adoptions, PlanStore plans, EventLog events, ProjectRegistry registry,
            MachineProfile machine, DispatchRulesFile rulesFile, WorkerPlaces places, LaunchWorker launcher, CloneRefreshes refreshes,
            ResearchBeforeImplementation research, AwayLimit awayLimit, CaptainsWordEvidence captainsWord, Clock clock,
            TransactionTemplate transaction) {
        this.tasks = tasks;
        this.dispatches = dispatches;
        this.adoptions = adoptions;
        this.plans = plans;
        this.events = events;
        this.registry = registry;
        this.machine = machine;
        this.rulesFile = rulesFile;
        this.places = places;
        this.launcher = launcher;
        this.refreshes = refreshes;
        this.research = research;
        this.awayLimit = awayLimit;
        this.captainsWord = captainsWord;
        this.clock = clock;
        this.transaction = transaction;
    }

    public synchronized DispatchOutcome dispatch(TaskReference reference, DispatchRequest request, CallingSession calling, Actor actor) {
        return carriedOut(authorisedDispatching(reference, request, calling), actor);
    }

    public String previewBrief(TaskReference reference, DispatchRequest request, CallingSession calling) {
        return launcher.briefFor(authorisedDispatching(reference, request, calling).dispatch());
    }

    private Dispatching authorisedDispatching(TaskReference reference, DispatchRequest request, CallingSession calling) {
        requireTheCaptainsWordAboveTheEffortCeiling(reference, request, calling);
        Dispatching dispatching = transaction.execute(_ -> dispatching(reference, request));
        requireTheCaptainsWordForTheEffortOfItsPlan(dispatching);
        return dispatching;
    }

    private void requireTheCaptainsWordAboveTheEffortCeiling(TaskReference reference, DispatchRequest request, CallingSession calling) {
        if (request.liftsTheEffortCeiling()) {
            captainsWord.requireSaidForActOnTask(calling, transaction.execute(_ -> tasks.get(reference)).id(), CaptainWordAct.EFFORT_ABOVE_HIGH);
        }
    }

    private void requireTheCaptainsWordForTheEffortOfItsPlan(Dispatching dispatching) {
        dispatching.liftingPlan().ifPresent(plan -> captainsWord.requireSaidForActOnPlan(plan, CaptainWordAct.EFFORT_ABOVE_HIGH));
    }

    private Dispatching dispatching(TaskReference reference, DispatchRequest request) {
        Task task = tasks.get(reference);
        task.requireFreeToWork();
        requireUnblocked(task);
        ProjectEntry project = registry.entryOf(onlyProjectOf(task));
        WorkerSettings settings = machine.workers();
        DispatchRules rules = rulesFile.validatedAgainst(settings.models());
        Optional<Dispatch> earlier = dispatches.of(task.id());
        requirePlainTitleAtItsFirstDispatch(task, earlier);
        DispatchCategory category = rules.category(categoryOf(request, earlier));
        requireACauseOnlyForABugfix(request, category);
        Optional<PlanLift> liftByItsPlan = effortOfItsPlan(task, request, earlier, rules, category);
        CaptainOverride captainsOverride = captainsOverrideOf(request, liftByItsPlan.map(PlanLift::override), earlier, settings);
        Dispatch dispatch = earlier
                .map(redone -> redispatch(redone, project, category, request, captainsOverride))
                .orElseGet(() -> firstDispatch(task, project, category, request, captainsOverride));
        places.requireNoLiveWorker(task.id());
        return new Dispatching(dispatch, places.roomOn(project), researchFirstFor(task, earlier.isPresent(), rules, category, request),
                liftByItsPlan.map(PlanLift::plan));
    }

    private void requireUnblocked(Task task) {
        List<String> unmet = tasks.waitsOf(task).stream().filter(wait -> !wait.isMet()).map(Wait::words).toList();
        if (!unmet.isEmpty()) {
            throw new Refusal(Rule.WAITS_MET, task.id() + " waits for " + String.join(" and ", unmet) + "; it is dispatched once each wait is met.");
        }
    }

    private static ProjectName onlyProjectOf(Task task) {
        List<ProjectName> projects = task.intake().projects();
        if (projects.size() != 1) {
            throw new Refusal(Rule.ONE_PROJECT, task.id() + " works on " + projects.size()
                    + " projects, and a worker works in the isolated copy of exactly one.");
        }
        return projects.getFirst();
    }

    private static void requirePlainTitleAtItsFirstDispatch(Task task, Optional<Dispatch> earlier) {
        if (earlier.isEmpty()) {
            TitleVocabulary.foundIn(task.intake().title()).ifPresent(found -> {
                throw new Refusal(Rule.TRACKER_TEXT_CLEAN, task.id() + "'s title becomes the comment of the worklogs booked on its ticket, so it carries no"
                        + " internal vocabulary: " + found + "; give it a plain title with edi task title " + task.id() + " \"<title>\" and dispatch it"
                        + " again.");
            });
        }
    }

    private static CategoryId categoryOf(DispatchRequest request, Optional<Dispatch> earlier) {
        return Optional.ofNullable(request.category())
                .or(() -> earlier.map(Dispatch::category))
                .orElseThrow(() -> new Refusal(Rule.CATEGORY, "A first dispatch names its category; the primary picks one from the dispatch rules."));
    }

    private static void requireACauseOnlyForABugfix(DispatchRequest request, DispatchCategory category) {
        if (request.causeUnknown() && !category.id().equals(CategoryId.BUGFIX)) {
            throw new Refusal(Rule.CATEGORY, "Only a " + CategoryId.BUGFIX + " dispatch says its cause is unknown; " + category.id()
                    + " work is planned or not.");
        }
    }

    private Optional<PlanLift> effortOfItsPlan(Task task, DispatchRequest request, Optional<Dispatch> earlier, DispatchRules rules,
            DispatchCategory category) {
        if (request.captainsOverride() != null || earlier.isPresent()) {
            return Optional.empty();
        }
        return plans.headingOfTheSlice(task.id())
                .flatMap(heading -> heading.effortAboveTheCeiling().flatMap(effort -> liftTo(effort, heading, task, rules, category)));
    }

    private static Optional<PlanLift> liftTo(EffortLevel effort, PlanHeading heading, Task task, DispatchRules rules, DispatchCategory category) {
        Route route = rules.routeFor(task.intake().projects(), category.id(), task.intake().size(), null).route();
        return Optional.of(route)
                .filter(Route::namesAnEffort)
                .map(routed -> new PlanLift(heading.key(),
                        new CaptainOverride(new Route(routed.model(), effort), "the effort word for the plan " + heading.key())));
    }

    private static CaptainOverride captainsOverrideOf(DispatchRequest request, Optional<CaptainOverride> fromItsPlan, Optional<Dispatch> earlier,
            WorkerSettings settings) {
        CaptainOverride captainsOverride = Optional.ofNullable(request.captainsOverride())
                .or(() -> fromItsPlan)
                .or(() -> earlier.map(Dispatch::captainsOverride))
                .orElse(null);
        if (captainsOverride != null) {
            settings.models().requireAllows(captainsOverride.route(), "The captain's override");
        }
        return captainsOverride;
    }

    private static ResearchFirst researchFirstFor(Task task, boolean dispatchedBefore, DispatchRules rules, DispatchCategory category,
            DispatchRequest request) {
        if (dispatchedBefore || task.intake().kind() != TaskKind.SHIP) {
            return ResearchFirst.NOT_APPLICABLE;
        }
        return rules.researchFirstFor(task.intake().projects(), category.id(), request.causeUnknown());
    }

    private Dispatch redispatch(Dispatch earlier, ProjectEntry project, DispatchCategory category, DispatchRequest request,
            CaptainOverride captainsOverride) {
        String spec = request.spec().isBlank() ? earlier.spec() : request.spec();
        List<String> files = request.expectedFiles().isEmpty() && earlier.expectedChange() != null
                ? earlier.expectedChange().files()
                : request.expectedFiles();
        return new Dispatch(earlier.task(), category.id(), earlier.branch(), spec, expectedChangeOf(project, category, spec, files),
                captainsOverride, earlier.requestedAt(), null);
    }

    private Dispatch firstDispatch(Task task, ProjectEntry project, DispatchCategory category, DispatchRequest request,
            CaptainOverride captainsOverride) {
        BranchName branch = adoptions.of(task.id()).map(Adoption::branch).orElseGet(() -> branchFor(task, project, category));
        return Dispatch.requested(task.id(), category.id(), branch, request.spec(),
                expectedChangeOf(project, category, request.spec(), request.expectedFiles()), captainsOverride, clock.now());
    }

    private static ExpectedChange expectedChangeOf(ProjectEntry project, DispatchCategory category, String spec, List<String> files) {
        if (!category.id().isMechanical()) {
            return null;
        }
        if (project.verify() == null) {
            throw new Refusal(Rule.MECHANICAL_SHAPE, project.project().name()
                    + " names no verify command in the project registry, which a mechanical task is checked against.");
        }
        return new ExpectedChange(spec, files);
    }

    private BranchName branchFor(Task task, ProjectEntry project, DispatchCategory category) {
        BranchKind kind = branchKindFor(task, project, category);
        WorkKey key = requireWorkKey(task);
        return BranchName.forWorkBeside(kind, key, branchesOfOtherTasksOn(key));
    }

    private static BranchKind branchKindFor(Task task, ProjectEntry project, DispatchCategory category) {
        BranchKind kind = task.intake().kind() == TaskKind.SCOUT ? BranchKind.RESEARCH : category.branch();
        if (!project.branchKinds().contains(kind)) {
            throw new Refusal(Rule.BRANCH_KIND, project.project().name() + " takes no " + kind.word() + " branches; its registry entry allows "
                    + project.branchKinds().stream().map(BranchKind::word).sorted().toList() + ".");
        }
        return kind;
    }

    private static WorkKey requireWorkKey(Task task) {
        WorkKey key = task.intake().workKey();
        if (key == null) {
            throw new Refusal(Rule.WORK_KEY, task.id() + " has no work key, and a branch carries one; give the task its key first.");
        }
        return key;
    }

    private List<BranchName> branchesOfOtherTasksOn(WorkKey key) {
        return Stream.concat(dispatches.branchesOfTasksKeyedOn(key).stream(), adoptions.branchesOfTasksKeyedOn(key).stream()).toList();
    }

    private DispatchOutcome carriedOut(Dispatching dispatching, Actor actor) {
        launcher.requireABriefWithinItsLength(dispatching.dispatch());
        launcher.requireAReadyLoginFor(dispatching.room().project());
        refreshes.requireFresh(dispatching.room().project());
        if (dispatching.researchFirst().queuesResearch()) {
            return researchFirst(dispatching.dispatch(), actor);
        }
        if (dispatching.researchFirst().countsInThePilot()) {
            research.countWithoutResearch(dispatching.dispatch());
        }
        if (!dispatching.room().hasRoom()) {
            return transaction.execute(_ -> deferred(dispatching, actor));
        }
        transaction.executeWithoutResult(_ -> awayLimit.requireRoomForAnotherWorker());
        reserveTheBranchOf(dispatching.dispatch());
        return DispatchOutcome.of(launcher.launch(dispatching.dispatch(), null, actor));
    }

    private DispatchOutcome researchFirst(Dispatch shipDispatch, Actor actor) {
        DispatchRequest planRequest = research.researchRequestFor(shipDispatch);
        Dispatching planning = transaction.execute(_ -> {
            TaskId plan = research.queueThePlanOf(shipDispatch, actor);
            return withinItsLength(dispatching(new TaskReference.ById(plan), planRequest));
        });
        return carriedOut(planning, actor).planning(shipDispatch.task());
    }

    private Dispatching withinItsLength(Dispatching dispatching) {
        launcher.requireABriefWithinItsLength(dispatching.dispatch());
        return dispatching;
    }

    private DispatchOutcome deferred(Dispatching dispatching, Actor actor) {
        Dispatch deferred = dispatching.dispatch().deferred(clock.now());
        dispatches.save(deferred);
        ProjectRoom room = dispatching.room();
        int capacity = room.capacity().orElseThrow();
        events.record(new DispatchDeferred(deferred.task(), room.project(), deferred.category(), room.working(), capacity),
                actor, deferred.deferredAt());
        return DispatchOutcome.of(new DispatchOutcome.Deferred(deferred.task(), room.project(), room.working(), capacity));
    }

    private void reserveTheBranchOf(Dispatch dispatch) {
        transaction.executeWithoutResult(_ -> dispatches.save(dispatch));
    }

    private record Dispatching(Dispatch dispatch, ProjectRoom room, ResearchFirst researchFirst, Optional<WorkKey> liftingPlan) {
    }

    private record PlanLift(WorkKey plan, CaptainOverride override) {
    }
}
