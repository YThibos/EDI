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

    public static AfterTheMergedHead lackedByTheBase(List<BranchCommit> commits) {
        return new AfterTheMergedHead(commits, 0);
    }

    public static AfterTheMergedHead holdingNothingTheBaseLacks(int commits) {
        return new AfterTheMergedHead(List.of(), commits);
    }
}
