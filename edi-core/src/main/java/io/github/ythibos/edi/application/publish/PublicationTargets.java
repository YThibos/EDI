package io.github.ythibos.edi.application.publish;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;

import io.github.ythibos.edi.adapter.git.Git;
import io.github.ythibos.edi.adapter.git.WorkersCopies;
import io.github.ythibos.edi.adapter.git.WorkersCopy;
import io.github.ythibos.edi.adapter.home.MachineProfile;
import io.github.ythibos.edi.adapter.home.WorkersRoot;
import io.github.ythibos.edi.adapter.registry.ProjectEntry;
import io.github.ythibos.edi.adapter.registry.ProjectRegistry;
import io.github.ythibos.edi.application.delivery.Forges;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.delivery.RegisteredForge;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.publish.DeniedTerm;
import io.github.ythibos.edi.domain.publish.OutgoingChanges;
import io.github.ythibos.edi.domain.publish.OwnNames;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.task.TaskId;

@Service
public class PublicationTargets {

    private static final int PROJECT_AND_TASK = 2;

    private final WorkersRoot workersRoot;
    private final Git git;
    private final WorkersCopies copies;
    private final ProjectRegistry registry;
    private final MachineProfile machine;
    private final Forges forges;

    public PublicationTargets(WorkersRoot workersRoot, Git git, WorkersCopies copies, ProjectRegistry registry, MachineProfile machine, Forges forges) {
        this.workersRoot = workersRoot;
        this.git = git;
        this.copies = copies;
        this.registry = registry;
        this.machine = machine;
        this.forges = forges;
    }

    public void requireRegistered(Path repository, String remoteUrl, OutgoingChanges changes) {
        projectClonedTo(repository).ifPresent(project -> {
            RegisteredForge forge = project.requireForge();
            forge.requirePublicationAt(remoteUrl);
            requireTheWorkflowScope(forge, changes);
        });
    }

    public void requireCheckable(Path repository, Optional<TaskId> workersOwnTask) {
        Path real = realPathOf(repository);
        ProjectName project = projectWithACopyAt(real).or(() -> projectWithItsCloneAt(real))
                .orElseThrow(() -> new Refusal(Rule.CHECKABLE_TARGET, "The publish check runs only in a registered project's clone"
                        + " or a task's isolated copy under " + workersRoot.copies() + ", and " + repository + " is neither."));
        workersOwnTask.map(task -> workersRoot.copyOf(project, task)).filter(ownCopy -> !realPathOf(ownCopy).equals(real)).ifPresent(ownCopy -> {
            throw new Refusal(Rule.CHECKABLE_TARGET, "A worker runs the publish check only in its own isolated copy, " + ownCopy + ", and "
                    + repository + " is not it.");
        });
    }

    Optional<WorkersCopy> copyAt(Path repository) {
        Path real = realPathOf(repository);
        return projectWithACopyAt(real).map(registry::entryOf).map(project -> copyMadeFor(project, real));
    }

    public OwnNames ownNamesOf(Path repository) {
        return projectClonedTo(repository).map(this::ownNamesOf).orElseGet(OwnNames::none);
    }

    public boolean publishesToAProjectsReaders(Path repository) {
        return projectClonedTo(repository)
                .filter(project -> !project.project().name().isEdiItself())
                .isPresent();
    }

    private Optional<ProjectName> projectWithACopyAt(Path real) {
        Path everyCopy = realPathOf(workersRoot.copies());
        if (!real.startsWith(everyCopy) || everyCopy.relativize(real).getNameCount() != PROJECT_AND_TASK) {
            return Optional.empty();
        }
        String project = everyCopy.relativize(real).getName(0).toString();
        return registry.entries().stream().map(entry -> entry.project().name()).filter(name -> name.value().equals(project)).findFirst();
    }

    private WorkersCopy copyMadeFor(ProjectEntry project, Path real) {
        return workersRoot.copiesOf(project.project().name()).stream().map(PublicationTargets::realPathOf).filter(real::equals).findFirst()
                .map(copy -> new WorkersCopy(project.projectClone(), copy, new TaskId(copy.getFileName().toString()), branchCheckedOutIn(copy)))
                .orElseThrow(() -> new Refusal(Rule.CHECKABLE_TARGET, real + " holds no isolated copy, so there are no commits to check."));
    }

    private BranchName branchCheckedOutIn(Path copy) {
        String branch = copies.branchCheckedOutIn(copy).orElse("no branch");
        try {
            return BranchName.parse(branch);
        } catch (IllegalArgumentException notATasksBranch) {
            throw new Refusal(Rule.CHECKABLE_TARGET, copy + " has " + branch + " checked out, not its task's branch, so nothing says which commits go out.");
        }
    }

    private Optional<ProjectName> projectWithItsCloneAt(Path real) {
        return registry.entries().stream().filter(project -> realPathOf(project.projectClone()).equals(real)).map(entry -> entry.project().name()).findFirst();
    }

    private void requireTheWorkflowScope(RegisteredForge forge, OutgoingChanges changes) {
        if (forge.takesWorkflowChangesIn(changes) && !forges.serving(forge).mayChangeWorkflows(forge)) {
            throw new Refusal(Rule.WORKFLOW_SCOPE, "The push changes " + forge.repository().host() + " workflows, which needs the workflow scope on "
                    + forge.account()
                    + "; the captain grants it with gh auth refresh --hostname " + forge.repository().host() + " --user " + forge.account()
                    + " --scopes workflow.");
        }
    }

    private Optional<ProjectEntry> projectClonedTo(Path repository) {
        Path clone = realPathOf(git.topLevel(repository));
        return registry.entries().stream().filter(project -> realPathOf(project.projectClone()).equals(clone)).findFirst();
    }

    private OwnNames ownNamesOf(ProjectEntry project) {
        return new OwnNames(Stream.of(forgeNamesOf(project), trackerNamesOf(project), theHarnessWhereItIsTheProject(project)).flatMap(Function.identity())
                .collect(Collectors.toSet()));
    }

    private static Stream<String> forgeNamesOf(ProjectEntry project) {
        return Stream.ofNullable(project.forge()).flatMap(forge -> forge.identifyingNames().stream());
    }

    private Stream<String> trackerNamesOf(ProjectEntry project) {
        return project.tracker().isExternal() ? machine.tracker().identifyingNames().stream() : Stream.empty();
    }

    private static Stream<String> theHarnessWhereItIsTheProject(ProjectEntry project) {
        return project.project().name().isEdiItself() ? Stream.of(DeniedTerm.THE_HARNESS) : Stream.empty();
    }

    private static Path realPathOf(Path path) {
        try {
            return path.toRealPath();
        } catch (IOException absent) {
            return path.toAbsolutePath().normalize();
        }
    }
}
