package io.github.ythibos.edi.domain.landing;

import java.util.List;
import java.util.Objects;

public record FollowUpBranch(String ref, List<BranchCommit> commitsBeyondIt, List<BranchCommit> mergesBeyondIt, boolean holdsTheContent) {

    public FollowUpBranch {
        Objects.requireNonNull(ref, "A follow-up branch is seen at its ref on the forge.");
        commitsBeyondIt = List.copyOf(commitsBeyondIt);
        mergesBeyondIt = List.copyOf(mergesBeyondIt);
    }

    public boolean carriesAll(List<BranchCommit> commits) {
        return holdsTheContent || commits.stream().allMatch(this::carries);
    }

    private boolean carries(BranchCommit commit) {
        return !lacksTheChangeOf(commit) && !lacksTheMerge(commit);
    }

    private boolean lacksTheChangeOf(BranchCommit commit) {
        return commitsBeyondIt.stream().anyMatch(beyond -> beyond.id().equals(commit.id()) && !beyond.sameChangeInTheBase());
    }

    private boolean lacksTheMerge(BranchCommit commit) {
        return mergesBeyondIt.stream().anyMatch(merge -> merge.id().equals(commit.id()));
    }
}
