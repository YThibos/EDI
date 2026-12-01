package io.github.ythibos.edi.adapter.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.StreamSupport;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.adapter.process.ExternalPrograms;
import io.github.ythibos.edi.domain.dispatch.EffortLevel;
import io.github.ythibos.edi.domain.dispatch.ModelId;
import io.github.ythibos.edi.domain.dispatch.Route;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.dataformat.yaml.YAMLMapper;

@Tag("adapter")
class NoMistakesPipelineTest {

    private static final JsonMapper JSON = new JsonMapper();
    private static final Route OPUS_HIGH = new Route(new ModelId("claude-opus-5-5"), EffortLevel.HIGH);

    @TempDir
    private Path directory;

    @Test
    void runsEachLaunchsAgentWithTheAssistantsAttributionSwitchedOff() throws IOException {
        Path pipelineHome = Files.createDirectories(directory.resolve("no-mistakes"));
        Files.writeString(pipelineHome.resolve("config.yaml"), "agent: auto\n");
        NoMistakesPipeline pipeline = new NoMistakesPipeline(new ExternalPrograms(), JSON, "", pipelineHome, new EdiHome(directory.resolve("edi home")));

        pipeline.runAgentOn(OPUS_HIGH);
        Path settings = settingsNamedIn(pipelineHome);
        Files.writeString(settings, "{}\n");
        pipeline.runAgentOn(OPUS_HIGH);

        assertThat(JSON.readTree(Files.readString(settingsNamedIn(pipelineHome))).path("attribution"))
                .hasToString("{\"commit\":\"\",\"pr\":\"\",\"sessionUrl\":false}");
    }

    private static Path settingsNamedIn(Path pipelineHome) throws IOException {
        JsonNode claude = new YAMLMapper().readTree(Files.readString(pipelineHome.resolve("config.yaml"))).path("agent_args_override").path("claude");
        List<String> arguments = StreamSupport.stream(claude.spliterator(), false).map(JsonNode::asString).toList();
        return Path.of(arguments.get(arguments.indexOf("--settings") + 1));
    }
}
