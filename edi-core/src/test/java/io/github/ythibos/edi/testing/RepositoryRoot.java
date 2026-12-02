package io.github.ythibos.edi.testing;

import java.nio.file.Path;

public final class RepositoryRoot {

    private RepositoryRoot() {
    }

    public static Path path() {
        return Path.of(System.getProperty("edi.repository.root", "..")).toAbsolutePath().normalize();
    }
}
