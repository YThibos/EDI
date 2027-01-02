package io.github.ythibos.edi.behaviour.urgent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.github.ythibos.edi.adapter.store.WakeStore.QueuedWake;
import io.github.ythibos.edi.application.dispatch.DispatchRequest;
import io.github.ythibos.edi.behaviour.decisions.application.EdiAtTheApplicationLayer;
import io.github.ythibos.edi.behaviour.decisions.steps.Scene;
import io.github.ythibos.edi.domain.authority.CallingSession;
import io.github.ythibos.edi.domain.authority.CaptainWordAct;
import io.github.ythibos.edi.domain.authority.Citation;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.delivery.ForgeKind;
import io.github.ythibos.edi.domain.delivery.ForgeRepository;
import io.github.ythibos.edi.domain.delivery.OpenIssue;
import io.github.ythibos.edi.domain.delivery.RegisteredForge;
import io.github.ythibos.edi.domain.dispatch.CaptainOverride;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.dispatch.EffortLevel;
import io.github.ythibos.edi.domain.dispatch.ModelId;
import io.github.ythibos.edi.domain.dispatch.Route;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.primary.PromptId;
import io.github.ythibos.edi.domain.primary.SessionSource;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.wake.Wake;
import io.github.ythibos.edi.domain.wake.WakeKind;
import io.github.ythibos.edi.testing.ExampleHome;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

public class UrgentWorkSteps {

    private static final String PROJECT_ON_GITHUB = """
            projects:
              - name: harness
                validation: edi
                tracker: { kind: edi, projectKey: HRN }
                forge: { kind: github, path: example-owner/harness, account: example-owner }
                base: main
            """;
    private static final RegisteredForge GITHUB = new RegisteredForge(new ForgeRepository(ForgeKind.GITHUB, "github.com", "example-owner/harness"),
            "example-owner");
    private static final CaptainOverride ON_THE_SMALLER_MODEL = new CaptainOverride(new Route(new ModelId("claude-sonnet-5-5"), EffortLevel.HIGH),
            "the smaller model is enough");

    private final Scene scene;
    private final EdiAtTheApplicationLayer edi;
    private final Map<String, String> keys = new LinkedHashMap<>();
    private final Map<String, OpenIssue> urgentItems = new LinkedHashMap<>();

    public UrgentWorkSteps(Scene scene, EdiAtTheApplicationLayer edi) {
        this.scene = scene;
        this.edi = edi;
    }

    @Given("the defect {string}")
    public void theDefect(String task) throws IOException {
        onGitHubWithTheExampleRules().storing(List.of(defect(task)));
    }

    @Given("a worker that builds the defect {string} on the smaller model")
    public void aWorkerThatBuilds(String task) throws IOException {
        WorkerFixtures.servingWorkerOn(onGitHubWithTheExampleRules(), defect(task), CategoryId.BUGFIX);
    }

    @When("the item of {string} becomes urgent")
    public void theItemBecomesUrgent(String task) {
        OpenIssue item = new OpenIssue(keys.get(task) + " Work on " + task, List.of("priority-1-urgent"));
        urgentItems.put(task, item);
        edi.home().forge().holdsTheIssue(GITHUB, item);
    }

    @Given("the repository does not answer")
    public void theRepositoryDoesNotAnswer() {
        edi.home().forge().answersNoIssues();
    }

    @When("the repository answers again")
    public void theRepositoryAnswersAgain() {
        edi.home().forge().answersItsIssuesAgain();
    }

    @When("the captain says {string} to build {string} on a smaller model")
    public void theCaptainSays(String words, String task) {
        UUID session = UUID.randomUUID();
        edi.home().primaryHooks().sessionStarted(session, null, SessionSource.LAUNCH);
        edi.home().primaryHooks().promptSubmitted(session, null, PromptId.UNNAMED, words, null);
        edi.home().captainsWord().record(new CallingSession(session), new Citation.Verbatim(words), TaskReference.parse(task), null,
                CaptainWordAct.SMALLER_MODEL, Actor.PRIMARY);
    }

    @When("EDI is asked to build {string}")
    public void ediIsAskedToBuild(String task) {
        scene.tries(() -> briefOf(task, null));
    }

    @When("EDI is asked to build {string} on the smaller model")
    public void ediIsAskedToBuildOnTheSmallerModel(String task) {
        scene.tries(() -> briefOf(task, ON_THE_SMALLER_MODEL));
    }

    @When("EDI looks for urgent work on a smaller model")
    public void ediLooksForUrgentWork() {
        withTheItemsOnGitHub().noticeUrgentWorkOnASmallerModel().notice();
    }

    @Then("EDI would build {string} on {string}")
    public void ediWouldBuild(String task, String model) {
        assertThat(briefOf(task, null)).contains("- Model: " + model);
    }

    @Then("EDI would build {string} on the smaller model on the captain's word {string}")
    public void ediWouldBuildOnTheWord(String task, String words) {
        assertThat(briefOf(task, ON_THE_SMALLER_MODEL)).contains("- Model: claude-sonnet-5-5 at high, chosen by the captain's override: the smaller model is"
                + " enough, on the captain's word \"" + words + "\"\n");
    }

    @Then("the primary was told once that {string} runs on {string}")
    public void thePrimaryWasToldOnce(String task, String models) {
        assertThat(edi.home().wakes().unacknowledged()).map(QueuedWake::wake).filteredOn(wake -> wake.kind() == WakeKind.URGENT_ON_A_SMALLER_MODEL)
                .extracting(Wake::task, Wake::detail)
                .containsExactly(tuple(new TaskId(task), models));
    }

    @Then("the worker on {string} still works")
    public void theWorkerStillWorks(String task) {
        assertThat(edi.home().workerList().serving().entries()).singleElement().satisfies(entry -> {
            assertThat(entry.worker().id().task()).isEqualTo(new TaskId(task));
            assertThat(entry.health().stillServes()).isTrue();
        });
    }

    private TestHome onGitHubWithTheExampleRules() throws IOException {
        return edi.home().registering(PROJECT_ON_GITHUB)
                .writing("config/dispatch-rules.json", ExampleHome.file("config/dispatch-rules.json"))
                .writing("memory/craft-rules.md", WorkerFixtures.CRAFT_RULES);
    }

    private Task defect(String task) {
        keys.put(task, "HRN-" + (keys.size() + 3));
        return WorkerFixtures.queuedShip(task, "harness", keys.get(task));
    }

    private String briefOf(String task, CaptainOverride captainsOverride) {
        return withTheItemsOnGitHub().dispatchTask().previewBrief(TaskReference.parse(task),
                new DispatchRequest(CategoryId.BUGFIX, "", List.of(), captainsOverride), CallingSession.UNNAMED);
    }

    private TestHome withTheItemsOnGitHub() {
        urgentItems.values().forEach(item -> edi.home().forge().holdsTheIssue(GITHUB, item));
        return edi.home();
    }
}
