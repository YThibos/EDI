package io.github.ythibos.edi.adapter.speech;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@Tag("adapter")
class PulseAudioClientTest {

    @TempDir
    private Path machine;

    @Test
    void findsThePlayerInAnyDirectoryOfTheSearchPath() throws IOException {
        Path bin = Files.createDirectories(machine.resolve("bin"));
        Files.createFile(bin.resolve("pacat"), PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));

        assertThat(new PulseAudioClient(machine.resolve("sbin") + ":" + bin).isInstalled()).isTrue();
    }

    @Test
    void findsNoPlayerThatIsMissingOrCannotRun() throws IOException {
        Path bin = Files.createDirectories(machine.resolve("bin"));
        Files.createFile(bin.resolve("pacat"), PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));

        assertThat(new PulseAudioClient(bin.toString()).isInstalled()).isFalse();
        assertThat(new PulseAudioClient(machine.resolve("sbin").toString()).isInstalled()).isFalse();
        assertThat(new PulseAudioClient("").isInstalled()).isFalse();
    }
}
