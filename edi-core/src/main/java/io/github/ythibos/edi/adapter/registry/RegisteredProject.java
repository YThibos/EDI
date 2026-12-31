package io.github.ythibos.edi.adapter.registry;

import java.nio.file.Path;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import io.github.ythibos.edi.adapter.home.ClaudeLogins;
import io.github.ythibos.edi.adapter.home.HomeRelativePath;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.branch.BranchKind;
import io.github.ythibos.edi.domain.project.AiScaffolding;
import io.github.ythibos.edi.domain.project.DeliveryMode;
import io.github.ythibos.edi.domain.project.Project;
import io.github.ythibos.edi.domain.project.ProjectKey;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.project.ShipBriefRule;
import io.github.ythibos.edi.domain.publish.DenyListName;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.tracker.TrackerKind;
import io.github.ythibos.edi.domain.worker.LoginName;

@JsonIgnoreProperties(ignoreUnknown = true)
record RegisteredProject(
        String name,
        RegisteredTracker tracker,
        RegisteredForgeEntry forge,
        @JsonProperty("clone") String clonePath,
        String captainCheckout,
        String base,
        String production,
        String delivery,
        List<String> branchKinds,
        Boolean craftRules,
        String aiScaffolding,
        Integer capacity,
        String verify,
        String nativeBuild,
        String quickChecks,
        Boolean largeBuilds,
        Boolean ciRuns,
        Boolean skippedPipelinePasses,
        RegisteredReleaseLabels releaseLabels,
        Boolean endToEnd,
        String validation,
        List<String> shipBriefRules,
        String storyDirectory,
        String login,
        List<String> denyLists) {

    static final String VALIDATED_BY_EDI = "edi";

    Project asProject() {
        return new Project(new ProjectName(name), workKeys());
    }

    ProjectEntry asEntry(Path ediHome, ClaudeLogins logins) {
        requireValidationByEdi();
        Project project = asProject();
        return new ProjectEntry(
                project,
                trackerKind(),
                clonePath == null ? ediHome.resolve("projects").resolve(name) : HomeRelativePath.expanded(clonePath),
                captainCheckout == null ? null : HomeRelativePath.expanded(captainCheckout),
                base == null ? null : new BaseBranch(base),
                production == null ? null : new BaseBranch(production),
                forge == null ? null : forge.asRegisteredForge(),
                delivery == null ? DeliveryMode.DRAFT_REVIEW : DeliveryMode.registryDefault(delivery),
                branchKindsOrAll(),
                Boolean.TRUE.equals(craftRules),
                aiScaffolding == null ? AiScaffolding.ASK : AiScaffolding.named(aiScaffolding),
                capacity,
                commandOrNone(verify),
                commandOrNone(nativeBuild),
                commandOrNone(quickChecks),
                Boolean.TRUE.equals(largeBuilds),
                !Boolean.FALSE.equals(ciRuns),
                Boolean.TRUE.equals(skippedPipelinePasses),
                releaseLabels == null ? null : releaseLabels.asReleaseLabels(),
                Boolean.TRUE.equals(endToEnd),
                Objects.requireNonNullElse(shipBriefRules, List.<String>of()).stream().map(ShipBriefRule::named).toList(),
                directoryOrNone(storyDirectory),
                loginNamedIn(logins),
                Objects.requireNonNullElse(denyLists, List.<String>of()).stream().map(DenyListName::new).distinct().toList());
    }

    void requireValidationByEdi() {
        if (validation == null) {
            throw new Refusal(Rule.CONFIGURATION_VALID, name + " names no validation in the project registry, and every project is validated by"
                    + " edi validate; add the line validation: " + VALIDATED_BY_EDI + " to its entry.");
        }
        if (!VALIDATED_BY_EDI.equals(validation)) {
            throw new Refusal(Rule.CONFIGURATION_VALID, name + " names validation: " + validation + " in the project registry, and every project"
                    + " is validated by edi validate; change that line to validation: " + VALIDATED_BY_EDI + ".");
        }
    }

    private TrackerKind trackerKind() {
        return tracker == null ? TrackerKind.NONE : tracker.trackerKind();
    }

    private ProjectKey workKeys() {
        return tracker == null || tracker.projectKey() == null ? null : new ProjectKey(tracker.projectKey());
    }

    private Set<BranchKind> branchKindsOrAll() {
        if (branchKinds == null || branchKinds.isEmpty()) {
            return EnumSet.allOf(BranchKind.class);
        }
        return branchKinds.stream().map(BranchKind::named).collect(Collectors.toUnmodifiableSet());
    }

    private LoginName loginNamedIn(ClaudeLogins logins) {
        LoginName named = LoginName.orDefault(login);
        if (!logins.names(named)) {
            throw new IllegalArgumentException(name + " runs on the Claude login " + named + ", which the machine profile does not name under claude.logins.");
        }
        return named;
    }

    private static String directoryOrNone(String directory) {
        return directory == null || directory.isBlank() ? null : withoutTrailingSlashes(directory.strip());
    }

    private static String withoutTrailingSlashes(String directory) {
        int end = directory.length();
        while (end > 0 && directory.charAt(end - 1) == '/') {
            end--;
        }
        return directory.substring(0, end);
    }

    private static String commandOrNone(String command) {
        return command == null || command.isBlank() ? null : command.strip();
    }

}
