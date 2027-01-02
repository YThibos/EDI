package io.github.ythibos.edi.application.supervision;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.application.dispatch.DispatchRequest;
import io.github.ythibos.edi.domain.authority.AnsweredQuestion;
import io.github.ythibos.edi.domain.authority.CallingSession;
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
import io.github.ythibos.edi.domain.primary.SessionSource;
import io.github.ythibos.edi.adapter.store.WakeStore.QueuedWake;
import io.github.ythibos.edi.domain.primary.PromptId;
import io.github.ythibos.edi.domain.wake.Wake;
import io.github.ythibos.edi.domain.wake.WakeKind;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

@Tag("adapter")
class NoticeUrgentWorkOnASmallerModelTest {

    @TempDir
    private Path directory;

    private TestHome home;

    @BeforeEach
    void prepareAHome() throws IOException {
        home = WorkerFixtures.homeWithProjects(directory);
    }

    @Test
    void wakesThePrimaryOnceWhenTheItemOfARunningWorkerBecomesUrgentAndLeavesTheWorkerRunning() {
        Worker lamp = WorkerFixtures.dispatchedShip(home, "fit-lamp", "HRN-3");
        home.noticeUrgentWorkOnASmallerModel().notice();
        assertThat(urgentWakes()).isEmpty();

        becomesUrgent("HRN-3");
        home.noticeUrgentWorkOnASmallerModel().notice();
        home.noticeUrgentWorkOnASmallerModel().notice();

        assertThat(urgentWakes()).containsExactly(new Wake(WakeKind.URGENT_ON_A_SMALLER_MODEL, lamp.id().task(), lamp.id(),
                "claude-sonnet-5-5 at high, below claude-opus-5-5 at high", null));
        assertThat(home.workerList().serving().entries()).singleElement().satisfies(entry -> {
            assertThat(entry.worker().id()).isEqualTo(lamp.id());
            assertThat(entry.health().stillServes()).isTrue();
        });
    }

    @Test
    void saysThatTheCaptainsOverrideHoldsTheWorkerAndTheDispatchItNamesMovesIt() {
        Route sonnet = new Route(new ModelId("claude-sonnet-5-5"), EffortLevel.HIGH);
        Route opus = new Route(new ModelId("claude-opus-5-5"), EffortLevel.HIGH);
        home.storing(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3")));
        dispatched(new CaptainOverride(sonnet, "small items go to Sonnet"));
        becomesUrgent("HRN-3");

        home.noticeUrgentWorkOnASmallerModel().notice();
        assertThat(wakesOf(WakeKind.URGENT_ON_AN_OVERRIDE_TO_A_SMALLER_MODEL)).hasSize(1);
        assertThat(urgentWakes()).isEmpty();
        home.runtime().closeEveryWindow();
        dispatched(new CaptainOverride(opus, "its item became urgent"));

        assertThat(home.runtime().lastLaunch().route()).isEqualTo(opus);
    }

    @Test
    void staysSilentOnWorkThatBuildsNothingOnWorkWithoutALiveWorkerAndWhileThePriorityCannotBeRead() {
        WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queuedShip("tell-tale", "harness", "HRN-3"), new CategoryId("documentation"));
        becomesUrgent("HRN-3");
        home.noticeUrgentWorkOnASmallerModel().notice();

        WorkerFixtures.dispatchedShip(home, "fit-horn", "HRN-4");
        becomesUrgent("HRN-4");
        home.forge().answersNoIssues();
        home.noticeUrgentWorkOnASmallerModel().notice();
        home.forge().answersItsIssuesAgain();
        home.runtime().closeEveryWindow();
        home.noticeUrgentWorkOnASmallerModel().notice();

        assertThat(urgentWakes()).isEmpty();
    }

    @Test
    void staysSilentWhereTheCaptainsWordLetsTheSmallerModelBuildTheTask() {
        WorkerFixtures.dispatchedShip(home, "fit-lamp", "HRN-3");
        UUID session = UUID.randomUUID();
        home.primaryHooks().sessionStarted(session, null, SessionSource.LAUNCH);
        home.primaryHooks().dialogAnswered(session, PromptId.UNNAMED, List.of(new AnsweredQuestion("Which model?", "smaller-model for fit-lamp", "")));
        becomesUrgent("HRN-3");

        home.noticeUrgentWorkOnASmallerModel().notice();

        assertThat(urgentWakes()).isEmpty();
    }

    private void becomesUrgent(String key) {
        home.forge().holdsTheIssue(new RegisteredForge(new ForgeRepository(ForgeKind.GITHUB, "github.com", "example-owner/harness"), "example-owner"),
                new OpenIssue(key + " Fit it", List.of("backlog", "priority-1-urgent")));
    }

    private List<Wake> urgentWakes() {
        return wakesOf(WakeKind.URGENT_ON_A_SMALLER_MODEL);
    }

    private List<Wake> wakesOf(WakeKind kind) {
        return home.wakes().unacknowledged().stream().map(QueuedWake::wake).filter(wake -> wake.kind() == kind).toList();
    }

    private void dispatched(CaptainOverride captainsOverride) {
        home.dispatchTask().dispatch(TaskReference.parse("fit-lamp"), new DispatchRequest(CategoryId.IMPLEMENTATION, "", List.of(), captainsOverride),
                CallingSession.UNNAMED, Actor.PRIMARY);
    }
}
