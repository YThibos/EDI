package io.github.ythibos.edi.domain.delivery;

import java.util.List;
import java.util.Objects;

import io.github.ythibos.edi.domain.project.WorkKey;

public record OpenIssue(String title, List<String> labels) {

    public OpenIssue {
        Objects.requireNonNull(title, "An open issue has a title.");
        labels = List.copyOf(labels);
    }

    public boolean isKeyed(WorkKey key) {
        return WorkKey.opening(title).filter(key::equals).isPresent();
    }
}
