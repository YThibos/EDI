package io.github.ythibos.edi.testing;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;

public final class UndeletableCopy {

    private static final String KEPT = ".git/kept";

    private final Path copy;

    private UndeletableCopy(Path copy) {
        this.copy = copy;
    }

    public static UndeletableCopy of(FixtureRepository repository) throws IOException {
        UndeletableCopy undeletable = new UndeletableCopy(repository.root());
        Files.writeString(Files.createDirectories(undeletable.copy.resolve(KEPT)).resolve("file"), "kept\n");
        undeletable.permit(undeletable.copy, "r-xr-x---");
        return undeletable;
    }

    public void letGo() throws IOException {
        permit(copy.resolveSibling("." + copy.getFileName() + ".retired"), "rwxr-x---");
    }

    private void permit(Path place, String permissions) throws IOException {
        Files.setPosixFilePermissions(place.resolve(KEPT), PosixFilePermissions.fromString(permissions));
    }
}
