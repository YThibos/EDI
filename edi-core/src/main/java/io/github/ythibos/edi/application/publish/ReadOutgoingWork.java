package io.github.ythibos.edi.application.publish;

import java.nio.file.Path;
import java.util.Optional;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.git.Git;
import io.github.ythibos.edi.adapter.git.WorkersCopies;
import io.github.ythibos.edi.adapter.git.WorkersCopy;
import io.github.ythibos.edi.domain.publish.RevisionRange;

@Component
public class ReadOutgoingWork {

    private static final Pattern REVISION = Pattern.compile("(?:(?!\\.\\.).)+");
    private static final Pattern COMMIT = Pattern.compile("[0-9a-f]{40}|[0-9a-f]{64}");
    private static final String UPSTREAM = "@{upstream}";
    private static final String HEAD = "HEAD";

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
        String expression = REVISION.matcher(outgoing.expression())
                .replaceAll(revision -> Matcher.quoteReplacement(asReadInTheClone(copy, head, revision)));
        return new OutgoingWork(copy.projectClone(),
                new RevisionRange(expression, outgoing.exclusions().stream().map(excluded -> asReadInTheClone(copy, head, excluded)).toList()));
    }

    private String asReadInTheClone(WorkersCopy copy, String head, MatchResult revision) {
        return asReadInTheClone(copy, head, revision.group());
    }

    private String asReadInTheClone(WorkersCopy copy, String head, String revision) {
        if (COMMIT.matcher(revision).matches()) {
            copies.bringOver(copy, revision);
            return revision;
        }
        if (revision.startsWith(HEAD)) {
            return head + revision.substring(HEAD.length());
        }
        return upstreamNamedBy(copy, revision).or(() -> copies.lastReadBranchOf(copy, revision)).orElse(revision);
    }

    private Optional<String> upstreamNamedBy(WorkersCopy copy, String revision) {
        return revision.equals(UPSTREAM) ? copies.upstreamOf(copy) : Optional.empty();
    }
}
