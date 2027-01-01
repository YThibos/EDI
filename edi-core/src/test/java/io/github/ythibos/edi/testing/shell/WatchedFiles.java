package io.github.ythibos.edi.testing.shell;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.PosixFilePermission;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.NavigableSet;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;

import io.github.ythibos.edi.testing.StandInScripts;

final class WatchedFiles {

    private static final String NOTHING = "";

    private final List<Path> directories = new ArrayList<>();
    private Laying laying = () -> { };
    private Map<Path, Seen> laidOut;

    void watch(Path directory) {
        directories.add(directory);
    }

    void areLaidOutBy(Laying itsLaying) {
        laying = itsLaying;
    }

    void putBackOnceChanged() throws IOException {
        if (laidOut == null) {
            for (Path directory : directories) {
                empty(directory);
            }
            laying.layOut();
            laidOut = seen();
        } else {
            putBack(changes().navigableKeySet());
        }
    }

    private void putBack(NavigableSet<Path> changed) throws IOException {
        for (Path file : changed.descendingSet()) {
            Files.deleteIfExists(file);
        }
        for (Path file : changed) {
            if (laidOut.containsKey(file)) {
                laidOut.get(file).putBackAt(file);
            }
        }
    }

    NavigableMap<Path, String> changes() throws IOException {
        Map<Path, Seen> now = seen();
        NavigableMap<Path, String> changes = new TreeMap<>();
        now.forEach((file, seen) -> {
            if (!seen.equals(laidOut.get(file))) {
                changes.put(file, seen.content());
            }
        });
        laidOut.keySet().stream().filter(file -> !now.containsKey(file)).forEach(file -> changes.put(file, NOTHING));
        return changes;
    }

    private Map<Path, Seen> seen() throws IOException {
        Map<Path, Seen> seen = new TreeMap<>();
        for (Path directory : directories) {
            for (Path file : everythingIn(directory)) {
                seen.put(file, Seen.at(file));
            }
        }
        return seen;
    }

    static void empty(Path directory) throws IOException {
        Files.createDirectories(directory);
        for (Path file : everythingIn(directory).stream().sorted(Comparator.reverseOrder()).toList()) {
            if (!file.equals(directory)) {
                Files.delete(file);
            }
        }
    }

    private static List<Path> everythingIn(Path directory) throws IOException {
        try (Stream<Path> files = Files.walk(directory)) {
            return files.toList();
        }
    }

    private record Seen(boolean directory, FileTime modified, Set<PosixFilePermission> permissions, String content) {

        private static final FileTime ANY_TIME = FileTime.fromMillis(0);

        static Seen at(Path file) throws IOException {
            if (Files.isDirectory(file, LinkOption.NOFOLLOW_LINKS)) {
                return new Seen(true, ANY_TIME, Set.of(), NOTHING);
            }
            boolean readable = Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS);
            return new Seen(false, Files.getLastModifiedTime(file, LinkOption.NOFOLLOW_LINKS),
                    Files.getPosixFilePermissions(file, LinkOption.NOFOLLOW_LINKS),
                    readable ? Files.readString(file, StandardCharsets.ISO_8859_1) : NOTHING);
        }

        void putBackAt(Path file) throws IOException {
            if (directory) {
                Files.createDirectories(file);
                return;
            }
            if (permissions.contains(PosixFilePermission.OWNER_EXECUTE)) {
                StandInScripts.installed(file, content.getBytes(StandardCharsets.ISO_8859_1));
            } else {
                Files.writeString(file, content, StandardCharsets.ISO_8859_1);
            }
            Files.setPosixFilePermissions(file, permissions);
            Files.setLastModifiedTime(file, modified);
        }
    }
}
