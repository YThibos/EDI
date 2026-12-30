package io.github.ythibos.edi.adapter.registry;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.branch.BranchKind;
import io.github.ythibos.edi.domain.delivery.PipelineStep;
import io.github.ythibos.edi.domain.delivery.RegisteredForge;
import io.github.ythibos.edi.domain.delivery.ReleaseLabels;
import io.github.ythibos.edi.domain.project.AiScaffolding;
import io.github.ythibos.edi.domain.project.DeliveryMode;
import io.github.ythibos.edi.domain.project.Project;
import io.github.ythibos.edi.domain.project.ShipBriefRule;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.Intake;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.domain.tracker.TrackerKind;
import io.github.ythibos.edi.domain.validation.ChecksRule;
import io.github.ythibos.edi.domain.validation.ValidationSetting;
import io.github.ythibos.edi.domain.validation.VerifyPlan;
import io.github.ythibos.edi.domain.worker.LoginName;

public record ProjectEntry(
        Project project,
        TrackerKind tracker,
        Path projectClone,
        Path captainCheckout,
        BaseBranch base,
        BaseBranch production,
        RegisteredForge forge,
        DeliveryMode delivery,
        Set<BranchKind> branchKinds,
        boolean craftRules,
        AiScaffolding aiScaffolding,
        Integer capacity,
        String verify,
        String nativeBuild,
        String quickChecks,
        boolean largeBuilds,
        boolean ciRuns,
        boolean skippedPipelinePasses,
        ReleaseLabels releaseLabels,
        boolean endToEnd,
        ValidationSetting validation,
        List<ShipBriefRule> shipBriefRules,
        String storyDirectory,
        LoginName login) {

    public ProjectEntry {
        Objects.requireNonNull(project, "A registry entry is for a project.");
        Objects.requireNonNull(tracker, () -> project.name() + " names the tracker it books work on.");
        Objects.requireNonNull(projectClone, () -> project.name() + " has a clone.");
        branchKinds = Set.copyOf(branchKinds);
        shipBriefRules = List.copyOf(shipBriefRules);
        Objects.requireNonNull(login, () -> project.name() + " runs on a named Claude login.");
        Objects.requireNonNull(validation, () -> project.name() + " names who validates its changes.");
        if (capacity != null && capacity < 1) {
            throw new IllegalArgumentException(project.name() + " runs at least one worker at a time when it names a capacity: " + capacity);
        }
    }

    public BaseBranch requireBase() {
        if (base == null) {
            throw new Refusal(Rule.CONFIGURATION_VALID, project.name() + " names no base branch in the project registry; add base: to its entry.");
        }
        return base;
    }

    public RegisteredForge requireForge() {
        if (forge == null) {
            throw new Refusal(Rule.CONFIGURATION_VALID, project.name()
                    + " registers no forge, so its work has no repository to go to; add forge: to its entry.");
        }
        return forge;
    }

    public boolean deliversThroughNoMistakes(Intake intake) {
        return intake.kind() == TaskKind.SHIP && intake.deliveryOr(delivery) == DeliveryMode.DRAFT_REVIEW && !validation.isEdisOfRecord();
    }

    public boolean buildsANativeImage() {
        return nativeBuild != null;
    }

    public Optional<String> stories() {
        return Optional.ofNullable(storyDirectory);
    }

    public OptionalInt workerCapacity() {
        return capacity == null ? OptionalInt.empty() : OptionalInt.of(capacity);
    }

    public Optional<ReleaseLabels> labelsForItsRelease() {
        return Optional.ofNullable(releaseLabels);
    }

    public ChecksRule checksRule() {
        return new ChecksRule(ciRuns, skippedPipelinePasses, labelsForItsRelease());
    }

    public VerifyPlan verifyPlan() {
        return new VerifyPlan(ciRuns, quickChecks, verify, nativeBuild);
    }

    public List<PipelineStep> skippedPipelineSteps() {
        return ciRuns ? List.of(PipelineStep.REBASE) : List.of(PipelineStep.REBASE, PipelineStep.CI);
    }
}
