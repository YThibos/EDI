package io.github.ythibos.edi.application.publish;

import java.nio.file.Path;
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

    private static final Pattern REVISION = Pattern.compile("[^.]+(?:\\.(?!\\.)[^.]+)*");
    private static final Pattern NAME_AND_STEPS = Pattern.compile("(?<negation>\\^?)(?<name>@\\{u(?:pstream)?}|@|[^~^:@]+)(?<steps>.*)");
    private static final Pattern COMMIT = Pattern.compile("[0-9a-f]{40}|[0-9a-f]{64}");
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
        String expression = REVISION.matcher(outgoing.expression())
                .replaceAll(revision -> Matcher.quoteReplacement(asReadInTheClone(copy, head, revision.group())));
        return new OutgoingWork(copy.projectClone(),
                new RevisionRange(expression, outgoing.exclusions().stream().map(excluded -> asReadInTheClone(copy, head, excluded)).toList()));
    }

    private String asReadInTheClone(WorkersCopy copy, String head, String revision) {
        Matcher named = NAME_AND_STEPS.matcher(revision);
        return named.matches() ? named.group("negation") + commitNamed(copy, head, named.group("name")) + named.group("steps") : revision;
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
        return copies.lastReadBranchOf(copy, name).orElse(name);
    }
}
