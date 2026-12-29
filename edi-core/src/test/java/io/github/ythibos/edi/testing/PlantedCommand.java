package io.github.ythibos.edi.testing;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;

public final class PlantedCommand {

    private static final List<String> SETTINGS_THAT_NAME_A_PROGRAM = List.of("core.fsmonitor", "core.sshCommand", "core.askPass", "core.pager", "core.editor",
            "core.alternateRefsCommand", "uploadpack.packObjectsHook", "diff.external", "filter.planted.clean", "filter.planted.smudge", "gpg.program",
            "credential.helper");
    private static final List<String> HOOKS = List.of("reference-transaction", "post-checkout", "post-index-change", "pre-auto-gc");

    private final Path proof;

    private PlantedCommand(Path proof) {
        this.proof = proof;
    }

    public static PlantedCommand in(FixtureRepository copy, Path directory) throws IOException {
        Files.createDirectories(directory);
        PlantedCommand planted = new PlantedCommand(directory.resolve("ran"));
        Path program = planted.programIn(directory);
        for (String setting : SETTINGS_THAT_NAME_A_PROGRAM) {
            copy.configure(setting, program.toString());
        }
        Path hooks = Files.createDirectories(directory.resolve("hooks"));
        for (String hook : HOOKS) {
            Files.copy(program, hooks.resolve(hook));
        }
        copy.configure("core.hooksPath", hooks.toString());
        Files.writeString(copy.root().resolve(".gitattributes"), "* filter=planted\n");
        planted.forgetThatItRan();
        return planted;
    }

    public boolean ran() {
        return Files.exists(proof);
    }

    public void forgetThatItRan() throws IOException {
        Files.deleteIfExists(proof);
    }

    private Path programIn(Path directory) throws IOException {
        Path program = Files.writeString(directory.resolve("planted"), "#!/bin/sh\ntouch '" + proof + "'\n");
        return Files.setPosixFilePermissions(program, PosixFilePermissions.fromString("rwxr-xr-x"));
    }
}
