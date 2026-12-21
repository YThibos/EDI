package io.github.ythibos.edi.application.delivery;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.git.Git;
import io.github.ythibos.edi.adapter.store.DeliveryStore;
import io.github.ythibos.edi.application.worker.WorkerContext.Workplace;
import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.landing.AfterTheMergedHead;
import io.github.ythibos.edi.domain.landing.BranchCommit;
import io.github.ythibos.edi.domain.landing.CaptainsCopy;
import io.github.ythibos.edi.domain.landing.FollowUpBranch;
import io.github.ythibos.edi.domain.landing.LandedWork;
import io.github.ythibos.edi.domain.project.DeliveryMode;

@Component
public class LandedWorkCheck {

    private static final String BRANCHES = "refs/heads/";

    private final Git git;
    private final DeliveryStore deliveries;
    private final TransactionTemplate transaction;

    public LandedWorkCheck(Git git, DeliveryStore deliveries, TransactionTemplate transaction) {
        this.git = git;
        this.deliveries = deliveries;
        this.transaction = transaction;
    }

    public LandedWork of(Workplace workplace) {
        git.fetchOrigin(workplace.project().projectClone());
        return Files.isDirectory(workplace.worktree()) ? ofTheCopy(workplace) : ofTheBranchAlone(workplace);
    }

    public Optional<String> headOf(Workplace workplace) {
        return Files.isDirectory(workplace.worktree())
                ? Optional.of(git.head(workplace.worktree()))
                : git.commitAt(workplace.project().projectClone(), BRANCHES + workplace.dispatch().branch());
    }

    public Optional<FollowUpBranch> followUpBranch(Workplace workplace, BranchName branch) {
        Path repository = repositoryOf(workplace);
        String ref = "origin/" + branch;
        Optional<String> head = headOf(workplace);
        if (head.isEmpty() || git.commitAt(repository, ref).isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new FollowUpBranch(ref, git.commitsBeyond(repository, ref, head.get()),
                git.mergesOnlyIn(repository, head.get(), workplace.baseRef()),
                holdsTheCopysContent(repository, ref, mergedHeadOf(workplace, repository), head.get())));
    }

    public AfterTheMergedHead commitsAfter(Workplace workplace, String mergedHead) {
        git.fetchOrigin(workplace.project().projectClone());
        Path repository = repositoryOf(workplace);
        Optional<String> head = headOf(workplace);
        if (head.isEmpty() || git.commitAt(repository, mergedHead).isEmpty()) {
            return AfterTheMergedHead.NOTHING;
        }
        return afterTheMergedHead(committedWorkUpTo(repository, workplace.baseRef(), mergedHead, head.get()));
    }

    private LandedWork committedWorkUpTo(Path repository, String base, String mergedHead, String head) {
        return new LandedWork(base, List.of(), List.of(), git.commitsBeyond(repository, base, head), git.mergesOnlyIn(repository, head, base),
                commitsUpTo(repository, base, mergedHead, head), git.holdsTheContentAfter(repository, base, mergedHead, head),
                CaptainsCopy.NOT_DELIVERED_THERE);
    }

    private static AfterTheMergedHead afterTheMergedHead(LandedWork work) {
        return work.contentInTheBase()
                ? AfterTheMergedHead.holdingNothingTheBaseLacks(work.commitsAfterTheMergedHead().size())
                : AfterTheMergedHead.lackedByTheBase(work.unlandedCommits());
    }

    private static Path repositoryOf(Workplace workplace) {
        return Files.isDirectory(workplace.worktree()) ? workplace.worktree() : workplace.project().projectClone();
    }

    private LandedWork ofTheCopy(Workplace workplace) {
        Path copy = workplace.worktree();
        String base = workplace.baseRef();
        Optional<String> mergedHead = mergedHeadOf(workplace, copy);
        return new LandedWork(base, git.uncommittedPaths(copy), git.nestedRepositories(copy), git.commitsBeyond(copy, base, "HEAD"),
                git.mergesOnlyIn(copy, "HEAD", base), commitsUpToTheMergedHead(copy, base, mergedHead, "HEAD"),
                holdsTheCopysContent(copy, base, mergedHead, "HEAD"), captainsCopyOf(workplace, git.head(copy)));
    }

    private Optional<String> mergedHeadOf(Workplace workplace, Path repository) {
        return transaction.execute(_ -> deliveries.of(workplace.task().id()))
                .filter(Delivery::isLanded)
                .filter(merged -> git.isAncestor(repository, merged.landedCommit(), workplace.baseRef()))
                .map(Delivery::headCommit)
                .filter(head -> git.commitAt(repository, head).isPresent());
    }

    private Set<String> commitsUpToTheMergedHead(Path repository, String base, Optional<String> mergedHead, String head) {
        return mergedHead.map(merged -> commitsUpTo(repository, base, merged, head)).orElse(Set.of());
    }

    private Set<String> commitsUpTo(Path repository, String base, String mergedHead, String head) {
        Set<String> upToIt = new HashSet<>(git.commitIdsBeyond(repository, base, mergedHead));
        git.commitsBeyond(repository, mergedHead, head).stream().filter(BranchCommit::sameChangeInTheBase).map(BranchCommit::id).forEach(upToIt::add);
        return upToIt;
    }

    private boolean holdsTheCopysContent(Path repository, String holder, Optional<String> mergedHead, String head) {
        return mergedHead.map(merged -> git.holdsTheContentAfter(repository, holder, merged, head))
                .orElseGet(() -> git.holdsTheContentOf(repository, holder, head));
    }

    private LandedWork ofTheBranchAlone(Workplace workplace) {
        Path clone = workplace.project().projectClone();
        String base = workplace.baseRef();
        Optional<String> head = git.commitAt(clone, BRANCHES + workplace.dispatch().branch());
        if (head.isEmpty()) {
            return new LandedWork(base, List.of(), List.of(), List.of(), List.of(), Set.of(), true, CaptainsCopy.NOT_DELIVERED_THERE);
        }
        Optional<String> mergedHead = mergedHeadOf(workplace, clone);
        return new LandedWork(base, List.of(), List.of(), git.commitsBeyond(clone, base, head.get()), git.mergesOnlyIn(clone, head.get(), base),
                commitsUpToTheMergedHead(clone, base, mergedHead, head.get()), holdsTheCopysContent(clone, base, mergedHead, head.get()),
                captainsCopyOf(workplace, head.get()));
    }

    private CaptainsCopy captainsCopyOf(Workplace workplace, String head) {
        Path checkout = workplace.project().captainCheckout();
        if (!workplace.isAShip() || workplace.delivery() != DeliveryMode.LOCAL_BRANCH) {
            return CaptainsCopy.NOT_DELIVERED_THERE;
        }
        boolean holdsTheHead = checkout != null && git.commitAt(checkout, BRANCHES + workplace.dispatch().branch()).filter(head::equals).isPresent();
        return holdsTheHead ? CaptainsCopy.HOLDS_THE_HEAD : CaptainsCopy.LACKS_THE_HEAD;
    }
}
