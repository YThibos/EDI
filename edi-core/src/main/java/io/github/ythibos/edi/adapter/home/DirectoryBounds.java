package io.github.ythibos.edi.adapter.home;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class DirectoryBounds {

    private DirectoryBounds() {
    }

    public static boolean hold(Path directory, Path file) {
        Path normalised = file.normalize();
        return normalised.startsWith(directory) && !normalised.equals(directory) && holdOnDisk(directory, normalised);
    }

    private static boolean holdOnDisk(Path directory, Path file) {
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
