package io.github.ythibos.edi.adapter.runtime;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.application.port.WorkerRuntime.Login;
import io.github.ythibos.edi.domain.worker.LoginName;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Tag("adapter")
class ClaudeWorkspaceTrustTest {

    @TempDir
    private Path directory;

    private Path configuration;
    private Path copy;
    private Path taskDirectory;
    private ClaudeWorkspaceTrust trust;

    @BeforeEach
    void prepareALoginThatTrustsNothingUnderTheWorkersRoot() throws IOException {
        Path place = directory.toRealPath();
        configuration = Files.createDirectories(place.resolve("home")).resolve(".claude.json");
        Files.writeString(configuration, "{\"numStartups\": 3, \"projects\": {\"/elsewhere\": {\"allowedTools\": []}}}");
        copy = Files.createDirectories(place.resolve("work/copies/harness/fit-lamp"));
        taskDirectory = Files.createDirectories(place.resolve("work/tasks/fit-lamp"));
        trust = new ClaudeWorkspaceTrust(new ClaudeLoginFiles(place.resolve("home")), new JsonMapper());
    }

    @Test
    void trustsTheNamedDirectoriesAndNoOtherAndKeepsTheRestOfTheConfiguration() throws IOException {
        trust.trust(List.of(copy, taskDirectory), defaultLogin());

        assertThat(trustedDirectories()).containsExactlyInAnyOrder(copy.toString(), taskDirectory.toString());
        assertThat(configuration().path("numStartups").asInt()).isEqualTo(3);
        assertThat(configuration().path("projects").path("/elsewhere").has("allowedTools")).isTrue();
    }

    @Test
    void addsOnlyTheTrustThatIsMissingAndLeavesAConfigurationThatHasItAllUntouched() throws IOException {
        trust.trust(List.of(copy), defaultLogin());
        trust.trust(List.of(copy, taskDirectory), defaultLogin());
        Object written = Files.getAttribute(configuration, "unix:ino");

        trust.trust(List.of(copy, taskDirectory), defaultLogin());

        assertThat(trustedDirectories()).containsExactlyInAnyOrder(copy.toString(), taskDirectory.toString());
        assertThat(Files.getAttribute(configuration, "unix:ino")).isEqualTo(written);
    }

    @Test
    void namesADirectoryReachedThroughALinkByItsRealPathAsClaudeCodeDoes() throws IOException {
        Path linkedRoot = Files.createSymbolicLink(copy.resolveSibling("linked-work"), taskDirectory.getParent().getParent());

        trust.trust(List.of(linkedRoot.resolve("tasks/fit-lamp")), defaultLogin());

        assertThat(trustedDirectories()).containsExactly(taskDirectory.toString());
    }

    private static Login defaultLogin() {
        return new Login(LoginName.DEFAULT, null);
    }

    private List<String> trustedDirectories() throws IOException {
        JsonNode projects = configuration().path("projects");
        return projects.propertyNames().stream().filter(name -> projects.path(name).path("hasTrustDialogAccepted").asBoolean(false)).toList();
    }

    private JsonNode configuration() throws IOException {
        return new JsonMapper().readTree(Files.readString(configuration));
    }
}
