package io.github.ythibos.edi.adapter.visor;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.domain.visor.Visor;

@Component
public class VisorFile {

    private final Path file;

    public VisorFile(EdiHome home) {
        this.file = home.visorState();
    }

    public void show(Visor visor) {
        String wanted = visor.word() + "\n";
        try {
            if (!holds(wanted)) {
                replaceWith(wanted);
            }
        } catch (IOException unwritable) {
            throw new UncheckedIOException(unwritable);
        }
    }

    private boolean holds(String wanted) throws IOException {
        return Files.isRegularFile(file) && Files.readString(file, StandardCharsets.UTF_8).equals(wanted);
    }

    private void replaceWith(String wanted) throws IOException {
        Files.createDirectories(file.getParent());
        Path written = Files.createTempFile(file.getParent(), file.getFileName() + "-", ".tmp");
        try {
            Files.writeString(written, wanted, StandardCharsets.UTF_8);
            Files.move(written, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(written);
        }
    }
}
