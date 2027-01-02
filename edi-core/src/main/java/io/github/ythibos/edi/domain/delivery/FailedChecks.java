package io.github.ythibos.edi.domain.delivery;

import java.util.List;
import java.util.Objects;

public record FailedChecks(MergeRequestAddress request, String headCommit, List<FailedCheckLog> logs) {

    public FailedChecks {
        Objects.requireNonNull(request, "Failed checks belong to a merge request.");
        logs = List.copyOf(logs);
    }
}
