package io.github.ythibos.edi.adapter.home;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.dispatch.DispatchCategory;
import io.github.ythibos.edi.domain.dispatch.DispatchRules;
import io.github.ythibos.edi.domain.dispatch.EffortLevel;
import io.github.ythibos.edi.domain.dispatch.ModelId;
import io.github.ythibos.edi.domain.dispatch.ProjectOverride;
import io.github.ythibos.edi.domain.dispatch.Route;
import io.github.ythibos.edi.domain.dispatch.UrgentRoute;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.task.TaskSize;
import io.github.ythibos.edi.testing.ExampleHome;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Tag("adapter")
class DispatchRulesFileTest {

    @TempDir
    private Path home;

    @Test
    void carriesOldReasonsIntoTheCategoriesAndOverridesTheyBelongTo() throws IOException {
        String example = ExampleHome.file("config/dispatch-rules.json");
        DispatchRulesFile rules = new DispatchRulesFile(new EdiHome(home), new JsonMapper());

        String carried = rules.withWhatItLacks(example, example,
                Map.of(CategoryId.RESEARCH, List.of("Plans decide rounds.", "Findings aim later work.")),
                Map.of(new ProjectName("EDI"), List.of("The strongest model.")));
        Files.createDirectories(home.resolve("config"));
        Files.writeString(home.resolve("config/dispatch-rules.json"), carried);

        assertThat(rules.withWhatItLacks(example, example, Map.of(), Map.of())).isEqualTo(example);
        assertThat(rules.validatedAgainst(MachineProfile.workerRosterIn(ExampleHome.file("config/machine.yaml"))).categories())
                .filteredOn(category -> category.id().equals(CategoryId.RESEARCH)).extracting(DispatchCategory::why).singleElement().asString()
                .endsWith("diagnosis costs a whole implementation round. The old harness's routing rules for this work said: Plans decide rounds."
                        + " Findings aim later work.");
        assertThat(carried).contains("nothing more, nothing less. The old harness's routing rules for this work said: The strongest model.");
    }

    @Test
    void keepsEveryValueTheHomeHoldsAndAddsOnlyWhatItLacks() throws IOException {
        String example = ExampleHome.file("config/dispatch-rules.json");
        DispatchRulesFile rules = new DispatchRulesFile(new EdiHome(home), new JsonMapper());
        String tuned = """
                {
                  "schema": "edi-dispatch.v2",
                  "categories": [
                    { "id": "research", "when": "Tuned.", "use": { "model": "claude-sonnet-5-5", "effort": "low" }, "why": "Tuned on the shadow run." }
                  ]
                }
                """;
        Map<CategoryId, List<String>> reasons = Map.of(CategoryId.RESEARCH, List.of("Plans decide rounds."));

        String merged = rules.withWhatItLacks(tuned, example, reasons, Map.of(new ProjectName("EDI"), List.of("The strongest model.")));
        JsonNode research = categoryOf(merged, "research");

        assertThat(research.path("use").path("effort").asString()).isEqualTo("low");
        assertThat(new JsonMapper().readTree(merged).path("pipeline")).isEqualTo(new JsonMapper().readTree(example).path("pipeline"));
        assertThat(new JsonMapper().readTree(merged).path("urgent")).isEqualTo(new JsonMapper().readTree(example).path("urgent"));
        assertThat(research.path("why").asString())
                .isEqualTo("Tuned on the shadow run. The old harness's routing rules for this work said: Plans decide rounds.");
        assertThat(new JsonMapper().readTree(merged).path("categories").valueStream().map(category -> category.path("id").asString()).toList())
                .containsAll(new JsonMapper().readTree(example).path("categories").valueStream().map(category -> category.path("id").asString())
                        .toList());
        assertThat(rules.withWhatItLacks(merged, example, reasons, Map.of(new ProjectName("EDI"), List.of("The strongest model."))))
                .isEqualTo(merged);
    }

    @Test
    void readsTheCategoriesAProjectOverrideCoversAndThePipelinesAgent() throws IOException {
        Files.createDirectories(home.resolve("config"));
        Files.writeString(home.resolve("config/dispatch-rules.json"), ExampleHome.file("config/dispatch-rules.json"));

        DispatchRules rules = new DispatchRulesFile(new EdiHome(home), new JsonMapper())
                .validatedAgainst(MachineProfile.workerRosterIn(ExampleHome.file("config/machine.yaml")));

        assertThat(rules.projectOverrides()).extracting(ProjectOverride::categories).last().asInstanceOf(InstanceOfAssertFactories.COLLECTION)
                .containsExactlyInAnyOrder(CategoryId.RESEARCH, CategoryId.IMPLEMENTATION, CategoryId.IMPLEMENTATION_UNPLANNED, CategoryId.BUGFIX);
        assertThat(rules.projectOverrides()).first().satisfies(small -> {
            assertThat(small.categories()).containsExactlyInAnyOrder(CategoryId.IMPLEMENTATION, CategoryId.BUGFIX);
            assertThat(small.sizes()).containsExactlyInAnyOrder(TaskSize.XS, TaskSize.S);
            assertThat(small.route()).isEqualTo(new Route(new ModelId("claude-sonnet-5-5"), EffortLevel.HIGH));
            assertThat(small.why()).startsWith("The captain asked for a rule that puts small items on Sonnet instead of Opus");
        });
        assertThat(rules.urgentRouteIfNamed()).map(UrgentRoute::route).contains(new Route(new ModelId("claude-opus-5-5"), EffortLevel.HIGH));
        assertThat(rules.pipelineAgent().route()).isEqualTo(new Route(new ModelId("claude-opus-5-5"), EffortLevel.HIGH));
    }

    @Test
    void refusesAnUrgentRouteWithoutAReasonOrOnAModelTheMachineDoesNotAllowNamingTheFile() throws IOException {
        Files.createDirectories(home.resolve("config"));
        Path file = home.resolve("config/dispatch-rules.json");

        assertThatThrownBy(() -> rulesWithTheUrgentEntry(file, "{ \"use\": { \"model\": \"claude-opus-5-5\", \"effort\": \"high\" } }"))
                .isInstanceOf(InvalidConfiguration.class).hasMessage(file + " is refused: The urgent entry states no why.");
        assertThatThrownBy(() -> rulesWithTheUrgentEntry(file, "{ \"use\": { \"model\": \"claude-opus-9\", \"effort\": \"high\" }, \"why\": \"Strong.\" }"))
                .isInstanceOf(InvalidConfiguration.class)
                .hasMessageStartingWith(file + " is refused: The urgent entry runs claude-opus-9, which the machine profile does not allow; it allows ");
        assertThatThrownBy(() -> rulesWithTheUrgentEntry(file, "{ \"why\": \"Strong.\" }"))
                .isInstanceOf(InvalidConfiguration.class).hasMessage(file + " is refused: The urgent entry names no model to run on.");
    }

    private DispatchRules rulesWithTheUrgentEntry(Path file, String urgent) throws IOException {
        Files.writeString(file, ExampleHome.file("config/dispatch-rules.json").replace("\"urgent\": {", "\"urgent\": " + urgent + ",\n  \"replaced\": {"));
        return new DispatchRulesFile(new EdiHome(home), new JsonMapper())
                .validatedAgainst(MachineProfile.workerRosterIn(ExampleHome.file("config/machine.yaml")));
    }

    @Test
    void refusesASizeItDoesNotKnowNamingTheFile() throws IOException {
        Files.createDirectories(home.resolve("config"));
        Path file = home.resolve("config/dispatch-rules.json");
        Files.writeString(file, ExampleHome.file("config/dispatch-rules.json").replace("\"sizes\": [\"XS\", \"S\"]", "\"sizes\": [\"XS\", \"XXL\"]"));
        DispatchRulesFile rules = new DispatchRulesFile(new EdiHome(home), new JsonMapper());

        assertThatThrownBy(() -> rules.validatedAgainst(MachineProfile.workerRosterIn(ExampleHome.file("config/machine.yaml"))))
                .isInstanceOf(InvalidConfiguration.class)
                .hasMessage(file + " is refused: The override for EDI covers the size XXL, which is no task size; the sizes are XS, S, M, L.");
    }

    @Test
    void refusesACategoryEntryThatNamesSizesAndMoreThanItsRoute() throws IOException {
        Files.createDirectories(home.resolve("config"));
        Path file = home.resolve("config/dispatch-rules.json");
        Files.writeString(file, ExampleHome.file("config/dispatch-rules.json").replace("\"categories\": [\n", """
                "categories": [
                    { "id": "documentation", "sizes": ["XS"], "branch": "chore", "use": { "model": "claude-haiku-5-5" }, "why": "A typo." },
                """));
        DispatchRulesFile rules = new DispatchRulesFile(new EdiHome(home), new JsonMapper());

        assertThatThrownBy(() -> rules.validatedAgainst(MachineProfile.workerRosterIn(ExampleHome.file("config/machine.yaml"))))
                .isInstanceOf(InvalidConfiguration.class)
                .hasMessage(file + " is refused: The category documentation of size XS only routes those sizes; its when, branch and research first"
                        + " belong to the entry for documentation without sizes.");
    }

    private static JsonNode categoryOf(String rules, String id) {
        return new JsonMapper().readTree(rules).path("categories").valueStream().filter(category -> category.path("id").asString().equals(id))
                .findFirst().orElseThrow();
    }
}
