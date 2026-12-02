package io.github.ythibos.edi.application.delivery;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.adapter.tracker.TrackerUnavailable;
import io.github.ythibos.edi.application.delivery.FollowMerges.MergedWork;
import io.github.ythibos.edi.application.dispatch.DispatchOutcome;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskState;
import io.github.ythibos.edi.domain.tracker.StoryPush;
import io.github.ythibos.edi.domain.wake.WakeKind;
import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.MachineFixture;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

@Tag("adapter")
class StoryPushAfterMergeTest {

    private static final TaskId LAMP = new TaskId("fit-lamp");
    private static final WorkKey LAMPS = WorkKey.parse("SVC-40");
    private static final String STORY = """
            key: SVC-40
            title: Harbour lamps

            - [x] Fit the lamp
            - [ ] Paint the mast
            """;

    @TempDir
    private Path directory;

    private TestHome home;
    private FixtureRepository upstream;

    @BeforeEach
    void keepStoriesOnAJiraProject() throws IOException {
        home = WorkerFixtures.homeWithProjects(directory).on(MachineFixture.LAPTOP);
        upstream = FixtureRepository.at(directory.resolve("upstream/harness"));
        registerHarnessOnJira("storyDirectory: stories");
        home.jira().holding("SVC-1", "Project coordination and support", "In Progress")
                .holding("SVC-40", "Harbour lamps", "To Do")
                .holding("SVC-41", "Harbour horns", "To Do");
    }

    @Test
    void pushesTheStoryFileOfTheTasksKeyToItsTicketOnceTheMergeIsFetched() throws IOException {
        MergedWork merged = mergedWithStory("SVC-40", "stories/SVC-40.md", STORY);

        assertThat(home.jira().descriptionOf("SVC-40")).contains(STORY);
        assertThat(merged.story()).contains(new StoryPush.Pushed(LAMPS, "stories/SVC-40.md"));
        assertThat(home.eventTypesOf(LAMP)).containsSubsequence("CloneRefreshed", "StoryPushed", "TaskCleanedUp");
        assertThat(home.tasks().get(LAMP).state()).isEqualTo(TaskState.DONE);
    }

    @Test
    void pushesTheStoryAsItStandsOnTheBaseBranchWhenThatMovedPastTheMerge() throws IOException {
        mergedOnTheForge("SVC-40", "stories/SVC-40.md", STORY);
        String later = STORY.replace("- [ ] Paint the mast", "- [x] Paint the mast");
        upstream.write("stories/SVC-40.md", later).commit("SVC-40 Paint the mast");

        home.followMerges().mergedSaysTheCaptain("fit-lamp", Actor.PRIMARY);

        assertThat(home.jira().descriptionOf("SVC-40")).contains(later);
    }

    @Test
    void pushesNothingAndFailsNothingForAProjectWithoutAStoryDirectory() throws IOException {
        registerHarnessOnJira("base: main");

        MergedWork merged = mergedWithStory("SVC-40", "stories/SVC-40.md", STORY);

        assertThat(merged.story()).isEmpty();
        assertThat(home.jira().descriptionOf("SVC-40")).isEmpty();
        assertThat(home.eventTypesOf(LAMP)).doesNotContain("StoryPushed", "StoryNotPushed", "TicketUpdateRefused");
        assertThat(merged.cleanUp().done()).isTrue();
    }

    @Test
    void skipsATicketWithoutAStoryFileAndNamesItInTheOutcome() throws IOException {
        MergedWork merged = mergedWithStory("SVC-40", "notes/lamp.md", "Fit the lamp.\n");

        assertThat(merged.story()).hasValueSatisfying(push -> assertThat(push).isInstanceOfSatisfying(StoryPush.Skipped.class, skipped -> {
            assertThat(skipped.key()).isEqualTo(LAMPS);
            assertThat(skipped.because()).isEqualTo("no story file in the story directory is named after SVC-40");
        }));
        assertThat(home.jira().descriptionOf("SVC-40")).isEmpty();
        assertThat(home.eventTypesOf(LAMP)).contains("StoryNotPushed").doesNotContain("StoryPushed", "TicketUpdateRefused");
        assertThat(merged.cleanUp().done()).isTrue();
    }

    @Test
    void skipsAStoryFileWhoseKeyDiffersAndWritesOverNoTicket() throws IOException {
        MergedWork merged = mergedWithStory("SVC-40", "stories/SVC-40.md", STORY.replace("key: SVC-40", "key: SVC-41"));

        assertThat(merged.story()).hasValueSatisfying(push -> assertThat(push).isInstanceOfSatisfying(StoryPush.Skipped.class,
                skipped -> assertThat(skipped.because()).isEqualTo("stories/SVC-40.md is named after SVC-40 but carries the key SVC-41")));
        assertThat(home.jira().descriptionOf("SVC-40")).isEmpty();
        assertThat(home.jira().descriptionOf("SVC-41")).isEmpty();
        assertThat(home.jira().created()).isEmpty();
    }

    @Test
    void doesNotTakeAStoryOfAnotherTicketWhoseKeyOnlyStartsTheSame() throws IOException {
        home.jira().holding("SVC-4", "Harbour bells", "To Do");

        MergedWork merged = mergedWithStory("SVC-4", "stories/SVC-40.md", STORY);

        assertThat(merged.story()).hasValueSatisfying(push -> assertThat(push).isInstanceOf(StoryPush.Skipped.class));
        assertThat(home.jira().descriptionOf("SVC-4")).isEmpty();
        assertThat(home.jira().descriptionOf("SVC-40")).isEmpty();
    }

    @Test
    void recordsAFailedPushOnTheTaskAndStillCleansUp() throws IOException {
        mergedOnTheForge("SVC-40", "stories/SVC-40.md", STORY);
        home.jira().failsNextWith(new TrackerUnavailable("JIRA at tracker.example.org cannot be reached for the description of SVC-40: ConnectException."));

        MergedWork merged = home.followMerges().mergedSaysTheCaptain("fit-lamp", Actor.PRIMARY);

        assertThat(merged.story()).hasValueSatisfying(push -> assertThat(push).isInstanceOfSatisfying(StoryPush.Failed.class,
                failed -> assertThat(failed.because()).contains("cannot be reached")));
        assertThat(merged.cleanUp().done()).isTrue();
        assertThat(home.tasks().get(LAMP).state()).isEqualTo(TaskState.DONE);
        assertThat(home.eventTypesOf(LAMP)).containsSubsequence("CloneRefreshed", "TicketUpdateRefused", "TaskCleanedUp");
        assertThat(home.wakes().unacknowledged()).filteredOn(queued -> queued.wake().kind() == WakeKind.TICKET_REFUSED)
                .singleElement().satisfies(queued -> assertThat(queued.wake().detail()).startsWith("the story's description of SVC-40: JIRA at tracker"));
    }

    @Test
    void neverPushesFromATaskThatMerelyBooksTimeOnAnEvergreenTicket() throws IOException {
        MergedWork merged = mergedWithStory("SVC-1", "stories/SVC-1.md", STORY.replace("SVC-40", "SVC-1"));

        assertThat(merged.story()).isEmpty();
        assertThat(home.jira().descriptionOf("SVC-1")).isEmpty();
        assertThat(home.eventTypesOf(LAMP)).doesNotContain("StoryPushed", "StoryNotPushed", "TicketUpdateRefused");
    }

    @Test
    void keepsInternalVocabularyOutOfTheTrackerAndRecordsTheRefusal() throws IOException {
        MergedWork merged = mergedWithStory("SVC-40", "stories/SVC-40.md", STORY + "\nThe captain asked for it.\n");

        assertThat(merged.story()).hasValueSatisfying(push -> assertThat(push).isInstanceOfSatisfying(StoryPush.Failed.class,
                failed -> assertThat(failed.because()).contains("internal vocabulary")));
        assertThat(home.jira().descriptionOf("SVC-40")).isEmpty();
    }

    @Test
    void leavesTheCleanUpToRunWhenTheProjectNoLongerNamesItsJiraKey() throws IOException {
        mergedOnTheForge("SVC-40", "stories/SVC-40.md", STORY);
        registerHarness("{ kind: jira }", "storyDirectory: stories");

        MergedWork merged = home.followMerges().mergedSaysTheCaptain("fit-lamp", Actor.PRIMARY);

        assertThat(merged.story()).isEmpty();
        assertThat(merged.cleanUp().done()).isTrue();
        assertThat(home.tasks().get(LAMP).state()).isEqualTo(TaskState.DONE);
        assertThat(home.jira().descriptionOf("SVC-40")).isEmpty();
    }

    @Test
    void pushesTheStoryOnlyOnceWhileARefusedCleanUpIsTriedAgain() throws IOException {
        FixtureRepository copy = mergedOnTheForge("SVC-40", "stories/SVC-40.md", STORY);
        FixtureRepository clone = FixtureRepository.at(home.registry().entryOf(new ProjectName("harness")).projectClone());
        clone.run("worktree", "lock", copy.root().toString());
        MergedWork stopped = home.followMerges().mergedSaysTheCaptain("fit-lamp", Actor.PRIMARY);
        assertThat(stopped.cleanUp().done()).isFalse();
        upstream.write("stories/SVC-40.md", STORY.replace("- [ ] Paint the mast", "- [x] Paint the mast")).commit("SVC-40 Paint the mast");

        home.followMerges().finishEarlierMerges();
        clone.run("worktree", "unlock", copy.root().toString());
        home.followMerges().finishEarlierMerges();

        assertThat(home.tasks().get(LAMP).state()).isEqualTo(TaskState.DONE);
        assertThat(home.eventTypesOf(LAMP)).containsOnlyOnce("StoryPushed");
        assertThat(home.jira().descriptionOf("SVC-40")).isEqualTo(Optional.of(STORY));
    }

    @Test
    void namesTheStoryPushedEarlierWhenTheCaptainSaysMergedAgain() throws IOException {
        mergedWithStory("SVC-40", "stories/SVC-40.md", STORY);

        MergedWork again = home.followMerges().mergedSaysTheCaptain("fit-lamp", Actor.PRIMARY);

        assertThat(again.story()).contains(new StoryPush.Pushed(LAMPS, "stories/SVC-40.md"));
        assertThat(home.eventTypesOf(LAMP)).containsOnlyOnce("StoryPushed");
        assertThat(home.jira().descriptionOf("SVC-40")).isEqualTo(Optional.of(STORY));
    }

    private MergedWork mergedWithStory(String key, String file, String content) throws IOException {
        mergedOnTheForge(key, file, content);
        return home.followMerges().mergedSaysTheCaptain("fit-lamp", Actor.PRIMARY);
    }

    private FixtureRepository mergedOnTheForge(String key, String file, String content) throws IOException {
        DispatchOutcome dispatched = dispatchedOn(key);
        FixtureRepository copy = DeliveryFixtures.committedIn(dispatched, file, content, key + " Fit the lamp");
        DeliveryFixtures.deliveredAsADraft(home, dispatched);
        home.forge().merges(home.deliveries().of(LAMP).orElseThrow().address(), squashedOntoMain(copy));
        return copy;
    }

    private DispatchOutcome dispatchedOn(String key) throws IOException {
        return DeliveryFixtures.dispatched(home, WorkerFixtures.queuedShip("fit-lamp", "harness", key));
    }

    private String squashedOntoMain(FixtureRepository copy) throws IOException {
        upstream.run("fetch", "--quiet", copy.root().toString(), "HEAD");
        upstream.run("merge", "--quiet", "--squash", "FETCH_HEAD");
        return upstream.commit("Fit the lamp, squashed").head();
    }

    private void registerHarnessOnJira(String setting) throws IOException {
        registerHarness("{ kind: jira, projectKey: SVC }", setting);
    }

    private void registerHarness(String tracker, String setting) throws IOException {
        home.registering("""
                projects:
                  - name: harness
                    tracker: %s
                    forge: { kind: github, path: example-owner/harness, account: example-owner }
                    base: main
                    aiScaffolding: committed
                    verify: "true"
                    %s
                  - name: EDI
                    tracker: { kind: edi, projectKey: EDI }
                    forge: { kind: github, path: example-owner/EDI, account: example-owner }
                    base: main
                """.formatted(tracker, setting));
    }
}
