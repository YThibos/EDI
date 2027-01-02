package io.github.ythibos.edi.domain.delivery;

import java.util.Arrays;
import java.util.Optional;

public enum ConfigurationFileName {
    MACHINE("machine.yaml"),
    PROJECTS("projects.yaml"),
    PERSONAL("personal.yaml");

    static final String NAMES = "`machine.yaml`, `projects.yaml` or `personal.yaml`";

    private final String written;

    ConfigurationFileName(String written) {
        this.written = written;
    }

    static Optional<ConfigurationFileName> named(String name) {
        return Arrays.stream(values()).filter(file -> file.written.equals(name)).findFirst();
    }

    public String written() {
        return written;
    }
}
