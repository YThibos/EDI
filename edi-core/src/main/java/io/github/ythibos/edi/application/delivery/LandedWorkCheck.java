package io.github.ythibos.edi.application.delivery;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.git.Git;
import io.github.ythibos.edi.adapter.git.UncommittedWork;
import io.github.ythibos.edi.adapter.git.WorkersCopies;
import io.github.ythibos.edi.adapter.git.WorkersCopy;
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
    private final WorkersCopies copies;
    private final DeliveryStore deliveries;
    private final TransactionTemplate transaction;

    public LandedWorkCheck(Git git, WorkersCopies copies, DeliveryStore deliveries, TransactionTemplate transaction) {
        this.git = git;
        this.copies = copies;
        this.deliveries = deliveries;
        this.transaction = transaction;
    }

    public LandedWork of(Workplace workplace) {
        git.fetchOrigin(workplace.project().projectClone());
        WorkersCopy copy = workplace.copy();
        Optional<String> head = headOf(workplace);
        if (head.isEmpty()) {
            return nothingIn(workplace);
        }
        return copies.isThere(copy) ? committedAndNot(workplace, head.get(), copies.uncommittedWorkIn(copy, head.get()))
                : committedAndNot(workplace, head.get(), new UncommittedWork(List.of(), List.of()));
    }

    public Optional<String> headOf(Workplace workplace) {
        WorkersCopy copy = workplace.copy();
        return copies.isThere(copy) ? Optional.of(copies.headOf(copy)) : copies.lastReadBranchOf(copy);
    }

    public Optional<FollowUpBranch> followUpBranch(Workplace workplace, BranchName branch) {
        Path repository = workplace.project().projectClone();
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
        Path repository = workplace.project().projectClone();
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

    private static LandedWork nothingIn(Workplace workplace) {
        return new LandedWork(workplace.baseRef(), List.of(), List.of(), List.of(), List.of(), Set.of(), true, CaptainsCopy.NOT_DELIVERED_THERE);
    }

    private LandedWork committedAndNot(Workplace workplace, String head, UncommittedWork uncommitted) {
        Path clone = workplace.project().projectClone();
        String base = workplace.baseRef();
        Optional<String> mergedHead = mergedHeadOf(workplace, clone);
        return new LandedWork(base, uncommitted.paths(), uncommitted.nestedRepositories(), git.commitsBeyond(clone, base, head),
                git.mergesOnlyIn(clone, head, base), commitsUpToTheMergedHead(clone, base, mergedHead, head),
                holdsTheCopysContent(clone, base, mergedHead, head), captainsCopyOf(workplace, head));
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

    private CaptainsCopy captainsCopyOf(Workplace workplace, String head) {
        Path checkout = workplace.project().captainCheckout();
        if (!workplace.isAShip() || workplace.delivery() != DeliveryMode.LOCAL_BRANCH) {
            return CaptainsCopy.NOT_DELIVERED_THERE;
        }
        boolean holdsTheHead = checkout != null && git.commitAt(checkout, BRANCHES + workplace.dispatch().branch()).filter(head::equals).isPresent();
        return holdsTheHead ? CaptainsCopy.HOLDS_THE_HEAD : CaptainsCopy.LACKS_THE_HEAD;
    }
}
