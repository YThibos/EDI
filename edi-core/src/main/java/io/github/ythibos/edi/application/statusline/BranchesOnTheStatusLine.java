package io.github.ythibos.edi.application.statusline;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.git.Git;
import io.github.ythibos.edi.adapter.git.WorkersCopies;
import io.github.ythibos.edi.adapter.home.WorkersRoot;
import io.github.ythibos.edi.domain.branch.CheckedOutBranch;

@Component
public class BranchesOnTheStatusLine {

    private static final int PROJECT_AND_TASK = 2;

    private final Git git;
    private final WorkersCopies workersCopies;
    private final WorkersRoot workersRoot;

    public BranchesOnTheStatusLine(Git git, WorkersCopies workersCopies, WorkersRoot workersRoot) {
        this.git = git;
        this.workersCopies = workersCopies;
        this.workersRoot = workersRoot;
    }

    Optional<CheckedOutBranch> at(Path workingDirectory) {
        Path copies = realPathOf(workersRoot.copies());
        Path place = realPathOf(workingDirectory);
        return place.startsWith(copies) ? inTheCopyHolding(copies.relativize(place), copies) : git.checkedOutBranchAt(workingDirectory);
    }

    private Optional<CheckedOutBranch> inTheCopyHolding(Path inside, Path copies) {
        if (inside.getNameCount() < PROJECT_AND_TASK) {
            return Optional.empty();
        }
        return workersCopies.branchCheckedOutIn(copies.resolve(inside.subpath(0, PROJECT_AND_TASK))).map(branch -> new CheckedOutBranch(branch, false));
    }

    private static Path realPathOf(Path path) {
        try {
            return path.toRealPath();
        } catch (IOException absent) {
            return path.toAbsolutePath().normalize();
        }
    }
}
