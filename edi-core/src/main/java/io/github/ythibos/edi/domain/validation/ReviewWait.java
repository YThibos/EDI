package io.github.ythibos.edi.domain.validation;

import java.time.Instant;
import java.util.List;

public record ReviewWait(ReviewerKind kind, Instant since, List<Validation> ahead, boolean heldByAUsageLimit) {

    public ReviewWait {
        ahead = List.copyOf(ahead);
    }
}
