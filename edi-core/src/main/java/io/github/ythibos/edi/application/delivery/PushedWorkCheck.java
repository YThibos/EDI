package io.github.ythibos.edi.application.delivery;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.git.Git;
import io.github.ythibos.edi.adapter.git.WorkersCopies;
import io.github.ythibos.edi.adapter.git.WorkersCopy;
import io.github.ythibos.edi.adapter.home.WorkersRoot;
import io.github.ythibos.edi.adapter.registry.ProjectEntry;
import io.github.ythibos.edi.adapter.registry.ProjectRegistry;
import io.github.ythibos.edi.adapter.registry.UnreadableRegistry;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.delivery.RegisteredForge;
import io.github.ythibos.edi.domain.landing.CommitsOnTheForge;
import io.github.ythibos.edi.domain.landing.CommitsOnTheForge.Counted;
import io.github.ythibos.edi.domain.landing.CommitsOnTheForge.NotVerified;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.task.TaskId;

@Component
public class PushedWorkCheck {

    private final ProjectRegistry registry;
    private final Git git;
    private final WorkersCopies copies;
    private final WorkersRoot workersRoot;
    private final Clock clock;

    public PushedWorkCheck(ProjectRegistry registry, Git git, WorkersCopies copies, WorkersRoot workersRoot, Clock clock) {
        this.registry = registry;
        this.git = git;
        this.copies = copies;
        this.workersRoot = workersRoot;
        this.clock = clock;
    }

    public CommitsOnTheForge commitsOf(ProjectName project, TaskId task, BranchName branch) {
        ProjectEntry entry;
        try {
            entry = registry.entryOf(project);
        } catch (Refusal unregistered) {
            return new NotVerified(project.value() + " is not a registered project");
        } catch (UnreadableRegistry unreadable) {
            return new NotVerified("the project registry cannot be read");
        }
        return commitsOn(entry.forge(), project, copyOf(entry, task, branch));
    }

    public boolean leavesChangesUncommitted(ProjectName project, TaskId task, BranchName branch) {
        return registered(project).map(entry -> copyOf(entry, task, branch))
                .filter(copy -> !copies.uncommittedWorkIn(copy, copies.headOf(copy)).isNone())
                .isPresent();
    }

    private Optional<ProjectEntry> registered(ProjectName project) {
        try {
            return Optional.of(registry.entryOf(project));
        } catch (Refusal | UnreadableRegistry unknown) {
            return Optional.empty();
        }
    }

    private WorkersCopy copyOf(ProjectEntry project, TaskId task, BranchName branch) {
        return new WorkersCopy(project.projectClone(), workersRoot.copyOf(project.project().name(), task), task, branch);
    }

    private CommitsOnTheForge commitsOn(RegisteredForge forge, ProjectName project, WorkersCopy copy) {
        if (forge == null) {
            return new NotVerified(project.value() + " registers no forge");
        }
        List<String> forgeRemotes = forgeRemotesOf(copy.projectClone(), forge);
        return forgeRemotes.size() == 1 ? countedOn(copy, forgeRemotes.getFirst(), forge) : notVerified(forgeRemotes, forge);
    }

    private List<String> forgeRemotesOf(Path clone, RegisteredForge forge) {
        return git.remotesOf(clone).stream().filter(remote -> pushesTo(clone, remote, forge)).toList();
    }

    private boolean pushesTo(Path clone, String remote, RegisteredForge forge) {
        return git.fetchUrlOf(clone, remote).filter(forge::isServedAt).isPresent() && forge.isServedAt(git.pushUrlOf(clone, remote));
    }

    private Counted countedOn(WorkersCopy copy, String remote, RegisteredForge forge) {
        Optional<Duration> sinceTheLastFetch = copies.lastFetchFrom(copy, forge::isServedAt).map(fetched -> Duration.between(fetched, clock.now()));
        return new Counted(remote, copies.commitsNotOnRemote(copy, copies.headOf(copy), remote), sinceTheLastFetch);
    }

    private static NotVerified notVerified(List<String> forgeRemotes, RegisteredForge forge) {
        return forgeRemotes.isEmpty() ? noRemotePushesTo(forge) : indistinguishable(forgeRemotes, forge);
    }

    private static NotVerified noRemotePushesTo(RegisteredForge forge) {
        return new NotVerified("no remote of its project's clone pushes to " + forge.repository());
    }

    private static NotVerified indistinguishable(List<String> forgeRemotes, RegisteredForge forge) {
        return new NotVerified("its remotes " + String.join(" and ", forgeRemotes) + " cannot be told apart, as each pushes to " + forge.repository());
    }
}
