package io.github.ythibos.edi.domain.validation;

import java.util.Objects;

public record KeyedFinding(FindingKey key, Finding finding) {

    public KeyedFinding {
        Objects.requireNonNull(key, "A keyed finding has its key.");
        Objects.requireNonNull(finding, () -> key + " keys a finding.");
    }

    public boolean isADismissal() {
        return finding.answer() != null && finding.answer().isADismissal();
    }
}
