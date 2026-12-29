package io.github.ythibos.edi.application.dispatch;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.domain.authority.CallingSession;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.testing.ExampleHome;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

@Tag("adapter")
class RewriteBriefTest {

    private static final String SPEC = "Fit the lamp; the hall switch also dims it, with a test for the dimmer.";
    private static final String SCOPE_NOTE = "Scope addition: the porch lamp gets the same dimmer, with a test.";
    private static final String RULES = "config/dispatch-rules.json";
    private static final CategoryId DOCUMENTATION = new CategoryId("documentation");
    private static final String IMPLEMENTATION_ON_SONNET = """
            "use": { "model": "claude-sonnet-5-5", "effort": "high" },
                  "why": "The hard reasoning""";

    @TempDir
    private Path directory;

    private TestHome home;

    @BeforeEach
    void prepareAHomeWithProjects() throws IOException {
        home = WorkerFixtures.homeWithProjects(directory);
    }

    @Test
    void givesThePipelineEveryRequirementOfTheSpecSoItsReviewNeverTakesOneForScopeCreep() throws IOException {
        home.storing(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3")));

        dispatch("fit-lamp");

        assertThat(intentOf("fit-lamp")).contains("## Captain's intent\n\nDo the work on fit-lamp.", "## Spec\n\n" + SPEC);
    }

    @Test
    void carriesAScopeNoteAddedAfterTheDispatchIntoTheIntentAndTheBrief() throws IOException {
        home.storing(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3")));
        dispatch("fit-lamp");

        home.noteTask().note(TaskReference.parse("fit-lamp"), SCOPE_NOTE, Actor.PRIMARY);

        assertThat(intentOf("fit-lamp")).contains("Do the work on fit-lamp.\n\n" + SCOPE_NOTE + "\n\n## Spec\n\n" + SPEC);
        assertThat(briefOf("fit-lamp")).contains("## Captain's intent\n\nDo the work on fit-lamp.\n\n"
                + SCOPE_NOTE + "\n\n## Spec");
    }

    @Test
    void keepsNamingTheRuleThatChoseTheWorkersModelWhileTheRulesStillChooseIt() throws IOException {
        home.storing(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3")));
        dispatch("fit-lamp");

        home.noteTask().note(TaskReference.parse("fit-lamp"), SCOPE_NOTE, Actor.PRIMARY);

        assertThat(briefOf("fit-lamp")).contains("- Model: claude-sonnet-5-5 at high, chosen by the category implementation\n");
    }

    @Test
    void namesTheModelTheWorkerWasLaunchedOnWhenTheRulesNowChooseAnother() throws IOException {
        home.storing(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3")));
        dispatch("fit-lamp");
        home.writing(RULES, ExampleHome.file(RULES).replace(IMPLEMENTATION_ON_SONNET, IMPLEMENTATION_ON_SONNET.replace("claude-sonnet-5-5", "claude-opus-5-5")));

        home.noteTask().note(TaskReference.parse("fit-lamp"), SCOPE_NOTE, Actor.PRIMARY);

        assertThat(briefOf("fit-lamp")).contains("- Model: claude-sonnet-5-5 at high, as at its launch\n", SCOPE_NOTE);
    }

    @Test
    void savesANoteOnceAndNamesTheLaunchedModelWhenTheRulesNoLongerLoad() throws IOException {
        home.storing(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3")));
        dispatch("fit-lamp");
        home.writing(RULES, "{ \"schema\": ");

        home.noteTask().note(TaskReference.parse("fit-lamp"), SCOPE_NOTE, Actor.PRIMARY);

        assertThat(home.tasks().get(new TaskId("fit-lamp")).notes()).isEqualTo("Do the work on fit-lamp.\n\n" + SCOPE_NOTE);
        assertThat(briefOf("fit-lamp")).contains("- Model: claude-sonnet-5-5 at high, as at its launch\n", SCOPE_NOTE);
    }

    @Test
    void savesANoteOnceAndNamesTheLaunchedModelWhenTheRulesNoLongerHoldItsCategory() throws IOException {
        home.storing(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3")));
        dispatch("fit-lamp", DOCUMENTATION);
        home.writing(RULES, withoutTheCategory(ExampleHome.file(RULES), DOCUMENTATION));

        home.noteTask().note(TaskReference.parse("fit-lamp"), SCOPE_NOTE, Actor.PRIMARY);

        assertThat(home.tasks().get(new TaskId("fit-lamp")).notes()).isEqualTo("Do the work on fit-lamp.\n\n" + SCOPE_NOTE);
        assertThat(briefOf("fit-lamp")).contains("- Model: claude-sonnet-5-5 at low, as at its launch\n", SCOPE_NOTE);
    }

    @Test
    void writesNoBriefForATaskNotYetDispatched() {
        home.storing(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3")));

        home.noteTask().note(TaskReference.parse("fit-lamp"), SCOPE_NOTE, Actor.PRIMARY);

        assertThat(taskDirectory("fit-lamp").resolve("brief.md")).doesNotExist();
        assertThat(taskDirectory("fit-lamp").resolve("intent.md")).doesNotExist();
    }

    @Test
    void leavesTheBriefOfADoneTaskAsItWasWritten() throws IOException {
        home.storing(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3")));
        dispatch("fit-lamp");
        String written = intentOf("fit-lamp");
        home.markDone(new TaskId("fit-lamp"));

        home.noteTask().note(TaskReference.parse("fit-lamp"), SCOPE_NOTE, Actor.PRIMARY);

        assertThat(intentOf("fit-lamp")).isEqualTo(written);
    }

    private void dispatch(String task) {
        dispatch(task, CategoryId.IMPLEMENTATION);
    }

    private void dispatch(String task, CategoryId category) {
        home.dispatchTask().dispatch(TaskReference.parse(task), new DispatchRequest(category, SPEC, List.of(), null), CallingSession.UNNAMED,
                Actor.PRIMARY);
    }

    private static String withoutTheCategory(String rules, CategoryId category) {
        JsonMapper json = new JsonMapper();
        ObjectNode document = (ObjectNode) json.readTree(rules);
        ArrayNode kept = document.arrayNode();
        document.get("categories").valueStream().filter(entry -> !entry.get("id").asString().equals(category.toString())).forEach(kept::add);
        document.set("categories", kept);
        return json.writeValueAsString(document);
    }

    private String intentOf(String task) throws IOException {
        return Files.readString(taskDirectory(task).resolve("intent.md"));
    }

    private String briefOf(String task) throws IOException {
        return Files.readString(taskDirectory(task).resolve("brief.md"));
    }

    private Path taskDirectory(String task) {
        return home.workersRoot().taskDirectory(new TaskId(task));
    }
}
