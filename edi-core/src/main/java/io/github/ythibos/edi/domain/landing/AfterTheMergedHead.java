package io.github.ythibos.edi.domain.landing;

import java.util.List;

public record AfterTheMergedHead(List<BranchCommit> notLanded, int heldByTheBase) {

    public static final AfterTheMergedHead NOTHING = new AfterTheMergedHead(List.of(), 0);

    public AfterTheMergedHead {
        notLanded = List.copyOf(notLanded);
        if (heldByTheBase < 0 || heldByTheBase > 0 && !notLanded.isEmpty()) {
            throw new IllegalArgumentException("Commits the base holds are counted only when none of the work after the merged head is lacking from it.");
        }
    }
}
