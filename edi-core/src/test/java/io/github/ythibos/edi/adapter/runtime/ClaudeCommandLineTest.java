package io.github.ythibos.edi.adapter.runtime;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.EnumSource.Mode;

import io.github.ythibos.edi.application.port.WorkerRuntime.Launch;
import io.github.ythibos.edi.application.port.WorkerRuntime.Login;
import io.github.ythibos.edi.domain.dispatch.EffortLevel;
import io.github.ythibos.edi.domain.dispatch.ModelId;
import io.github.ythibos.edi.domain.dispatch.Route;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.worker.LaunchKind;
import io.github.ythibos.edi.domain.worker.LoginName;
import io.github.ythibos.edi.domain.worker.PermissionMode;

class ClaudeCommandLineTest {

    private static final Path PLACE = Path.of("/work");
    private static final String[] FORGE_LOGINS = {"GH_TOKEN", "GITHUB_TOKEN", "GH_ENTERPRISE_TOKEN", "GITHUB_ENTERPRISE_TOKEN", "GITLAB_TOKEN",
        "GITLAB_ACCESS_TOKEN", "OAUTH_TOKEN", "GIT_ASKPASS", "SSH_ASKPASS", "SSH_AUTH_SOCK", "GIT_SSH", "GIT_SSH_COMMAND"};

    @ParameterizedTest
    @EnumSource(names = {"DISPATCH", "RESUME", "FRESH"})
    void startsAWorkerWithoutTheForgeLoginsItsTmuxServerMayCarryWhateverTheCoreInherited(LaunchKind kind) {
        assertThat(unsetBefore(kind)).contains(FORGE_LOGINS);
    }

    @ParameterizedTest
    @EnumSource(names = {"DISPATCH", "RESUME", "FRESH"}, mode = Mode.EXCLUDE)
    void leavesTheEnvironmentOfAReviewToItsOwnLaunch(LaunchKind kind) {
        assertThat(unsetBefore(kind)).doesNotContain(FORGE_LOGINS);
    }

    private static List<String> unsetBefore(LaunchKind kind) {
        List<String> words = ClaudeCommandLine.of("claude", "mise", false, launch(kind), PLACE.resolve("settings.json"), "Work.", Set.of("PATH"));
        List<String> launching = words.subList(0, words.indexOf("claude"));
        assertThat(launching).startsWith("env");
        return IntStream.range(1, launching.size()).filter(word -> launching.get(word - 1).equals("-u")).mapToObj(launching::get).toList();
    }

    private static Launch launch(LaunchKind kind) {
        return new Launch(new TaskId("fit-lamp"), kind, UUID.randomUUID(), new Route(new ModelId("claude-opus-5-5"), EffortLevel.HIGH),
                new Login(LoginName.DEFAULT, null), PLACE, PLACE, PLACE, PLACE, Map.of(), List.of(), PermissionMode.BYPASS, "Read the brief.");
    }
}
