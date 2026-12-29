package io.github.ythibos.edi.adapter.git;

import java.nio.file.Path;
import java.util.Objects;

import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.task.TaskId;

public record WorkersCopy(Path projectClone, Path directory, TaskId task, BranchName branch) {

    private static final String REFS = "refs/edi/copies/";

    public WorkersCopy {
        Objects.requireNonNull(projectClone, "A copy's commits are read in the project's clone.");
        Objects.requireNonNull(directory, "A copy has a directory.");
        Objects.requireNonNull(task, "A copy belongs to a task.");
        Objects.requireNonNull(branch, "A copy is on its task's branch.");
    }

    String refs() {
        return REFS + task;
    }

    String headRef() {
        return refs() + "/HEAD";
    }

    String branchesRef() {
        return refs() + "/heads";
    }

    String branchRef() {
        return branchesRef() + "/" + branch;
    }

    String remotesRef() {
        return refs() + "/remotes";
    }

    String stashRef() {
        return refs() + "/stash";
    }

    String keptStashesRef() {
        return refs() + "/kept-stashes";
    }

    Path stashRecord() {
        return gitDirectory().resolve("logs/refs/stash");
    }

    Path gitDirectory() {
        return directory.resolve(".git");
    }

    public Path configuration() {
        return gitDirectory().resolve("config");
    }
}
