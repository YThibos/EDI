package io.github.ythibos.edi.domain.landing;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

import io.github.ythibos.edi.domain.status.WorkerWords;

public record LandedWork(
        String baseRef,
        List<String> uncommittedPaths,
        List<String> nestedRepositories,
        List<BranchCommit> commitsBeyondTheBase,
        List<BranchCommit> mergesBeyondTheBase,
        Set<String> commitsUpToTheMergedHead,
        boolean contentInTheBase,
        CaptainsCopy captainsCopy) {

    public LandedWork {
        Objects.requireNonNull(baseRef, "Landed work is judged against a base.");
        uncommittedPaths = List.copyOf(uncommittedPaths);
        nestedRepositories = List.copyOf(nestedRepositories);
        commitsBeyondTheBase = List.copyOf(commitsBeyondTheBase);
        mergesBeyondTheBase = List.copyOf(mergesBeyondTheBase);
        commitsUpToTheMergedHead = Set.copyOf(commitsUpToTheMergedHead);
        Objects.requireNonNull(captainsCopy, "Landed work knows whether the captain's checkout must hold the branch.");
    }

    public boolean isLanded() {
        return uncommittedPaths.isEmpty()
                && nestedRepositories.isEmpty()
                && unlandedCommits().isEmpty()
                && captainsCopy != CaptainsCopy.LACKS_THE_HEAD;
    }

    public List<BranchCommit> unlandedCommits() {
        if (contentInTheBase) {
            return List.of();
        }
        List<BranchCommit> changesTheBaseLacks = notInTheBase(commitsBeyondTheBase);
        return changesTheBaseLacks.isEmpty() ? notInTheBase(mergesBeyondTheBase) : changesTheBaseLacks;
    }

    public List<BranchCommit> commitsAfterTheMergedHead() {
        return Stream.concat(commitsBeyondTheBase.stream(), mergesBeyondTheBase.stream())
                .filter(commit -> !commitsUpToTheMergedHead.contains(commit.id()))
                .toList();
    }

    public List<String> findings() {
        List<String> findings = new ArrayList<>();
        uncommittedPaths.forEach(path -> findings.add(path + " is not committed"));
        nestedRepositories.forEach(repository -> findings.add(repository + " is a repository nested in the copy, and nothing of it is landed"));
        unlandedCommits().forEach(commit -> findings.add("commit " + commit.shortId() + " " + WorkerWords.quoted(commit.subject()) + " is not in " + baseRef));
        if (captainsCopy == CaptainsCopy.LACKS_THE_HEAD) {
            findings.add("the captain's checkout does not hold the branch's head");
        }
        return List.copyOf(findings);
    }

    private List<BranchCommit> notInTheBase(List<BranchCommit> commits) {
        return commits.stream().filter(commit -> !isInTheBase(commit)).toList();
    }

    private boolean isInTheBase(BranchCommit commit) {
        return commit.sameChangeInTheBase() || commitsUpToTheMergedHead.contains(commit.id());
    }
}
