package io.github.ythibos.edi.adapter.home;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@Tag("adapter")
class DirectoryBoundsTest {

    @TempDir
    private Path parent;

    @Test
    void holdAFileBelowTheDirectoryWhetherItExistsOrNot() throws IOException {
        Path directory = Files.createDirectories(parent.resolve("harbour"));
        Path lamp = Files.writeString(directory.resolve("lamp.txt"), "lit");

        assertThat(DirectoryBounds.hold(directory, lamp)).isTrue();
        assertThat(DirectoryBounds.hold(directory, directory.resolve("pier/none.txt"))).isTrue();
    }

    @Test
    void holdNeitherTheDirectoryItselfNorAPathThatClimbsOutOfIt() throws IOException {
        Path directory = Files.createDirectories(parent.resolve("harbour"));

        assertThat(DirectoryBounds.hold(directory, directory)).isFalse();
        assertThat(DirectoryBounds.hold(directory, directory.resolve("pier/.."))).isFalse();
        assertThat(DirectoryBounds.hold(directory, directory.resolve("../elsewhere.txt"))).isFalse();
    }

    @Test
    void holdNoFileThatALinkLeadsToOutsideTheDirectory() throws IOException {
        Path directory = Files.createDirectories(parent.resolve("harbour"));
        Path outside = Files.writeString(parent.resolve("outside.txt"), "not for the harbour");
        Path link = Files.createSymbolicLink(directory.resolve("shortcut.txt"), outside);

        assertThat(DirectoryBounds.hold(directory, link)).isFalse();
    }

    @Test
    void holdNoFileThatAStepBackFromALinkLeadsToOutsideTheDirectory() throws IOException {
        Path directory = Files.createDirectories(parent.resolve("harbour"));
        Path elsewhere = Files.createDirectories(parent.resolve("elsewhere/pier"));
        Files.writeString(parent.resolve("elsewhere/secret.txt"), "not for the harbour");
        Path link = Files.createSymbolicLink(directory.resolve("link"), elsewhere);

        assertThat(DirectoryBounds.hold(directory, link.resolve("../secret.txt"))).isFalse();
    }
}
