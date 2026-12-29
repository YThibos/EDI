package io.github.ythibos.edi.adapter.git;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.home.FileTrees;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.task.TaskId;
import java.io.UncheckedIOException;
import java.nio.file.StandardCopyOption;

@Component
public class WorkersCopies {

    private static final String HEAD = "HEAD";
    private static final String FETCH_RECORD = "FETCH_HEAD";
    private static final String BRANCHES = "refs/heads/";
    private static final String BRANCH_LINK = "ref: " + BRANCHES;
    private static final String ORIGIN = "origin";
    private static final List<String> PARTS_OF_A_REPOSITORY = List.of("HEAD", "config", "objects", "refs", "packed-refs");
    private static final Pattern STASH_ENTRY = Pattern.compile("[0-9a-f]+ (?<commit>[0-9a-f]{40}|[0-9a-f]{64}) ");
    private static final int SHORT_COMMIT = 7;

    private final Git git;
    private final Map<TaskId, Object> readings = new ConcurrentHashMap<>();

    public WorkersCopies(Git git) {
        this.git = git;
    }

    public boolean isThere(WorkersCopy copy) {
        return Files.isDirectory(copy.directory());
    }

    public String headOf(WorkersCopy copy) {
        requireARepositoryOfItsOwn(copy);
        synchronized (readings.computeIfAbsent(copy.task(), _ -> new Object())) {
            git.git(copy.projectClone(), "fetch", "--quiet", "--no-tags", "--prune", "--no-write-fetch-head", copy.directory().toString(),
                    "+HEAD:" + copy.headRef(),
                    "+refs/heads/*:" + copy.branchesRef() + "/*",
                    "+refs/remotes/origin/" + copy.branch() + "*:" + copy.remotesRef() + "/origin/" + copy.branch() + "*",
                    "+refs/stash*:" + copy.stashRef() + "*");
            return git.commitAt(copy.projectClone(), copy.headRef()).orElseThrow();
        }
    }

    public Optional<String> lastReadBranchOf(WorkersCopy copy) {
        return git.commitAt(copy.projectClone(), copy.branchRef());
    }

    public Optional<String> lastReadBranchOf(WorkersCopy copy, String branch) {
        return git.commitAt(copy.projectClone(), copy.branchesRef() + "/" + branch);
    }

    public Optional<String> upstreamOf(WorkersCopy copy) {
        return git.settingIn(copy.configuration(), "branch." + copy.branch() + ".merge")
                .filter(merged -> merged.startsWith(BRANCHES))
                .map(merged -> ORIGIN + "/" + merged.substring(BRANCHES.length()));
    }

    public String pushUrlOf(WorkersCopy copy) {
        return git.settingIn(copy.configuration(), "remote.origin.pushurl").or(() -> git.settingIn(copy.configuration(), "remote.origin.url")).orElse("");
    }

    public void bringOver(WorkersCopy copy, String commit) {
        if (git.commitAt(copy.projectClone(), commit).isEmpty()) {
            git.git(copy.projectClone(), "fetch", "--quiet", "--no-tags", "--no-write-fetch-head", copy.directory().toString(), commit);
        }
    }

    public void takeOver(Path oldCopy, WorkersCopy copy) {
        git.git(copy.projectClone(), "fetch", "--quiet", "--no-tags", "--no-write-fetch-head", oldCopy.toString(),
                BRANCHES + copy.branch() + ":" + copy.branchRef());
    }

    public UncommittedWork uncommittedWorkIn(WorkersCopy copy, String head) {
        try (CopySnapshot snapshot = CopySnapshot.of(git, copy, head)) {
            return snapshot.uncommittedWork();
        }
    }

    public int commitsNotOnRemote(WorkersCopy copy, String head, String remote) {
        return Integer.parseInt(git.git(copy.projectClone(), "rev-list", "--count", head, "--not", "--remotes=" + remote,
                "--glob=" + copy.remotesRef() + "/" + remote + "/*").strip());
    }

    public Optional<Instant> lastFetchFrom(WorkersCopy copy, Predicate<String> source) {
        return Stream.of(git.commonDirectory(copy.projectClone()).resolve(FETCH_RECORD), copy.gitDirectory().resolve(FETCH_RECORD))
                .flatMap(record -> FetchRecord.fetchedAt(record, source).stream())
                .max(Comparator.naturalOrder());
    }

    public Optional<String> branchCheckedOutIn(Path copy) {
        return plainContentOf(copy.resolve(".git").resolve(HEAD)).map(String::strip).filter(head -> !head.isEmpty())
                .map(head -> head.startsWith(BRANCH_LINK) ? head.substring(BRANCH_LINK.length()) : shortened(head));
    }

    public boolean isLeft(WorkersCopy copy) {
        return Files.exists(copy.directory(), LinkOption.NOFOLLOW_LINKS) || Files.exists(retired(copy), LinkOption.NOFOLLOW_LINKS);
    }

    public void keepTheStashesOf(WorkersCopy copy) {
        List<String> stashes = stashesLoggedIn(copy);
        if (!stashes.isEmpty()) {
            requireARepositoryOfItsOwn(copy);
            stashes.forEach(stash -> keepTheStash(copy, stash));
        }
    }

    public void delete(WorkersCopy copy) {
        try {
            if (Files.exists(copy.directory(), LinkOption.NOFOLLOW_LINKS)) {
                FileTrees.delete(retired(copy));
                Files.move(copy.directory(), retired(copy), StandardCopyOption.ATOMIC_MOVE);
            }
            FileTrees.delete(retired(copy));
        } catch (IOException immovable) {
            throw new UncheckedIOException(immovable);
        }
    }

    public void forget(WorkersCopy copy) {
        otherBranchesKeptOf(copy).stream().filter(ref -> isOnTheForge(copy, ref)).forEach(ref -> deleted(copy, ref));
        Stream.concat(Stream.of(copy.headRef(), copy.branchRef()), refsUnder(copy, copy.remotesRef()).stream())
                .filter(ref -> git.hasRef(copy.projectClone(), ref))
                .forEach(ref -> deleted(copy, ref));
        CopySnapshot.deleteEveryOneOf(git, copy);
        readings.remove(copy.task());
    }

    private static Path retired(WorkersCopy copy) {
        return copy.directory().resolveSibling("." + copy.task() + ".retired");
    }

    private static List<String> stashesLoggedIn(WorkersCopy copy) {
        return plainContentOf(copy.stashRecord()).stream().flatMap(String::lines).map(WorkersCopies::commitStashedBy).flatMap(Optional::stream).toList();
    }

    private void keepTheStash(WorkersCopy copy, String stash) {
        git.git(copy.projectClone(), "fetch", "--quiet", "--no-tags", "--no-write-fetch-head", copy.directory().toString(),
                "+" + stash + ":" + copy.keptStashesRef() + "/" + stash);
    }

    private static Optional<String> commitStashedBy(String entry) {
        Matcher stashed = STASH_ENTRY.matcher(entry);
        return stashed.lookingAt() ? Optional.of(stashed.group("commit")) : Optional.empty();
    }

    private static void requireARepositoryOfItsOwn(WorkersCopy copy) {
        Path repository = copy.gitDirectory();
        if (!Files.isDirectory(repository, LinkOption.NOFOLLOW_LINKS) || Files.exists(repository.resolve("commondir"), LinkOption.NOFOLLOW_LINKS)
                || PARTS_OF_A_REPOSITORY.stream().map(repository::resolve).anyMatch(Files::isSymbolicLink)) {
            throw new Refusal(Rule.ISOLATED_COPY, copy.directory() + " no longer holds a repository of its own, so I read no commit from it.");
        }
    }

    private List<String> otherBranchesKeptOf(WorkersCopy copy) {
        return refsUnder(copy, copy.branchesRef()).stream().filter(ref -> !ref.equals(copy.branchRef())).toList();
    }

    private List<String> refsUnder(WorkersCopy copy, String prefix) {
        return git.git(copy.projectClone(), "for-each-ref", "--format=%(refname)", prefix).lines().toList();
    }

    private boolean isOnTheForge(WorkersCopy copy, String ref) {
        return git.git(copy.projectClone(), "rev-list", "--max-count=1", ref, "--not", "--remotes=" + ORIGIN).isBlank();
    }

    private void deleted(WorkersCopy copy, String ref) {
        git.git(copy.projectClone(), "update-ref", "-d", ref);
    }

    private static String shortened(String commit) {
        return commit.substring(0, Math.min(SHORT_COMMIT, commit.length()));
    }

    private static Optional<String> plainContentOf(Path file) {
        if (!Files.isDirectory(file.getParent(), LinkOption.NOFOLLOW_LINKS) || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            return Optional.empty();
        }
        try {
            return Optional.of(Files.readString(file));
        } catch (IOException unreadable) {
            return Optional.empty();
        }
    }
}
