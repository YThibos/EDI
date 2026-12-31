package io.github.ythibos.edi.application.update;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.adapter.git.Git;
import io.github.ythibos.edi.adapter.process.ProgramFailure;

@Service
public class InstalledBuild {

    private static final Pattern COMMIT = Pattern.compile("[0-9a-f]{7,64}");

    private final EdiHome home;
    private final Path checkout;
    private final Git git;
    private volatile Reading reading = new Reading("", Map.of());

    public InstalledBuild(EdiHome home, @Value("${edi.checkout}") Path checkout, Git git) {
        this.home = home;
        this.checkout = checkout;
        this.git = git;
    }

    public Optional<Set<String>> lacking(Collection<String> changes) {
        Optional<String> recorded = recordedCommit();
        if (recorded.isEmpty()) {
            return Optional.empty();
        }
        Reading current = readingOf(recorded.get());
        List<String> unjudged = changes.stream().filter(change -> !current.lacking().containsKey(change)).distinct().toList();
        if (!unjudged.isEmpty() && !judge(recorded.get(), unjudged, current)) {
            return Optional.empty();
        }
        return Optional.of(changes.stream().filter(change -> current.lacking().get(change)).collect(Collectors.toSet()));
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
            if (build.isEmpty()) {
                return false;
            }
            Set<String> wellFormed = new HashSet<>(unjudged.stream().filter(change -> COMMIT.matcher(change).matches()).toList());
            Set<String> known = git.knownCommitsAmong(checkout, wellFormed);
            Set<String> beyond = git.commitsReachableFromAnyOf(checkout, known, build.get());
            unjudged.forEach(change -> current.lacking().put(change, !known.contains(change) || beyond.contains(change)));
            return true;
        } catch (ProgramFailure unreadable) {
            return false;
        }
    }

    private Optional<String> recordedCommit() {
        try {
            return Optional.of(Files.readString(home.installedBuildRecord()).strip()).filter(commit -> !commit.isEmpty());
        } catch (IOException unrecorded) {
            return Optional.empty();
        }
    }

    private record Reading(String recorded, Map<String, Boolean> lacking) {
    }
}
