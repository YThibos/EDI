package io.github.ythibos.edi.adapter.runtime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.adapter.git.Git;
import io.github.ythibos.edi.adapter.git.WorkersClones;
import io.github.ythibos.edi.adapter.git.WorkersCopy;
import io.github.ythibos.edi.adapter.process.ExternalPrograms;
import io.github.ythibos.edi.application.port.WorkerRuntime.Launch;
import io.github.ythibos.edi.application.port.WorkerRuntime.Login;
import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.dispatch.EffortLevel;
import io.github.ythibos.edi.domain.dispatch.ModelId;
import io.github.ythibos.edi.domain.dispatch.Route;
import io.github.ythibos.edi.domain.guard.ForgeLogins;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.worker.LaunchKind;
import io.github.ythibos.edi.domain.worker.LoginName;
import io.github.ythibos.edi.domain.worker.PermissionMode;
import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.InstalledPrograms;
import io.github.ythibos.edi.testing.Patience;
import io.github.ythibos.edi.testing.StandInScripts;
import io.github.ythibos.edi.testing.TestProcesses;

@Tag("adapter")
class WorkerHoldsNoForgeLoginTest {

    private static final String KEPT_LOGIN = "the-keepers-login";
    private static final String FORGE = "https://github.com/example-owner/harness";

    @RegisterExtension
    private final TestProcesses processes = new TestProcesses();

    @TempDir
    private Path directory;

    private Path copy;

    @BeforeEach
    void makeACopyOfAProjectWhosePersonIsLoggedInToItsForge() throws IOException {
        Path gh = Files.createDirectories(directory.resolve("gh"));
        Files.writeString(gh.resolve("hosts.yml"), "github.com:\n    oauth_token: " + KEPT_LOGIN + "\n    user: keeper\n");
        Path glab = Files.createDirectories(directory.resolve("glab-cli"));
        Files.writeString(glab.resolve("config.yml"), "hosts:\n    gitlab.com:\n        token: " + KEPT_LOGIN + "\n");
        Files.setPosixFilePermissions(glab.resolve("config.yml"), PosixFilePermissions.fromString("rw-------"));
        Files.writeString(directory.resolve(".gitconfig"), "[credential]\n\thelper = \"!printf 'username=keeper\\\\npassword=" + KEPT_LOGIN + "\\\\n'; true\"\n");
        FixtureRepository clone = FixtureRepository.initialise(Files.createDirectories(directory.resolve("upstream"))).write("lamp.txt", "brass\n")
                .commit("HRN-3 Fit the lamp").clonedInto(directory.resolve("clone"));
        Path objects = directory.resolve("objects/harness.git");
        WorkersClones clones = new WorkersClones(new Git(new ExternalPrograms()));
        WorkersCopy made = new WorkersCopy(clone.root(), directory.resolve("copies/fit-lamp"), new TaskId("fit-lamp"), BranchName.parse("feature/HRN-3"));
        clones.cloneFrom(objects, made, "origin/main");
        clones.readTheForgeThroughTheCore(objects, made, FORGE);
        copy = made.directory();
    }

    @Test
    void reportsNoLoginOfTheForgesClientsAndShowsNoTokenInItsEnvironment() throws Exception {
        assumeTrue(InstalledPrograms.answers("gh", "--version"), "gh is not installed");

        assertThat(ranAsThePerson("gh", "auth", "status")).contains("github.com");
        assertThat(ranAsTheWorker("gh auth status")).contains("You are not logged into any GitHub hosts").doesNotContain(KEPT_LOGIN);
        assertThat(ranAsTheWorker("env")).doesNotContain(KEPT_LOGIN).doesNotContain("GH_TOKEN", "GITHUB_TOKEN", "GITLAB_TOKEN", "ASKPASS", "SSH_AUTH_SOCK", "GIT_SSH");
    }

    @Test
    void getsNoCredentialFromGitForTheForge() throws Exception {
        String asking = "printf 'protocol=https\\nhost=github.com\\n\\n' | git credential fill";

        assertThat(ranAsThePerson("sh", "-c", asking)).contains("password=" + KEPT_LOGIN);
        assertThat(ranAsTheWorker(asking)).contains("terminal prompts disabled").doesNotContain(KEPT_LOGIN);
    }

    private String ranAsTheWorker(String script) throws IOException, InterruptedException {
        Path claude = StandInScripts.installed(directory.resolve("claude"), "#!/bin/sh\n" + script + "\n");
        Launch launch = new Launch(new TaskId("fit-lamp"), LaunchKind.DISPATCH, UUID.randomUUID(), new Route(new ModelId("claude-opus-5-5"), EffortLevel.HIGH),
                new Login(LoginName.DEFAULT, null), copy, directory.resolve("clone"), directory, directory,
                ForgeLogins.readFrom(directory.resolve("no-forge-logins").toString()), List.of(), PermissionMode.BYPASS, "Read the brief.");
        List<String> words = ClaudeCommandLine.of(claude.toString(), "mise", false, launch, directory.resolve("settings.json"), "Work.", Set.of());
        Map<String, String> carried = Map.of("GH_TOKEN", KEPT_LOGIN, "GITHUB_TOKEN", KEPT_LOGIN, "GITLAB_TOKEN", KEPT_LOGIN, "GIT_ASKPASS", "/bin/echo",
                "SSH_AUTH_SOCK", directory.resolve("agent").toString(), "GIT_SSH_COMMAND", "ssh -i " + directory.resolve("key"));
        return ran(copy, Stream.of(carried, ClaudeCommandLine.windowEnvironment(launch)).toList(), words);
    }

    private String ranAsThePerson(String... command) throws IOException, InterruptedException {
        return ran(directory, List.of(), List.of(command));
    }

    private String ran(Path place, List<Map<String, String>> environments, List<String> command) throws IOException, InterruptedException {
        ProcessBuilder program = new ProcessBuilder(command).directory(place.toFile()).redirectErrorStream(true);
        program.environment().clear();
        program.environment().putAll(Map.of("PATH", System.getenv("PATH"), "HOME", directory.toString(), "XDG_CONFIG_HOME", directory.toString()));
        environments.forEach(program.environment()::putAll);
        Process running = processes.register(program.start());
        running.getOutputStream().close();
        String output = new String(running.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(running.waitFor(Patience.FOR_REAL_WORK.toSeconds(), TimeUnit.SECONDS)).isTrue();
        return output;
    }
}
