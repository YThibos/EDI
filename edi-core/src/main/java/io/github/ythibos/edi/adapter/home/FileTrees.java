package io.github.ythibos.edi.adapter.home;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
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

    public static void moveInto(Path place, List<Path> trees) throws IOException {
        if (trees.isEmpty() || Files.getFileStore(trees.getFirst().getParent()).equals(Files.getFileStore(place))) {
            for (Path tree : trees) {
                Files.move(tree, movedTo(place, tree));
            }
        } else {
            copyInto(place, trees);
            trees.forEach(FileTrees::delete);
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
        }
    }
}
