package io.github.ythibos.edi.application.validation;

import java.nio.file.Files;
import java.nio.file.Path;

import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.adapter.git.Git;
import io.github.ythibos.edi.adapter.store.ValidationStore;
import io.github.ythibos.edi.application.worker.WorkerContext;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.validation.ShadowValidation;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.validation.ValidationId;

@Component
public class PinnedWorktrees {

    private final ValidationStore validations;
    private final WorkerContext context;
    private final Git git;
    private final EdiHome home;
    private final TransactionTemplate transaction;

    public PinnedWorktrees(ValidationStore validations, WorkerContext context, Git git, EdiHome home, TransactionTemplate transaction) {
        this.validations = validations;
        this.context = context;
        this.git = git;
        this.home = home;
        this.transaction = transaction;
    }

    public synchronized Path pinnedAtTheHeadOf(Validation validation) {
        Path worktree = home.pinnedWorktreeOf(validation.id());
        if (!Files.isDirectory(worktree)) {
            git.addWorktreePinnedAt(cloneOf(validation), worktree, validation.head());
        }
        return worktree;
    }

    public synchronized void discardOnceNoLongerRead(ValidationId id) {
        Validation validation = transaction.execute(_ -> validations.get(id));
        Path worktree = home.pinnedWorktreeOf(id);
        if (!validation.readsItsPinnedHead() && Files.isDirectory(worktree)) {
            git.discardWorktree(cloneOf(validation), worktree);
        }
    }

    public synchronized void discardSoItIsPinnedAfresh(ValidationId id) {
        Path worktree = home.pinnedWorktreeOf(id);
        if (Files.isDirectory(worktree)) {
            Validation validation = transaction.execute(_ -> validations.get(id));
            git.discardWorktree(cloneOf(validation), worktree);
        }
    }

    public synchronized void discardTheShadow(ShadowValidation shadow) {
        Path worktree = home.pinnedWorktreeOf(shadow.id());
        if (Files.isDirectory(worktree)) {
            git.discardWorktree(cloneOf(shadow.task()), worktree);
        }
    }

    public Path cloneOf(Validation validation) {
        return cloneOf(validation.task());
    }

    private Path cloneOf(TaskId task) {
        return transaction.execute(_ -> context.of(task)).project().projectClone();
    }
}
