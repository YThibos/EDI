package io.github.ythibos.edi.domain.exchange;

import java.util.Objects;

public record MessageFile(InstanceName branch, MessageName name) {

    public MessageFile {
        Objects.requireNonNull(branch, "A message file lies on an instance's branch.");
        Objects.requireNonNull(name, "A message file has its name.");
    }
}
