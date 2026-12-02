package io.github.ythibos.edi.domain.validation;

import java.util.List;
import java.util.stream.Collectors;

import io.github.ythibos.edi.domain.landing.BranchCommit;

public record DroppedCommits(Validation previous, String head, List<BranchCommit> commits) {

    private static final int SHORT_ID = 12;

    public DroppedCommits {
        commits = List.copyOf(commits);
    }

    public boolean isAny() {
        return !commits.isEmpty();
    }

    public String reason() {
        return "The validation of " + shortened(head) + " is refused: it does not descend from " + shortened(previous.head()) + ", which "
                + previous.id() + " validated, and would drop " + commits.stream().map(DroppedCommits::named).collect(Collectors.joining(", ")) + ".";
    }

    private static String named(BranchCommit commit) {
        return commit.shortId() + " \"" + commit.subject() + "\"";
    }

    private static String shortened(String commit) {
        return commit.substring(0, Math.min(commit.length(), SHORT_ID));
    }
}
