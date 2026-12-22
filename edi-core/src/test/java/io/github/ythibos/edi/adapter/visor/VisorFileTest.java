package io.github.ythibos.edi.adapter.visor;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.domain.visor.Visor;

@Tag("adapter")
class VisorFileTest {

    private static final FileTime LONG_AGO = FileTime.from(Instant.parse("2026-01-01T00:00:00Z"));

    @TempDir
    private Path home;

    @Test
    void holdsExactlyOneWordAndANewlineInTheStateFolder() throws IOException {
        VisorFile visor = new VisorFile(new EdiHome(home));

        visor.show(Visor.QUESTION);

        assertThat(Files.readString(home.resolve("state/visor"))).isEqualTo("question\n");
    }

    @Test
    void replacesTheWordWhenTheVisorChangesAndLeavesNoTemporaryFileBehind() throws IOException {
        VisorFile visor = new VisorFile(new EdiHome(home));

        visor.show(Visor.IDLE);
        visor.show(Visor.WORKING);

        assertThat(Files.readString(home.resolve("state/visor"))).isEqualTo("working\n");
        assertThat(filesIn(home.resolve("state"))).containsExactly("visor");
    }

    @Test
    void doesNotRewriteTheFileWhileTheWordStaysTheSame() throws IOException {
        VisorFile visor = new VisorFile(new EdiHome(home));
        visor.show(Visor.WORKING);
        Files.setLastModifiedTime(home.resolve("state/visor"), LONG_AGO);

        visor.show(Visor.WORKING);

        assertThat(Files.getLastModifiedTime(home.resolve("state/visor"))).isEqualTo(LONG_AGO);
    }

    @Test
    void writesTheWordAgainWhenTheFileWasRemoved() throws IOException {
        VisorFile visor = new VisorFile(new EdiHome(home));
        visor.show(Visor.IDLE);
        Files.delete(home.resolve("state/visor"));

        visor.show(Visor.IDLE);

        assertThat(Files.readString(home.resolve("state/visor"))).isEqualTo("idle\n");
    }

    @Test
    void writesTheWordAgainWhenTheFileHoldsSomethingElse() throws IOException {
        VisorFile visor = new VisorFile(new EdiHome(home));
        visor.show(Visor.IDLE);
        Files.writeString(home.resolve("state/visor"), "wor");

        visor.show(Visor.IDLE);

        assertThat(Files.readString(home.resolve("state/visor"))).isEqualTo("idle\n");
    }

    private static List<String> filesIn(Path folder) throws IOException {
        try (Stream<Path> files = Files.list(folder)) {
            return files.map(file -> file.getFileName().toString()).toList();
        }
    }
}
