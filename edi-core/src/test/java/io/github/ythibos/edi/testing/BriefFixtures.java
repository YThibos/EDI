package io.github.ythibos.edi.testing;

import java.nio.file.Path;
import java.util.EnumSet;
import java.util.List;
import java.util.stream.Stream;

import io.github.ythibos.edi.adapter.registry.ProjectEntry;
import io.github.ythibos.edi.application.brief.BriefFacts;
import io.github.ythibos.edi.domain.branch.BranchKind;
import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.delivery.ForgeKind;
import io.github.ythibos.edi.domain.delivery.ForgeRepository;
import io.github.ythibos.edi.domain.delivery.NumberedCriteria;
import io.github.ythibos.edi.domain.delivery.RegisteredForge;
import io.github.ythibos.edi.domain.delivery.ReleaseLabels;
import io.github.ythibos.edi.domain.delivery.StepAfterLanding;
import io.github.ythibos.edi.domain.delivery.WalkThroughLimit;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.dispatch.ChosenRoute;
import io.github.ythibos.edi.domain.dispatch.Dispatch;
import io.github.ythibos.edi.domain.dispatch.EffortLevel;
import io.github.ythibos.edi.domain.dispatch.ModelId;
import io.github.ythibos.edi.domain.dispatch.Route;
import io.github.ythibos.edi.domain.mechanical.ExpectedChange;
import io.github.ythibos.edi.domain.project.AiScaffolding;
import io.github.ythibos.edi.domain.project.DeliveryMode;
import io.github.ythibos.edi.domain.project.Project;
import io.github.ythibos.edi.domain.project.ProjectKey;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.project.ShipBriefRule;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.Intake;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.domain.tracker.TrackerKind;
import io.github.ythibos.edi.domain.worker.LoginName;
import io.github.ythibos.edi.domain.worker.WorkerId;

public final class BriefFixtures {

    private static final Path HOME = Path.of("/home/developer/.edi");
    private static final TaskId TASK = new TaskId("fit-lamp");
    private static final ChosenRoute ROUTE = ChosenRoute.chosenBy(new Route(new ModelId("claude-sonnet-5-5"), EffortLevel.HIGH),
            "the override for harness on implementation of size S");
    private static final String NATIVE_BUILD = "./mvnw -B -Pnative,quick-build verify";
    private static final RegisteredForge FORGE = new RegisteredForge(ForgeRepository.registered(ForgeKind.GITHUB, null, "example-owner/harness"),
            "example-owner");
    private static final RegisteredForge GITLAB = new RegisteredForge(ForgeRepository.registered(ForgeKind.GITLAB, "gitlab.example.org", "example-owner/harness"),
            "example-owner");

    private BriefFixtures() {
    }

    public static Stream<BriefFacts> everyKindOfBrief() {
        return Stream.of(
                scout(),
                facts(TaskKind.SHIP, DeliveryMode.DRAFT_REVIEW, CategoryId.IMPLEMENTATION, "Fit the brass lamp.", AiScaffolding.COMMITTED),
                facts(TaskKind.SHIP, DeliveryMode.LOCAL_BRANCH, CategoryId.IMPLEMENTATION, "", AiScaffolding.LOCAL_ONLY),
                facts(TaskKind.SHIP, DeliveryMode.LOCAL_APPLY, CategoryId.MECHANICAL, "Rename Lamp to Lantern in src/Lamp.java.", AiScaffolding.LOCAL_ONLY));
    }

    public static BriefFacts scout() {
        return facts(TaskKind.SCOUT, DeliveryMode.DRAFT_REVIEW, CategoryId.RESEARCH, "", AiScaffolding.ASK);
    }

    public static BriefFacts largestShip(String intent, String spec) {
        Task task = Task.queued(TASK, intake(TaskKind.SHIP), intent, TestHome.START);
        return new BriefFacts(task, WorkerId.first(TASK), project(DeliveryMode.DRAFT_REVIEW, AiScaffolding.LOCAL_ONLY, NATIVE_BUILD),
                dispatch(CategoryId.MECHANICAL, spec), ROUTE, new BaseBranch("main"), worktree(), taskDirectory(), "edi", WorkerFixtures.CRAFT_RULES, null,
                true, List.of(), List.of(), WalkThroughLimit.STANDARD, NumberedCriteria.NONE);
    }

    public static BriefFacts shipFollowing(String plan, String spec, boolean asksForTheTimeWorked) {
        Task task = Task.queued(TASK, intake(TaskKind.SHIP), "Fit the lamp in the hall.", TestHome.START);
        return new BriefFacts(task, WorkerId.first(TASK), project(DeliveryMode.DRAFT_REVIEW, AiScaffolding.COMMITTED, null),
                dispatch(CategoryId.IMPLEMENTATION, spec), ROUTE, new BaseBranch("main"), worktree(), taskDirectory(), "edi", WorkerFixtures.CRAFT_RULES, plan,
                asksForTheTimeWorked, List.of(), List.of(), WalkThroughLimit.STANDARD, NumberedCriteria.NONE);
    }

    public static BriefFacts shipBuildingANativeImage(DeliveryMode delivery) {
        Task task = Task.queued(TASK, intake(TaskKind.SHIP), "Fit the lamp in the hall.", TestHome.START);
        return new BriefFacts(task, WorkerId.first(TASK), project(delivery, AiScaffolding.COMMITTED, NATIVE_BUILD),
                dispatch(CategoryId.IMPLEMENTATION, ""), ROUTE, new BaseBranch("main"), worktree(), taskDirectory(), "edi", WorkerFixtures.CRAFT_RULES, null,
                false, List.of(), List.of(), WalkThroughLimit.STANDARD, NumberedCriteria.NONE);
    }

    public static BriefFacts shipWhereCi(boolean ciRuns) {
        Task task = Task.queued(TASK, intake(TaskKind.SHIP), "Fit the lamp in the hall.", TestHome.START);
        return new BriefFacts(task, WorkerId.first(TASK), project(DeliveryMode.DRAFT_REVIEW, AiScaffolding.COMMITTED, NATIVE_BUILD, ciRuns),
                dispatch(CategoryId.IMPLEMENTATION, ""), ROUTE, new BaseBranch("main"), worktree(), taskDirectory(), "edi", WorkerFixtures.CRAFT_RULES, null,
                false, List.of(), List.of(), WalkThroughLimit.STANDARD, NumberedCriteria.NONE);
    }

    public static BriefFacts shipWithOpenStepsBeside(List<StepAfterLanding> openStepsBeside) {
        return shipOnATicketWith(openStepsBeside, List.of());
    }

    public static BriefFacts shipWithTheWalkThroughToRewrite(List<StepAfterLanding> openStops) {
        return shipOnATicketWith(List.of(), openStops);
    }

    private static BriefFacts shipOnATicketWith(List<StepAfterLanding> openStepsBeside, List<StepAfterLanding> openStops) {
        Task task = Task.queued(TASK, intake(TaskKind.SHIP), "Fit the lamp in the hall.", TestHome.START);
        return new BriefFacts(task, WorkerId.first(TASK), project(DeliveryMode.DRAFT_REVIEW, AiScaffolding.COMMITTED, NATIVE_BUILD, true),
                dispatch(CategoryId.IMPLEMENTATION, ""), ROUTE, new BaseBranch("main"), worktree(), taskDirectory(), "edi", WorkerFixtures.CRAFT_RULES, null,
                false, openStepsBeside, openStops, WalkThroughLimit.STANDARD, NumberedCriteria.NONE);
    }

    public static BriefFacts shipReleasedBy(ReleaseLabels releaseLabels) {
        Task task = Task.queued(TASK, intake(TaskKind.SHIP), "Fit the lamp in the hall.", TestHome.START);
        ProjectEntry harness = project(new Project(new ProjectName("harness"), new ProjectKey("HRN")), DeliveryMode.DRAFT_REVIEW, AiScaffolding.COMMITTED,
                null, true, releaseLabels);
        return new BriefFacts(task, WorkerId.first(TASK), harness, dispatch(CategoryId.IMPLEMENTATION, ""), ROUTE, new BaseBranch("main"), worktree(),
                taskDirectory(), "edi", WorkerFixtures.CRAFT_RULES, null, false, List.of(), List.of(), WalkThroughLimit.STANDARD, NumberedCriteria.NONE);
    }

    public static BriefFacts shipWithoutANativeImageWhereCi(boolean ciRuns) {
        Task task = Task.queued(TASK, intake(TaskKind.SHIP), "Fit the lamp in the hall.", TestHome.START);
        return new BriefFacts(task, WorkerId.first(TASK), project(DeliveryMode.DRAFT_REVIEW, AiScaffolding.COMMITTED, null, ciRuns),
                dispatch(CategoryId.IMPLEMENTATION, ""), ROUTE, new BaseBranch("main"), worktree(), taskDirectory(), "edi", WorkerFixtures.CRAFT_RULES, null,
                false, List.of(), List.of(), WalkThroughLimit.STANDARD, NumberedCriteria.NONE);
    }

    public static BriefFacts shipOnGitLab() {
        Task task = Task.queued(TASK, intake(TaskKind.SHIP), "Fit the lamp in the hall.", TestHome.START);
        ProjectEntry harness = project(new Project(new ProjectName("harness"), new ProjectKey("HRN")), DeliveryMode.DRAFT_REVIEW, AiScaffolding.COMMITTED,
                null, true, null, GITLAB);
        return new BriefFacts(task, WorkerId.first(TASK), harness, dispatch(CategoryId.IMPLEMENTATION, ""), ROUTE, new BaseBranch("main"), worktree(),
                taskDirectory(), "edi", WorkerFixtures.CRAFT_RULES, null, false, List.of(), List.of(), WalkThroughLimit.STANDARD, NumberedCriteria.NONE);
    }

    public static BriefFacts shipOnEdiItself() {
        Task task = Task.queued(TASK, intake(TaskKind.SHIP), "Fit the lamp in the hall.", TestHome.START);
        ProjectEntry edi = project(new Project(ProjectName.EDI, new ProjectKey("EDI")), DeliveryMode.DRAFT_REVIEW, AiScaffolding.COMMITTED, null, true);
        return new BriefFacts(task, WorkerId.first(TASK), edi, dispatch(CategoryId.IMPLEMENTATION, ""), ROUTE, new BaseBranch("main"), worktree(),
                taskDirectory(), "edi", WorkerFixtures.CRAFT_RULES, null, false, List.of(), List.of(), WalkThroughLimit.STANDARD, NumberedCriteria.NONE);
    }

    private static BriefFacts facts(TaskKind kind, DeliveryMode delivery, CategoryId category, String spec, AiScaffolding aiScaffolding) {
        Task task = Task.queued(TASK, intake(kind), "Fit the lamp in the hall; offline verification is accepted.", TestHome.START);
        return new BriefFacts(task, WorkerId.first(TASK), project(delivery, aiScaffolding, null), dispatch(category, spec), ROUTE, new BaseBranch("main"),
                worktree(), taskDirectory(), "edi", WorkerFixtures.CRAFT_RULES, null, false, List.of(), List.of(), WalkThroughLimit.STANDARD, NumberedCriteria.NONE);
    }

    private static Intake intake(TaskKind kind) {
        return new Intake(kind, "Fit the lamp", List.of(new ProjectName("harness")), WorkKey.parse("HRN-3"), null, List.of(), null, null);
    }

    private static ProjectEntry project(DeliveryMode delivery, AiScaffolding aiScaffolding, String nativeBuild) {
        return project(delivery, aiScaffolding, nativeBuild, true);
    }

    private static ProjectEntry project(DeliveryMode delivery, AiScaffolding aiScaffolding, String nativeBuild, boolean ciRuns) {
        return project(new Project(new ProjectName("harness"), new ProjectKey("HRN")), delivery, aiScaffolding, nativeBuild, ciRuns);
    }

    private static ProjectEntry project(Project project, DeliveryMode delivery, AiScaffolding aiScaffolding, String nativeBuild, boolean ciRuns) {
        return project(project, delivery, aiScaffolding, nativeBuild, ciRuns, null);
    }

    private static ProjectEntry project(Project project, DeliveryMode delivery, AiScaffolding aiScaffolding, String nativeBuild, boolean ciRuns,
            ReleaseLabels releaseLabels) {
        return project(project, delivery, aiScaffolding, nativeBuild, ciRuns, releaseLabels, FORGE);
    }

    private static ProjectEntry project(Project project, DeliveryMode delivery, AiScaffolding aiScaffolding, String nativeBuild, boolean ciRuns,
            ReleaseLabels releaseLabels, RegisteredForge forge) {
        return new ProjectEntry(project, TrackerKind.EDI, HOME.resolve("projects/harness"),
                Path.of("/checkouts/harness"), new BaseBranch("main"), null, forge, delivery, EnumSet.allOf(BranchKind.class), true, aiScaffolding, null,
                "./mvnw -B verify", nativeBuild, null, true, ciRuns, false, releaseLabels, false,
                List.of(ShipBriefRule.DECISION_LOG_ADR, ShipBriefRule.NO_EXPLANATORY_COMMENTS), null, LoginName.DEFAULT, List.of());
    }

    private static Dispatch dispatch(CategoryId category, String spec) {
        ExpectedChange expected = category.isMechanical() ? new ExpectedChange(spec.isBlank() ? "Rename Lamp to Lantern." : spec, List.of("src/Lamp.java")) : null;
        return Dispatch.requested(TASK, category, BranchName.forWork(BranchKind.FEATURE, WorkKey.parse("HRN-3")), spec, expected, null, TestHome.START);
    }

    private static Path worktree() {
        return HOME.resolve("worktrees/harness/fit-lamp");
    }

    private static Path taskDirectory() {
        return HOME.resolve("data/tasks/fit-lamp");
    }
}
