package io.github.ythibos.edi.application.worker;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.adapter.home.InvalidConfiguration;
import io.github.ythibos.edi.adapter.home.WorkersRoot;
import io.github.ythibos.edi.adapter.registry.ProjectEntry;
import io.github.ythibos.edi.adapter.registry.ProjectRegistry;
import io.github.ythibos.edi.adapter.registry.UnreadableRegistry;
import io.github.ythibos.edi.adapter.store.PrimaryTaskStore;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.application.authority.CaptainsWordEvidence;
import io.github.ythibos.edi.domain.authority.CallingSession;
import io.github.ythibos.edi.domain.guard.ChangedPlace;
import io.github.ythibos.edi.domain.guard.ChangedPlace.IsolatedCopy;
import io.github.ythibos.edi.domain.guard.ChangedPlace.ProjectFolder;
import io.github.ythibos.edi.domain.guard.GuardRefusal;
import io.github.ythibos.edi.domain.guard.ProjectChanges;
import io.github.ythibos.edi.domain.guard.UntraceablePaths;
import io.github.ythibos.edi.domain.guard.WrittenPaths;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.task.TaskId;

@Component
public class PrimaryProjectChanges {

    private final EdiHome home;
    private final WorkersRoot workersRoot;
    private final ProjectRegistry registry;
    private final TaskStore tasks;
    private final PrimaryTaskStore primaryTasks;
    private final CaptainsWordEvidence captainsWord;
    private final TransactionTemplate transaction;

    public PrimaryProjectChanges(EdiHome home, WorkersRoot workersRoot, ProjectRegistry registry, TaskStore tasks, PrimaryTaskStore primaryTasks, CaptainsWordEvidence captainsWord,
            TransactionTemplate transaction) {
        this.home = home;
        this.workersRoot = workersRoot;
        this.registry = registry;
        this.tasks = tasks;
        this.primaryTasks = primaryTasks;
        this.captainsWord = captainsWord;
        this.transaction = transaction;
    }

    public Optional<ProjectChange> of(ToolCall call, CallingSession calling) {
        Set<ChangedPlace> changed = placesChangedBy(call);
        return changed.isEmpty() ? Optional.empty() : Optional.of(new ProjectChange(ProjectChanges.refusalFor(changed), taskDoneItselfIn(changed, calling)));
    }

    private Set<ChangedPlace> placesChangedBy(ToolCall call) {
        List<Path> written = filesWrittenBy(call);
        if (written.isEmpty()) {
            return Set.of();
        }
        List<ProjectEntry> projects = registeredProjects();
        return written.stream().flatMap(file -> placeHolding(file, projects).stream()).collect(Collectors.toUnmodifiableSet());
    }

    private List<Path> filesWrittenBy(ToolCall call) {
        if (call.writesAFile()) {
            return List.of(call.file());
        }
        if (!call.runsAShellCommand()) {
            return List.of();
        }
        ShellWordPaths paths = ShellWordPaths.of(call, home.root());
        return WrittenPaths.writtenBy(call.command()).stream().flatMap(word -> pathsOf(word, call, paths)).toList();
    }

    private static Stream<Path> pathsOf(String word, ToolCall call, ShellWordPaths paths) {
        try {
            List<String> expanded = paths.pathsOf(word);
            return expanded.isEmpty() ? call.pathOf(word).stream() : expanded.stream().map(Path::of);
        } catch (UntraceablePaths untraceable) {
            return call.pathOf(word).stream();
        }
    }

    private List<ProjectEntry> registeredProjects() {
        try {
            return registry.entries();
        } catch (UnreadableRegistry | InvalidConfiguration unreadable) {
            return List.of();
        }
    }

    private Optional<ChangedPlace> placeHolding(Path file, List<ProjectEntry> projects) {
        return copyHolding(file).or(() -> projectFolderHolding(file, projects));
    }

    private Optional<ChangedPlace> copyHolding(Path file) {
        return within(file, workersRoot.copies()).flatMap(inside -> projectNamed(inside.getName(0).toString()).map(project -> copyOrFolder(project, inside)));
    }

    private static Optional<Path> within(Path file, Path folder) {
        Path written = file.toAbsolutePath().normalize();
        Path writtenFolder = folder.toAbsolutePath().normalize();
        if (written.startsWith(writtenFolder)) {
            return Optional.of(writtenFolder.relativize(written));
        }
        Path real = RealPaths.of(file);
        Path realFolder = RealPaths.of(folder);
        return real.startsWith(realFolder) ? Optional.of(realFolder.relativize(real)) : Optional.empty();
    }

    private static Optional<ProjectName> projectNamed(String folder) {
        return ProjectName.isRegistryName(folder) ? Optional.of(new ProjectName(folder)) : Optional.empty();
    }

    private static ChangedPlace copyOrFolder(ProjectName project, Path inside) {
        String task = inside.getNameCount() > 1 ? inside.getName(1).toString() : "";
        return TaskId.isWritten(task) ? new IsolatedCopy(project, new TaskId(task)) : new ProjectFolder(project);
    }

    private static Optional<ChangedPlace> projectFolderHolding(Path file, List<ProjectEntry> projects) {
        return projects.stream().filter(entry -> foldersOf(entry).anyMatch(folder -> within(file, folder).isPresent())).findFirst()
                .map(entry -> new ProjectFolder(entry.project().name()));
    }

    private static Stream<Path> foldersOf(ProjectEntry entry) {
        return Stream.of(entry.projectClone(), entry.captainCheckout()).filter(Objects::nonNull);
    }

    private Optional<TaskId> taskDoneItselfIn(Set<ChangedPlace> changed, CallingSession calling) {
        if (changed.size() != 1 || !(changed.iterator().next() instanceof IsolatedCopy copy)) {
            return Optional.empty();
        }
        TaskId task = copy.task();
        return isTakenAndUnderWay(task) && captainsWord.saidToDoItself(calling, task).isPresent() ? Optional.of(task) : Optional.empty();
    }

    private boolean isTakenAndUnderWay(TaskId task) {
        return Boolean.TRUE.equals(transaction.execute(_ -> primaryTasks.holds(task) && tasks.get(task).stage().isOngoing()));
    }

    public record ProjectChange(GuardRefusal refusal, Optional<TaskId> doneItself) {

        public boolean isAllowed() {
            return doneItself.isPresent();
        }
    }
}
