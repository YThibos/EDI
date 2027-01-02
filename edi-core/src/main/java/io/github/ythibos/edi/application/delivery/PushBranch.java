package io.github.ythibos.edi.application.delivery;

import java.nio.file.Path;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.git.Git;
import io.github.ythibos.edi.adapter.git.WorkersCopies;
import io.github.ythibos.edi.adapter.git.WorkersCopy;
import io.github.ythibos.edi.application.publish.PublishCheck;
import io.github.ythibos.edi.application.worker.WorkerContext;
import io.github.ythibos.edi.application.worker.WorkerContext.Workplace;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.delivery.ForgeRepository;
import io.github.ythibos.edi.domain.delivery.RegisteredForge;
import io.github.ythibos.edi.domain.publish.RevisionRange;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.task.TaskId;

@Service
public class PushBranch {

    private static final String ORIGIN = "origin";

    private final WorkerContext context;
    private final WorkersCopies copies;
    private final ProjectOrigins origins;
    private final BaseOnTheForge baseOnTheForge;
    private final PublishCheck publishCheck;
    private final Forges forges;
    private final DeliveryRecords records;
    private final Git git;
    private final TransactionTemplate transaction;

    public PushBranch(WorkerContext context, WorkersCopies copies, ProjectOrigins origins, BaseOnTheForge baseOnTheForge,
            PublishCheck publishCheck, Forges forges, DeliveryRecords records, Git git, TransactionTemplate transaction) {
        this.context = context;
        this.copies = copies;
        this.origins = origins;
        this.baseOnTheForge = baseOnTheForge;
        this.publishCheck = publishCheck;
        this.forges = forges;
        this.records = records;
        this.git = git;
        this.transaction = transaction;
    }

    public PushedBranch pushTheBranchOf(TaskId task) {
        Workplace workplace = transaction.execute(_ -> context.of(task));
        RegisteredForge forge = requireAShipDeliveredForReview(workplace);
        String head = fetchedHeadOfTheBranch(workplace.copy());
        requireACleanPush(workplace, head);
        forges.serving(forge).requireTheBoundAccount(forge);
        records.requireNoLandingYet(workplace);
        git.publishHead(workplace.project().projectClone(), head, workplace.dispatch().branch());
        origins.shareWithTheCopiesOf(workplace.project());
        return new PushedBranch(workplace.dispatch().branch(), head, forge.repository());
    }

    private static RegisteredForge requireAShipDeliveredForReview(Workplace workplace) {
        if (!workplace.followsARequest()) {
            throw new Refusal(Rule.PUSHED_FOR_REVIEW, workplace.task().id() + " is no ship delivered draft-review to a forge, so edi push has nothing to"
                    + " publish for it.");
        }
        return workplace.project().requireForge();
    }

    private String fetchedHeadOfTheBranch(WorkersCopy copy) {
        copies.headOf(copy);
        return copies.lastReadBranchOf(copy).orElseThrow(() -> new Refusal(Rule.DELIVERED_FROM_THE_COPY, copy.directory() + " holds no branch "
                + copy.branch() + ", so there is nothing to push."));
    }

    private void requireACleanPush(Workplace workplace, String head) {
        Path clone = workplace.project().projectClone();
        String forge = git.pushUrlOf(clone, ORIGIN);
        BranchName branch = workplace.dispatch().branch();
        String base = baseOnTheForge.fetchedFor(workplace.project(), workplace.base());
        publishCheck.requireACleanPush(clone, new RevisionRange(base + ".." + head, stillOnTheForge(clone, forge, branch)), forge, branch.toString());
    }

    private List<String> stillOnTheForge(Path clone, String forge, BranchName branch) {
        return git.headPublishedAt(clone, forge, branch.toString()).filter(published -> git.hasRef(clone, published)).stream().toList();
    }

    public record PushedBranch(BranchName branch, String head, ForgeRepository repository) {
    }
}
