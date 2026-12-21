package io.github.ythibos.edi.application.worker;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.registry.ProjectEntry;
import io.github.ythibos.edi.adapter.registry.ProjectRegistry;
import io.github.ythibos.edi.domain.guard.WrittenPaths;
import io.github.ythibos.edi.domain.project.ProjectName;

@Component
public class ChangedProjects {

    private final ProjectRegistry registry;

    public ChangedProjects(ProjectRegistry registry) {
        this.registry = registry;
    }

    Set<ProjectName> changedBy(ToolCall call) {
        List<Path> written = filesWrittenBy(call);
        return written.isEmpty() ? Set.of() : registry.entries().stream()
                .filter(entry -> foldersOf(entry).anyMatch(folder -> written.stream().anyMatch(file -> liesIn(file, folder))))
                .map(entry -> entry.project().name())
                .collect(Collectors.toUnmodifiableSet());
    }

    private static List<Path> filesWrittenBy(ToolCall call) {
        if (call.writesAFile()) {
            return List.of(call.file());
        }
        return call.runsAShellCommand()
                ? WrittenPaths.writtenBy(call.command()).stream().flatMap(word -> call.pathOf(word).stream()).toList()
                : List.of();
    }

    private static Stream<Path> foldersOf(ProjectEntry entry) {
        return Stream.of(entry.projectClone(), entry.captainCheckout()).filter(Objects::nonNull);
    }

    private static boolean liesIn(Path file, Path folder) {
        return file.toAbsolutePath().normalize().startsWith(folder.toAbsolutePath().normalize()) || RealPaths.of(file).startsWith(RealPaths.of(folder));
    }
}
