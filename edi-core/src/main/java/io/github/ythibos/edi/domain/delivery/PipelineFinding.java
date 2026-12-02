package io.github.ythibos.edi.domain.delivery;

import java.util.Optional;

public record PipelineFinding(String severity, String file, Integer line, String description, String action) {

    public Optional<String> place() {
        return Optional.ofNullable(file).map(path -> line == null ? path : path + ":" + line);
    }
}
