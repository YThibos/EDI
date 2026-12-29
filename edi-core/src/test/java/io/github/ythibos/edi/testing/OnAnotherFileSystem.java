package io.github.ythibos.edi.testing;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.extension.AnnotatedElementContext;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.io.TempDirFactory;

public final class OnAnotherFileSystem implements TempDirFactory {

    private static final Path HELD_IN_MEMORY = Path.of("/dev/shm");

    @Override
    public Path createTempDirectory(AnnotatedElementContext element, ExtensionContext test) throws IOException {
        return Files.isWritable(HELD_IN_MEMORY) ? Files.createTempDirectory(HELD_IN_MEMORY, "edi-") : Files.createTempDirectory("edi-");
    }

    public static boolean holds(Path elsewhere, Path directory) throws IOException {
        return !Files.getFileStore(elsewhere).equals(Files.getFileStore(directory));
    }
}
