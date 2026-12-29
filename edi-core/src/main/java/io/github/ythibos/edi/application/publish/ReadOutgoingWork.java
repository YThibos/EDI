package io.github.ythibos.edi.application.publish;

import java.nio.file.Path;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.git.Git;
import io.github.ythibos.edi.adapter.git.WorkersCopies;
import io.github.ythibos.edi.adapter.git.WorkersCopy;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.publish.RevisionRange;
import io.github.ythibos.edi.domain.rule.Rule;

@Component
public class ReadOutgoingWork {

    private static final Pattern BETWEEN_REVISIONS = Pattern.compile("\\.{2,3}");
    private static final Pattern NAME_AND_STEPS = Pattern.compile("(?<negation>\\^?)(?<name>@\\{u(?:pstream)?}|@|[^~^:@]+)(?<steps>(?:[~^:@].*)?)");
    private static final Pattern COMMIT = Pattern.compile("[0-9a-f]{40}|[0-9a-f]{64}");
    private static final Pattern SHORTENED_COMMIT = Pattern.compile("[0-9a-f]{7,}");
    private static final Pattern BRANCH = Pattern.compile("(?:refs/)?heads/(?<branch>.+)");
    private static final Pattern BRANCH_OF_THE_ORIGIN = Pattern.compile("(?:(?:refs/)?remotes/)?origin/(?<branch>.+)");
    private static final String BRANCHES_OF_THE_ORIGIN = "refs/remotes/origin/";
    private static final String UPSTREAM = "@{u";
    private static final Set<String> HEADS = Set.of("HEAD", "@");

    private final Git git;
    private final WorkersCopies copies;
    private final PublicationTargets targets;

    public ReadOutgoingWork(Git git, WorkersCopies copies, PublicationTargets targets) {
        this.git = git;
        this.copies = copies;
        this.targets = targets;
    }

    OutgoingWork in(Path repository, RevisionRange outgoing) {
        return targets.copyAt(repository).map(copy -> inTheCloneOf(copy, outgoing)).orElseGet(() -> new OutgoingWork(repository, outgoing));
    }

    private OutgoingWork inTheCloneOf(WorkersCopy copy, RevisionRange outgoing) {
        git.fetchOrigin(copy.projectClone());
        String head = copies.headOf(copy);
        return new OutgoingWork(copy.projectClone(), new RevisionRange(rangeReadInTheClone(copy, head, outgoing.expression()),
                outgoing.exclusions().stream().map(excluded -> asReadInTheClone(copy, head, excluded)).toList()));
    }

    private String rangeReadInTheClone(WorkersCopy copy, String head, String expression) {
        Matcher between = BETWEEN_REVISIONS.matcher(expression);
        return between.find()
                ? endReadInTheClone(copy, head, expression.substring(0, between.start())) + between.group()
                        + endReadInTheClone(copy, head, expression.substring(between.end()))
                : asReadInTheClone(copy, head, expression);
    }

    private String endReadInTheClone(WorkersCopy copy, String head, String end) {
        return end.isEmpty() ? head : asReadInTheClone(copy, head, end);
    }

    private String asReadInTheClone(WorkersCopy copy, String head, String revision) {
        Matcher named = NAME_AND_STEPS.matcher(revision);
        if (!named.matches()) {
            throw namesNoCommitOf(copy, revision);
        }
        return named.group("negation") + commitNamed(copy, head, named.group("name")) + named.group("steps");
    }

    private String commitNamed(WorkersCopy copy, String head, String name) {
        if (HEADS.contains(name)) {
            return head;
        }
        if (name.startsWith(UPSTREAM)) {
            return copies.upstreamOf(copy).orElseThrow(() -> new Refusal(Rule.CHECKABLE_TARGET, copy.branch() + " follows no branch of the origin in "
                    + copy.directory() + ", so " + name + " names no commit."));
        }
        if (COMMIT.matcher(name).matches()) {
            copies.bringOver(copy, name);
            return name;
        }
        return branchNamed(copy, name).or(() -> branchOfTheOriginNamed(name)).or(() -> shortenedCommitNamed(copy, name))
                .orElseThrow(() -> namesNoCommitOf(copy, name));
    }

    private Optional<String> branchNamed(WorkersCopy copy, String name) {
        Matcher branch = BRANCH.matcher(name);
        return copies.lastReadBranchOf(copy, branch.matches() ? branch.group("branch") : name);
    }

    private static Optional<String> branchOfTheOriginNamed(String name) {
        Matcher branch = BRANCH_OF_THE_ORIGIN.matcher(name);
        return branch.matches() ? Optional.of(BRANCHES_OF_THE_ORIGIN + branch.group("branch")) : Optional.empty();
    }

    private Optional<String> shortenedCommitNamed(WorkersCopy copy, String name) {
        return SHORTENED_COMMIT.matcher(name).matches()
                ? git.commitAt(copy.projectClone(), name).filter(commit -> commit.startsWith(name))
                : Optional.empty();
    }

    private static Refusal namesNoCommitOf(WorkersCopy copy, String revision) {
        return new Refusal(Rule.CHECKABLE_TARGET, revision + " names no commit I can read from " + copy.directory()
                + "; name HEAD, @{upstream}, a branch of the copy, a branch of its origin such as origin/main, or a commit's hash.");
    }
}
