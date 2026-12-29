package io.github.ythibos.edi.adapter.home;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.stream.Stream;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.rule.Rule;

public final class TaskDirectories {

    private static final String ARRIVING = ".tasks.arriving";
    private static final String MOVED = "tasks.moved";
    private static final int IN_A_TASK_DIRECTORY = 2;

    private final Path inTheHome;
    private final Path inTheRoot;

    public TaskDirectories(EdiHome home, WorkersRoot workersRoot) {
        this.inTheHome = home.taskDirectories();
        this.inTheRoot = workersRoot.taskDirectories();
    }

    public void moveToTheWorkersRoot() {
        try {
            Path held = whereTheyLie();
            if (!isTheRoots(held)) {
                bring(held);
            }
            FileTrees.delete(inTheHome.resolveSibling(MOVED));
        } catch (IOException immovable) {
            throw new UncheckedIOException(immovable);
        }
    }

    public List<Path> formerCopies() {
        try {
            Path held = whereTheyLie();
            return Files.isSymbolicLink(inTheHome) && !isTheRoots(held) ? List.of(held.resolveSibling(WorkersRoot.COPIES)) : List.of();
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }

    private Path whereTheyLie() throws IOException {
        return Files.isSymbolicLink(inTheHome) ? inTheHome.resolveSibling(Files.readSymbolicLink(inTheHome)) : inTheHome;
    }

    private boolean isTheRoots(Path held) throws IOException {
        return Files.isDirectory(inTheRoot) && Files.exists(held) && Files.isSameFile(held, inTheRoot);
    }

    private void bring(Path held) throws IOException {
        if (holdsNothing(held)) {
            Files.createDirectories(inTheRoot);
            Files.deleteIfExists(held);
        } else {
            requireNoOthersIn(held);
            keepWhatTheirLinksName(held);
            Files.deleteIfExists(inTheRoot);
            move(held);
        }
        linkFromTheHome();
    }

    private static boolean holdsNothing(Path directory) throws IOException {
        if (!Files.isDirectory(directory)) {
            return true;
        }
        try (Stream<Path> held = Files.list(directory)) {
            return held.findAny().isEmpty();
        }
    }

    private void requireNoOthersIn(Path held) throws IOException {
        if (!holdsNothing(inTheRoot)) {
            throw new Refusal(Rule.ISOLATED_COPY, "Both " + held + " and " + inTheRoot + " hold task directories, and I cannot tell which are current;"
                    + " keep the ones you need in " + inTheRoot + ", move the other directory away and start the core again.");
        }
    }

    private static void keepWhatTheirLinksName(Path held) throws IOException {
        try (Stream<Path> entries = Files.walk(held, IN_A_TASK_DIRECTORY)) {
            for (Path link : entries.filter(Files::isSymbolicLink).toList()) {
                keepWhatItNames(link, held);
            }
        }
    }

    private static void keepWhatItNames(Path link, Path held) throws IOException {
        Path written = Files.readSymbolicLink(link);
        Path named = link.resolveSibling(written).toAbsolutePath().normalize();
        if (!written.isAbsolute() && !named.startsWith(held.toAbsolutePath().normalize())) {
            Files.delete(link);
            Files.createSymbolicLink(link, named);
        }
    }

    private void move(Path held) throws IOException {
        try {
            Files.move(held, inTheRoot, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException onAnotherFileSystem) {
            copyAcross(held);
        }
    }

    private void copyAcross(Path held) throws IOException {
        Path arriving = inTheRoot.resolveSibling(ARRIVING);
        FileTrees.delete(arriving);
        FileTrees.copy(held, arriving);
        Files.move(arriving, inTheRoot, StandardCopyOption.ATOMIC_MOVE);
        Files.move(held, held.resolveSibling(MOVED), StandardCopyOption.ATOMIC_MOVE);
        FileTrees.delete(held.resolveSibling(MOVED));
    }

    private void linkFromTheHome() throws IOException {
        Files.createDirectories(inTheHome.getParent());
        Files.deleteIfExists(inTheHome);
        Files.createSymbolicLink(inTheHome, inTheRoot);
    }
}
