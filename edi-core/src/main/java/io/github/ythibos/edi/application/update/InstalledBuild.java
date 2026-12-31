package io.github.ythibos.edi.application.update;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.adapter.git.Git;
import io.github.ythibos.edi.adapter.process.ProgramFailure;

@Service
public class InstalledBuild {

    private static final Logger LOG = LoggerFactory.getLogger(InstalledBuild.class);
    private static final Pattern COMMIT = Pattern.compile("[0-9a-f]{7,64}");

    private final EdiHome home;
    private final Path checkout;
    private final Git git;
    private final AtomicBoolean failing = new AtomicBoolean();
    private volatile Reading reading = new Reading("", new ConcurrentHashMap<>());

    public InstalledBuild(EdiHome home, @Value("${edi.checkout}") Path checkout, Git git) {
        this.home = home;
        this.checkout = checkout;
        this.git = git;
    }

    public Optional<Set<String>> lacking(Collection<String> changes) {
        return recordedCommit().flatMap(recorded -> judged(recorded, changes));
    }

    public boolean isRecorded() {
        return recordedCommit().isPresent();
    }

    public Set<String> lackingAsJudged(Collection<String> changes) {
        return recordedCommit().map(recorded -> readingOf(recorded).lackingAmong(changes)).orElse(Set.of());
    }

    private Optional<String> recordedCommit() {
        try {
            return Optional.of(Files.readString(home.installedBuildRecord()).strip()).filter(commit -> !commit.isEmpty());
        } catch (IOException unrecorded) {
            return Optional.empty();
        }
    }

    private Optional<Set<String>> judged(String recorded, Collection<String> changes) {
        Reading current = readingOf(recorded);
        List<String> unjudged = changes.stream().filter(change -> !current.isJudged(change)).distinct().toList();
        if (!unjudged.isEmpty() && !judge(recorded, unjudged, current)) {
            return Optional.empty();
        }
        return Optional.of(current.lackingAmong(changes));
    }

    private Reading readingOf(String recorded) {
        Reading current = reading;
        if (!current.recorded().equals(recorded)) {
            current = new Reading(recorded, new ConcurrentHashMap<>());
            reading = current;
        }
        return current;
    }

    private boolean judge(String recorded, List<String> unjudged, Reading current) {
        try {
            Optional<String> build = git.commitAt(checkout, recorded);
            build.ifPresent(commit -> current.remember(unjudged, lackingBeyond(commit, unjudged)));
            return build.isPresent() ? judgementWorks() : judgementFails("The checkout " + checkout + " does not know the installed build " + recorded + ".");
        } catch (ProgramFailure unreadable) {
            return judgementFails("Could not judge the installed build " + recorded + ": " + unreadable.getMessage());
        }
    }

    private boolean judgementWorks() {
        failing.set(false);
        return true;
    }

    private boolean judgementFails(String why) {
        if (failing.compareAndSet(false, true)) {
            LOG.warn("{}", why);
        }
        return false;
    }

    private Set<String> lackingBeyond(String build, List<String> changes) {
        Set<String> known = git.knownCommitsAmong(checkout, wellFormed(changes));
        Set<String> beyond = git.commitsReachableFromAnyOf(checkout, known, build);
        return changes.stream().filter(change -> isLacking(change, known, beyond)).collect(Collectors.toSet());
    }

    private static List<String> wellFormed(List<String> changes) {
        return changes.stream().filter(change -> COMMIT.matcher(change).matches()).toList();
    }

    private static boolean isLacking(String change, Set<String> known, Set<String> beyond) {
        return !known.contains(change) || beyond.contains(change);
    }

    private record Reading(String recorded, Map<String, Boolean> lacking) {

        boolean isJudged(String change) {
            return lacking.containsKey(change);
        }

        void remember(List<String> judged, Set<String> lackingOnes) {
            judged.forEach(change -> lacking.put(change, lackingOnes.contains(change)));
        }

        Set<String> lackingAmong(Collection<String> changes) {
            return changes.stream().filter(change -> lacking.getOrDefault(change, false)).collect(Collectors.toSet());
        }
    }
}
