package io.github.ythibos.edi.adapter.git;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;

public record UncommittedWork(List<String> paths, List<String> nestedRepositories) {

    public UncommittedWork {
        paths = List.copyOf(paths);
        nestedRepositories = List.copyOf(nestedRepositories);
    }

    public boolean isNone() {
        return paths.isEmpty() && nestedRepositories.isEmpty();
    }

    public Set<String> everyPath() {
        Set<String> every = new TreeSet<>(paths);
        every.addAll(nestedRepositories);
        return every;
    }
}
