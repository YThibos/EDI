package io.github.ythibos.edi.adapter.home;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

public final class FileTrees {

    private FileTrees() {
    }

    public static void delete(Path tree) {
        if (!Files.exists(tree, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(tree)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(path);
            }
        } catch (IOException undeletable) {
            throw new UncheckedIOException(undeletable);
        }
    }

    public static void bringInto(Path place, List<Path> trees) throws IOException {
        if (trees.isEmpty() || areOnOneFileSystem(place, trees.getFirst().getParent())) {
            moveInto(place, trees);
        } else {
            copyInto(place, trees);
        }
    }

    private static boolean areOnOneFileSystem(Path place, Path origin) throws IOException {
        return Files.getFileStore(origin).equals(Files.getFileStore(place));
    }

    private static void moveInto(Path place, List<Path> trees) throws IOException {
        List<Path> moved = new ArrayList<>();
        try {
            for (Path tree : trees) {
                Files.move(tree, movedTo(place, tree));
                moved.add(tree);
            }
        } catch (IOException unmoved) {
            for (Path tree : moved) {
                Files.move(movedTo(place, tree), tree);
            }
            throw unmoved;
        }
    }

    private static void copyInto(Path place, List<Path> trees) throws IOException {
        try {
            for (Path tree : trees) {
                copy(tree, movedTo(place, tree));
            }
        } catch (IOException uncopied) {
            trees.forEach(tree -> delete(movedTo(place, tree)));
            throw uncopied;
        }
    }

    private static Path movedTo(Path place, Path tree) {
        return place.resolve(tree.getFileName().toString());
    }

    static void copy(Path tree, Path place) throws IOException {
        try (Stream<Path> paths = Files.walk(tree)) {
            for (Path path : paths.toList()) {
                Files.copy(path, place.resolve(tree.relativize(path)), StandardCopyOption.COPY_ATTRIBUTES, LinkOption.NOFOLLOW_LINKS);
            }
        } catch (UncheckedIOException unreadable) {
            throw unreadable.getCause();
        }
    }
}
