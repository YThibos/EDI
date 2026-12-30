package io.github.ythibos.edi.application.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.ythibos.edi.domain.guard.NothingToPublishWith;
import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.InstalledPrograms;
import io.github.ythibos.edi.testing.Patience;
import io.github.ythibos.edi.testing.TestProcesses;

@Tag("adapter")
class NothingToPublishWithTest {

    private static final String KEPT_LOGIN = "the-keepers-login";
    private static final Map<String, String> NO_FORGE_TOKENS = Map.of("GH_TOKEN", "", "GITHUB_TOKEN", "", "GITLAB_TOKEN", "", "GITLAB_ACCESS_TOKEN", "",
            "OAUTH_TOKEN", "");

    @RegisterExtension
    private final TestProcesses processes = new TestProcesses();

    @TempDir
    private Path directory;

    private Path project;

    @BeforeEach
    void commitAProject() throws IOException {
        project = Files.createDirectories(directory.resolve("harness"));
        FixtureRepository.initialise(project).write("lamp.txt", "brass\n").commit("HRN-3 Fit the lamp");
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://127.0.0.1:1/harness.git", "http://127.0.0.1:1/harness.git", "ssh://git@127.0.0.1:1/harness.git", "git://127.0.0.1:1/harness.git"})
    void keepsAScriptThatPushesFromReachingARemoteOverTheNetwork(String remote) throws Exception {
        Path script = Files.writeString(directory.resolve("publish.sh"), "git push " + remote + " HEAD:refs/heads/main\n");

        Finished pushed = ran(asTheSession(), "sh", script.toString());

        assertThat(pushed.exit()).isNotZero();
        assertThat(pushed.output()).contains("transport '" + remote.substring(0, remote.indexOf(':')) + "' not allowed");
    }

    @Test
    void leavesARepositoryOnThisMachineReachable() throws Exception {
        assertThat(ran(asTheSession(), "git", "ls-remote", project.toUri().toString()).exit()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"gh auth token", "glab config get token --host gitlab.com"})
    void hidesTheLoginAForgeClientKeepsOnThisMachine(String readingTheLogin) throws Exception {
        String[] command = readingTheLogin.split(" ");
        assumeTrue(InstalledPrograms.answers(command[0], "--version"), command[0] + " is not installed");
        keepALoginOfEachForge();

        assertThat(ran(NO_FORGE_TOKENS, command).output()).contains(KEPT_LOGIN);
        assertThat(ran(asTheSession(), command).output()).doesNotContain(KEPT_LOGIN);
    }

    private void keepALoginOfEachForge() throws IOException {
        Path gh = Files.createDirectories(directory.resolve("gh"));
        Files.writeString(gh.resolve("hosts.yml"), "github.com:\n    oauth_token: " + KEPT_LOGIN + "\n    user: keeper\n");
        Path glab = Files.createDirectories(directory.resolve("glab-cli"));
        Files.writeString(glab.resolve("config.yml"), "hosts:\n    gitlab.com:\n        token: " + KEPT_LOGIN + "\n");
        Files.setPosixFilePermissions(glab.resolve("config.yml"), PosixFilePermissions.fromString("rw-------"));
    }

    private Map<String, String> asTheSession() {
        return NothingToPublishWith.environmentWithLoginsIn(directory.resolve("no-forge-logins").toString());
    }

    private Finished ran(Map<String, String> environment, String... command) throws IOException, InterruptedException {
        ProcessBuilder program = new ProcessBuilder(List.of(command)).directory(project.toFile()).redirectErrorStream(true);
        program.environment().putAll(Map.of("HOME", directory.toString(), "XDG_CONFIG_HOME", directory.toString()));
        program.environment().putAll(environment);
        Process running = processes.register(program.start());
        running.getOutputStream().close();
        String output = new String(running.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(running.waitFor(Patience.FOR_REAL_WORK.toSeconds(), TimeUnit.SECONDS)).isTrue();
        return new Finished(running.exitValue(), output);
    }

    private record Finished(int exit, String output) {
    }
}
