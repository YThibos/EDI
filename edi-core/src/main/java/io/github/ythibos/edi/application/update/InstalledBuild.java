package io.github.ythibos.edi.application.update;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.adapter.git.Git;

@Service
public class InstalledBuild {

    private final EdiHome home;
    private final Path checkout;
    private final Git git;
    private final Map<Holding, Boolean> holdings = new ConcurrentHashMap<>();

    public InstalledBuild(EdiHome home, @Value("${edi.checkout}") Path checkout, Git git) {
        this.home = home;
        this.checkout = checkout;
        this.git = git;
    }

    public Optional<String> commit() {
        return recordedCommit().flatMap(recorded -> git.commitAt(checkout, recorded));
    }

    public boolean holds(String build, String change) {
        return holdings.computeIfAbsent(new Holding(build, change), holding -> git.isAncestor(checkout, holding.change(), holding.build()));
    }

    private Optional<String> recordedCommit() {
        try {
            return Optional.of(Files.readString(home.installedBuildRecord()).strip()).filter(commit -> !commit.isEmpty());
        } catch (IOException unrecorded) {
            return Optional.empty();
        }
    }

    private record Holding(String build, String change) {
    }
}
