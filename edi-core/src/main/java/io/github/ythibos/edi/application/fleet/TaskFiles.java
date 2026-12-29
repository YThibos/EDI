package io.github.ythibos.edi.application.fleet;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import org.springframework.stereotype.Service;

import io.github.ythibos.edi.adapter.home.WorkersRoot;
import io.github.ythibos.edi.domain.task.TaskId;

@Service
public class TaskFiles {

    private final WorkersRoot workersRoot;

    public TaskFiles(WorkersRoot workersRoot) {
        this.workersRoot = workersRoot;
    }

    public Optional<Path> fileOf(TaskId task, String written) {
        Path directory = directoryOf(task);
        Path file = directory.resolve(written).normalize();
        return staysInside(directory, file) ? Optional.of(file) : Optional.empty();
    }

    public Optional<String> pathInTheDirectoryOf(TaskId task, Path onTheMachine) {
        Path directory = directoryOf(task);
        Path file = onTheMachine.toAbsolutePath().normalize();
        return staysInside(directory, file) ? Optional.of(directory.relativize(file).toString()) : Optional.empty();
    }

    private Path directoryOf(TaskId task) {
        return workersRoot.taskDirectory(task).toAbsolutePath().normalize();
    }

    private static boolean staysInside(Path directory, Path file) {
        return file.startsWith(directory) && !file.equals(directory) && staysInsideOnDisk(directory, file);
    }

    private static boolean staysInsideOnDisk(Path directory, Path file) {
        if (!Files.exists(file)) {
            return true;
        }
        try {
            return file.toRealPath().startsWith(directory.toRealPath());
        } catch (IOException unreadable) {
            return false;
        }
    }
}
