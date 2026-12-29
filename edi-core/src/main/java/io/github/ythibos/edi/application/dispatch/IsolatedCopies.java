package io.github.ythibos.edi.application.dispatch;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.git.Git;
import io.github.ythibos.edi.adapter.git.WorkersClones;
import io.github.ythibos.edi.adapter.git.WorkersCopies;
import io.github.ythibos.edi.adapter.git.WorkersCopy;
import io.github.ythibos.edi.adapter.home.WorkersRoot;
import io.github.ythibos.edi.adapter.registry.ProjectEntry;
import io.github.ythibos.edi.application.delivery.Forges;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.delivery.RegisteredForge;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.TaskId;

@Component
public class IsolatedCopies {

    private static final String ORIGIN = "origin";

    private final WorkersRoot workersRoot;
    private final Git git;
    private final WorkersClones clones;
    private final WorkersCopies copies;
    private final CopyHooks hooks;
    private final Forges forges;

    public IsolatedCopies(WorkersRoot workersRoot, Git git, WorkersClones clones, WorkersCopies copies, CopyHooks hooks, Forges forges) {
        this.workersRoot = workersRoot;
        this.git = git;
        this.clones = clones;
        this.copies = copies;
        this.hooks = hooks;
        this.forges = forges;
    }

    public Path prepare(ProjectEntry project, TaskId task, BranchName branch, BaseBranch base) {
        requireAClone(project);
        workersRoot.requireItsPlace();
        WorkersCopy copy = copyOf(project, task, branch);
        if (copies.isThere(copy)) {
            requireIsolated(copy.directory(), project);
            requireOnItsBranch(copy);
        } else {
            create(project, copy, base);
        }
        madeReady(project, copy, base);
        return copy.directory();
    }

    public Path prepareWithoutFiles(ProjectEntry project, TaskId task, BranchName branch, BaseBranch base, Path oldCopy) {
        requireAClone(project);
        workersRoot.requireItsPlace();
        WorkersCopy copy = copyOf(project, task, branch);
        requireInsideTheCopies(copy.directory().getParent());
        copies.takeOver(oldCopy, copy);
        git.fetchOrigin(project.projectClone());
        clones.cloneWithoutFilesFrom(objectsOf(project), copy, copies.lastReadBranchOf(copy).orElseThrow());
        madeReady(project, copy, base);
        return copy.directory();
    }

    public void requireIsolated(Path directory, ProjectEntry project) {
        requireInsideTheCopies(directory);
        if (realPathOf(directory).equals(realPathOf(project.projectClone()))) {
            throw new Refusal(Rule.ISOLATED_COPY, directory + " is the project's own clone, not an isolated copy, so no worker is launched there.");
        }
        if (!clones.borrowsFrom(objectsOf(project), directory)) {
            throw new Refusal(Rule.ISOLATED_COPY, directory + " is not an isolated copy I made of " + project.project().name()
                    + ", so no worker is launched there.");
        }
    }

    public void requireAClone(ProjectEntry project) {
        if (!git.isRepository(project.projectClone())) {
            throw new Refusal(Rule.ISOLATED_COPY, project.project().name() + " has no clone at " + project.projectClone() + "; clone it there first.");
        }
    }

    public Optional<String> forgeRemoteOf(ProjectEntry project) {
        RegisteredForge forge = project.forge();
        return git.fetchUrlOf(project.projectClone(), ORIGIN).filter(remote -> forge != null && forge.isServedAt(remote));
    }

    private WorkersCopy copyOf(ProjectEntry project, TaskId task, BranchName branch) {
        return new WorkersCopy(project.projectClone(), workersRoot.copyOf(project.project().name(), task), task, branch);
    }

    private Path objectsOf(ProjectEntry project) {
        return workersRoot.objectsOf(project.project().name());
    }

    private void requireOnItsBranch(WorkersCopy copy) {
        String current = copies.branchCheckedOutIn(copy.directory()).orElse("no branch");
        if (!current.equals(copy.branch().toString())) {
            throw new Refusal(Rule.ISOLATED_COPY, copy.directory() + " has " + current + " checked out, not " + copy.branch() + ".");
        }
    }

    private void create(ProjectEntry project, WorkersCopy copy, BaseBranch base) {
        requireInsideTheCopies(copy.directory().getParent());
        git.fetchOrigin(copy.projectClone());
        clones.cloneFrom(objectsOf(project), copy, startOf(copy, base));
        requireIsolated(copy.directory(), project);
    }

    private String startOf(WorkersCopy copy, BaseBranch base) {
        return copies.lastReadBranchOf(copy).or(() -> git.commitAt(copy.projectClone(), "refs/heads/" + copy.branch()))
                .orElseGet(() -> fetchedBaseIn(copy, base));
    }

    private String fetchedBaseIn(WorkersCopy copy, BaseBranch base) {
        String startPoint = ORIGIN + "/" + base;
        if (!git.hasRef(copy.projectClone(), startPoint)) {
            throw new Refusal(Rule.ISOLATED_COPY, startPoint + " does not exist in " + copy.projectClone()
                    + " after a fetch, so the isolated copy has nothing to start from.");
        }
        return startPoint;
    }

    private void madeReady(ProjectEntry project, WorkersCopy copy, BaseBranch base) {
        hooks.installFor(copy, base);
        bindTheForgeAccount(project, copy);
    }

    private void bindTheForgeAccount(ProjectEntry project, WorkersCopy copy) {
        RegisteredForge forge = project.forge();
        if (forge != null) {
            String host = "https://" + forge.repository().host();
            forges.serving(forge).credentialHelperFor(forge).ifPresent(helper -> {
                git.bindCredentials(project.projectClone(), host, helper);
                git.bindCredentialsIn(copy.configuration(), host, helper);
            });
        }
    }

    private void requireInsideTheCopies(Path directory) {
        if (!realPathOf(directory).startsWith(realPathOf(workersRoot.copies()))) {
            throw new Refusal(Rule.ISOLATED_COPY, directory + " is outside " + workersRoot.copies() + ", so no worker is launched there.");
        }
    }

    private static Path realPathOf(Path path) {
        try {
            return path.toRealPath();
        } catch (IOException absent) {
            return path.toAbsolutePath().normalize();
        }
    }
}
