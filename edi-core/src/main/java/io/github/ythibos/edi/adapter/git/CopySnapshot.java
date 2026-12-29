package io.github.ythibos.edi.adapter.git;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import io.github.ythibos.edi.adapter.home.FileTrees;
import io.github.ythibos.edi.adapter.process.ProgramFailure;
import io.github.ythibos.edi.adapter.process.ProgramRun;

final class CopySnapshot implements AutoCloseable {

    private static final String SNAPSHOTS = "edi-snapshots";
    private static final String GIT_ENTRY = ".git";
    private static final String IGNORE_RULES = ".gitignore";
    private static final String NUL = "\0";
    private static final String DIRECTORY_MARK = "/";
    private static final int NONE_IGNORED = 1;

    private final Git git;
    private final WorkersCopy copy;
    private final Path place;
    private final Path files;
    private final List<String> nestedRepositories = new ArrayList<>();

    private CopySnapshot(Git git, WorkersCopy copy, Path place) {
        this.git = git;
        this.copy = copy;
        this.place = place;
        this.files = place.resolve("files");
    }

    static CopySnapshot of(Git git, WorkersCopy copy, String head) {
        try {
            Path place = Files.createTempDirectory(Files.createDirectories(snapshotsOf(git, copy)), "snapshot-");
            CopySnapshot snapshot = new CopySnapshot(git, copy, place);
            snapshot.takenAt(head);
            return snapshot;
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }

    static void deleteEveryOneOf(Git git, WorkersCopy copy) {
        FileTrees.delete(snapshotsOf(git, copy));
    }

    private static Path snapshotsOf(Git git, WorkersCopy copy) {
        return git.commonDirectory(copy.projectClone()).resolve(SNAPSHOTS).resolve(copy.task().toString());
    }

    UncommittedWork uncommittedWork() {
        String listed = inTheSnapshot("ls-files", "-z", "--modified", "--deleted", "--others", "--exclude-standard").outputOfSuccess();
        return new UncommittedWork(Git.nulSeparated(listed).stream().sorted().toList(), nestedRepositories.stream().sorted().toList());
    }

    @Override
    public void close() {
        FileTrees.delete(place);
    }

    private void takenAt(String head) {
        try {
            Files.createDirectory(files);
            inTheSnapshot("read-tree", head).outputOfSuccess();
            List<Path> level = List.of(Path.of(""));
            while (!level.isEmpty()) {
                level = copiedLevel(level);
            }
        } catch (IOException | RuntimeException unreadable) {
            close();
            throw unreadable instanceof RuntimeException failure ? failure
                    : new ProgramFailure("The isolated copy " + copy.directory() + " could not be read: " + unreadable.getMessage(), unreadable);
        }
    }

    private List<Path> copiedLevel(List<Path> directories) throws IOException {
        List<Path> entries = new ArrayList<>();
        for (Path directory : directories) {
            entries.addAll(entriesOf(directory));
        }
        for (Path entry : entries) {
            prepared(entry);
        }
        Set<String> ignored = ignoredAmong(entries);
        List<Path> kept = entries.stream().filter(entry -> !ignored.contains(entry.toString())).toList();
        List<Path> deeper = new ArrayList<>();
        for (Path entry : kept) {
            if (isADirectory(entry)) {
                deeper.addAll(enteredUnlessARepository(entry));
            } else {
                copied(entry);
            }
        }
        return deeper;
    }

    private List<Path> entriesOf(Path directory) throws IOException {
        try (Stream<Path> listed = Files.list(copy.directory().resolve(directory))) {
            return listed.map(entry -> directory.resolve(entry.getFileName())).filter(entry -> !entry.endsWith(GIT_ENTRY)).toList();
        }
    }

    private void prepared(Path entry) throws IOException {
        if (isADirectory(entry)) {
            Files.createDirectories(files.resolve(entry));
        } else if (entry.endsWith(IGNORE_RULES)) {
            copied(entry);
        }
    }

    private Set<String> ignoredAmong(List<Path> entries) {
        if (entries.isEmpty()) {
            return Set.of();
        }
        String asked = entries.stream().map(Path::toString).collect(Collectors.joining(NUL, "", NUL));
        ProgramRun answered = git.withInput(files, asked, settings(), arguments("check-ignore", "-z", "--stdin"));
        return answered.exitCode() == NONE_IGNORED ? Set.of() : Git.nulSeparated(answered.outputOfSuccess());
    }

    private List<Path> enteredUnlessARepository(Path directory) {
        if (Files.exists(copy.directory().resolve(directory).resolve(GIT_ENTRY), LinkOption.NOFOLLOW_LINKS)) {
            nestedRepositories.add(directory + DIRECTORY_MARK);
            return List.of();
        }
        return List.of(directory);
    }

    private void copied(Path entry) throws IOException {
        Path source = copy.directory().resolve(entry);
        if (Files.isSymbolicLink(source) || Files.isRegularFile(source, LinkOption.NOFOLLOW_LINKS)) {
            Files.copy(source, files.resolve(entry), LinkOption.NOFOLLOW_LINKS, StandardCopyOption.COPY_ATTRIBUTES, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private boolean isADirectory(Path entry) {
        return Files.isDirectory(copy.directory().resolve(entry), LinkOption.NOFOLLOW_LINKS);
    }

    private ProgramRun inTheSnapshot(String... arguments) {
        return git.withVariables(files, settings(), arguments(arguments));
    }

    private Map<String, String> settings() {
        return Map.of("GIT_INDEX_FILE", place.resolve("index").toString());
    }

    private String[] arguments(String... arguments) {
        return Stream.concat(Stream.of("-c", "core.fsmonitor=false", "-c", "core.untrackedCache=false", "--git-dir=" + git.commonDirectory(copy.projectClone()),
                "--work-tree=" + files), Stream.of(arguments)).toArray(String[]::new);
    }
}
