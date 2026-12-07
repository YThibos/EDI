package io.github.ythibos.edi.domain.validation;

import java.util.List;

public record NewCommit(String id, List<String> parents, boolean mergesTheTarget) {

    public NewCommit {
        parents = List.copyOf(parents);
    }

    public boolean isAMerge() {
        return parents.size() > 1;
    }

    public boolean followsDirectly(String commit) {
        return !parents.isEmpty() && parents.getFirst().equals(commit);
    }
}
