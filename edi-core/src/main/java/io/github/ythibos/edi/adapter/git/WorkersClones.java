package io.github.ythibos.edi.adapter.git;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.home.FileTrees;
import io.github.ythibos.edi.adapter.process.ProgramRun;
import io.github.ythibos.edi.domain.delivery.RemoteAddress;

@Component
public class WorkersClones {

    private static final String READABLE_BY_THE_GROUP = "0640";
    private static final String BRANCHES = "refs/heads/";
    private static final String ORIGIN = "origin";
    private static final String ORIGIN_BRANCHES = "refs/remotes/origin/";
    private static final String ORIGIN_HEAD = ORIGIN_BRANCHES + "HEAD";
    private static final String ALTERNATES = "objects/info/alternates";
    private static final String EVERY_CREDENTIAL_HELPER = "credential.helper";
    private static final String NUL = "\0";
    private static final String KEY_AND_VALUE = "\n";
    private static final List<String> SETTINGS_OF_ONE_REPOSITORY = List.of("core.repositoryformatversion", "core.bare", "core.worktree", "core.hookspath",
            "core.filemode", "core.logallrefupdates", "extensions.", "remote.", "branch.", "submodule.", "include.", "includeif.");

    private static final List<String> LOGIN_SETTINGS = List.of("core.askpass", "core.sshcommand");
    private static final List<String> HTTP_LOGINS = List.of(".extraheader", ".cookiefile", ".sslcert", ".sslkey");
    private static final List<String> SECRET_NAMES = List.of("token", "password");

    private final Git git;

    public WorkersClones(Git git) {
        this.git = git;
    }

    public void cloneFrom(Path objects, WorkersCopy copy, String startPoint) {
        placed(copy, unfinished -> {
            startedFrom(objects, copy, unfinished, startPoint);
            git.git(unfinished, "checkout", "--quiet", "-b", copy.branch().toString(), startPoint);
        });
    }

    public void cloneWithoutFilesFrom(Path objects, WorkersCopy copy, String startPoint) {
        placed(copy, unfinished -> {
            startedFrom(objects, copy, unfinished, startPoint);
            git.git(unfinished, "update-ref", BRANCHES + copy.branch(), startPoint);
            git.git(unfinished, "symbolic-ref", "HEAD", BRANCHES + copy.branch());
            git.git(unfinished, "read-tree", "HEAD");
        });
    }

    public void readTheForgeThroughTheCore(Path objects, WorkersCopy copy, String publishedAt) {
        git.setIn(copy.configuration(), "remote.origin.url", objects.toString());
        git.setIn(copy.configuration(), "remote.origin.pushurl", RemoteAddress.withoutLogin(publishedAt));
        forgetEveryLoginIn(copy.configuration());
    }

    public void bringUpToDate(Path objects, Path clone) {
        if (Files.isDirectory(objects)) {
            fill(objects, clone);
        }
    }

    public boolean borrowsFrom(Path objects, Path copy) {
        Path gitDirectory = copy.resolve(".git");
        Path alternates = gitDirectory.resolve(ALTERNATES);
        if (!Files.isDirectory(gitDirectory, LinkOption.NOFOLLOW_LINKS) || !Files.isRegularFile(gitDirectory.resolve("config"), LinkOption.NOFOLLOW_LINKS)
                || !Files.isRegularFile(alternates, LinkOption.NOFOLLOW_LINKS)) {
            return false;
        }
        try {
            return Files.readAllLines(alternates).equals(List.of(objects.resolve("objects").toString()));
        } catch (IOException unreadable) {
            return false;
        }
    }

    private void placed(WorkersCopy copy, Consumer<Path> making) {
        Path unfinished = copy.directory().resolveSibling("." + copy.task() + ".new");
        try {
            Files.createDirectories(copy.directory().getParent());
            FileTrees.delete(unfinished);
            making.accept(unfinished);
            Files.move(unfinished, copy.directory(), StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException unwritable) {
            throw new UncheckedIOException(unwritable);
        }
    }

    private void startedFrom(Path objects, WorkersCopy copy, Path unfinished, String startPoint) {
        fill(objects, copy.projectClone());
        git.git(objects, "clone", "--quiet", "--no-checkout", "--shared", objects.toString(), unfinished.toString());
        carryTheSettings(copy.projectClone(), unfinished);
        if (!git.hasRef(unfinished, startPoint)) {
            git.git(unfinished, "fetch", "--quiet", "--no-tags", "--no-write-fetch-head", copy.projectClone().toString(), startPoint);
        }
    }

    private synchronized void fill(Path objects, Path clone) {
        if (!Files.isDirectory(objects)) {
            initialised(objects);
        }
        git.git(objects, "-c", "gc.autoDetach=false", "-c", "maintenance.autoDetach=false", "fetch", "--quiet", "--prune", "--no-write-fetch-head",
                clone.toString(), "+" + ORIGIN_BRANCHES + "*:" + BRANCHES + "*", "^" + ORIGIN_HEAD, "+refs/tags/*:refs/tags/*",
                "+refs/edi/copies/*:refs/edi/copies/*");
        followTheDefaultBranchOf(clone, objects);
    }

    private void initialised(Path objects) {
        Path unfinished = objects.resolveSibling("." + objects.getFileName() + ".new");
        try {
            Files.createDirectories(objects.getParent());
            FileTrees.delete(unfinished);
            git.git(objects.getParent(), "init", "--quiet", "--bare", "--shared=" + READABLE_BY_THE_GROUP, unfinished.toString());
            git.git(unfinished, "config", "gc.pruneExpire", "never");
            Files.move(unfinished, objects, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException unwritable) {
            throw new UncheckedIOException(unwritable);
        }
    }

    private void followTheDefaultBranchOf(Path clone, Path objects) {
        ProgramRun followed = git.run(clone, "symbolic-ref", "--quiet", ORIGIN_HEAD);
        if (followed.succeeded()) {
            git.git(objects, "symbolic-ref", "HEAD", BRANCHES + followed.output().strip().substring(ORIGIN_BRANCHES.length()));
        }
    }

    private void carryTheSettings(Path clone, Path unfinished) {
        Path configuration = unfinished.resolve(".git").resolve("config");
        settingsOf(clone).filter(Setting::concernsMoreThanOneRepository).filter(setting -> !setting.opensTheForge())
                .forEach(setting -> git.addSetting(configuration, setting.key(), setting.value()));
    }

    private Stream<Setting> settingsOf(Path clone) {
        return settingsListedIn(git.git(clone, "config", "--local", "--includes", "--null", "--list"));
    }

    private void forgetEveryLoginIn(Path configuration) {
        settingsListedIn(git.settingsListedIn(configuration)).filter(Setting::opensTheForge).map(Setting::key).distinct()
                .forEach(key -> git.unsetIn(configuration, key));
        git.setIn(configuration, EVERY_CREDENTIAL_HELPER, "");
    }

    private static Stream<Setting> settingsListedIn(String listing) {
        return Stream.of(listing.split(NUL)).filter(entry -> !entry.isEmpty()).map(Setting::read);
    }

    private record Setting(String key, String value) {

        static Setting read(String entry) {
            int separator = entry.indexOf(KEY_AND_VALUE);
            return separator < 0 ? new Setting(entry, "true") : new Setting(entry.substring(0, separator), entry.substring(separator + 1));
        }

        boolean concernsMoreThanOneRepository() {
            return SETTINGS_OF_ONE_REPOSITORY.stream().noneMatch(name()::startsWith);
        }

        boolean opensTheForge() {
            return name().startsWith("credential.") || LOGIN_SETTINGS.contains(name()) || name().startsWith("http.") && HTTP_LOGINS.stream().anyMatch(name()::endsWith)
                    || name().startsWith("url.") && name().contains("@") || RemoteAddress.carriesALogin(key) || RemoteAddress.carriesALogin(value)
                    || SECRET_NAMES.stream().anyMatch(name()::endsWith);
        }

        private String name() {
            return key.toLowerCase(Locale.ROOT);
        }
    }
}
