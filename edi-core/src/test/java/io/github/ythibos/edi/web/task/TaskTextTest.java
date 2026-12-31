package io.github.ythibos.edi.web.task;

import static io.github.ythibos.edi.web.PresenterFixtures.AT;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.application.task.Backlog;
import io.github.ythibos.edi.application.task.BacklogEntry;
import io.github.ythibos.edi.application.task.TaskDetail;
import io.github.ythibos.edi.application.task.TaskList;
import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.delivery.ForgeKind;
import io.github.ythibos.edi.domain.delivery.ForgeRepository;
import io.github.ythibos.edi.domain.delivery.HeadChecks;
import io.github.ythibos.edi.domain.delivery.MergeRequestAddress;
import io.github.ythibos.edi.domain.delivery.MergeRequestState;
import io.github.ythibos.edi.domain.delivery.MergeRequestView;
import io.github.ythibos.edi.domain.delivery.Mergeability;
import io.github.ythibos.edi.domain.delivery.TaskCost;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.RecordedEvent;
import io.github.ythibos.edi.domain.task.AwaitedStage;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.Holds;
import io.github.ythibos.edi.domain.task.StageReached;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskStage;
import io.github.ythibos.edi.domain.task.TaskState;
import io.github.ythibos.edi.domain.task.Wait;
import io.github.ythibos.edi.domain.task.WorkedTime;
import io.github.ythibos.edi.domain.worker.TokenUsage;
import io.github.ythibos.edi.web.PresenterFixtures;
import io.github.ythibos.edi.testing.ValidationFixtures;

class TaskTextTest {

    @Test
    void listsTasksByStateWithTheirHolds() {
        TaskList list = new TaskList(List.of(TaskState.IN_FLIGHT, TaskState.QUEUED),
                List.of(PresenterFixtures.lantern(), PresenterFixtures.heldHorn(), PresenterFixtures.captainItem()));

        assertThat(new TaskListText().text(list)).isEqualTo("""
                In flight (0)
                Queued (3)
                  lantern      ship     harness + garden  HRN-3  Rework the lantern
                  fog-horn     ship     harness           -      Tune the horn [held]
                  lamp-choice  captain  -                 -      Choose the lamp
                """);
    }

    @Test
    void showsTheBacklogWithWhatHoldsOrBlocksEachTask() {
        Task horn = PresenterFixtures.heldHorn();
        Backlog backlog = new Backlog(false, List.of(
                new BacklogEntry(PresenterFixtures.lantern(), List.of()),
                new BacklogEntry(horn, List.of(Wait.afterLanded(new TaskId("lantern"), TaskStage.QUEUED),
                        new Wait(new TaskId("mast"), AwaitedStage.MERGED, TaskStage.MERGED)))));

        assertThat(new BacklogText().text(backlog)).isEqualTo("""
                Queued (2)
                  lantern   ship  harness + garden  HRN-3  Rework the lantern
                  fog-horn  ship  harness           -      Tune the horn
                      held (deferral, until 2026-11-01): after the storm
                      waits for lantern to land (queued)
                """);
        assertThat(new BacklogText().text(new Backlog(true, List.of()))).isEqualTo("Ready (0)\n");
    }

    @Test
    void namesOnlyTheWaitsOfATaskThatAreNotMetYet() {
        TaskDetail waiting = new TaskDetail(PresenterFixtures.lantern(), List.of(new Wait(new TaskId("mast"), AwaitedStage.MERGED, TaskStage.RETIRED),
                Wait.afterLanded(new TaskId("quay"), TaskStage.MERGED)), List.of(), null, null, null, null, List.of(), List.of());
        TaskDetail metOnly = new TaskDetail(PresenterFixtures.lantern(), List.of(Wait.afterLanded(new TaskId("quay"), TaskStage.LANDED)), List.of(), null,
                null, null, null, List.of(), List.of());

        assertThat(new TaskDetailText(PresenterFixtures.moments(), PresenterFixtures.decisionLines()).text(waiting))
                .contains("Waits for quay to land (merged)\n").doesNotContain("mast");
        assertThat(new TaskDetailText(PresenterFixtures.moments(), PresenterFixtures.decisionLines()).text(metOnly)).doesNotContain("Waits for");
    }

    @Test
    void showsAShipsDraftItsValidationItsCostAndItsWorkedTime() {
        MergeRequestAddress address = new MergeRequestAddress(ForgeRepository.registered(ForgeKind.GITHUB, null, "example-owner/harness"), 7);
        Delivery draft = Delivery.of(PresenterFixtures.lantern().id(),
                new MergeRequestView(address, MergeRequestState.OPEN, true, "feature/HRN-3", "main", "1111", HeadChecks.UNDECIDED, Mergeability.UNDECIDED, null, null, List.of()), new BaseBranch("main"), AT);
        TaskDetail detail = new TaskDetail(PresenterFixtures.lantern(), List.of(), List.of(), draft, ValidationFixtures.readingItsChecks(PresenterFixtures.lantern().id(), 1, "1111"),
                new TaskCost(PresenterFixtures.lantern().id(), null, new TokenUsage(1, 20, 3, 4), null, AT),
                new WorkedTime(Duration.ofMinutes(139), Duration.ofMinutes(191)), List.of(), List.of());

        assertThat(new TaskDetailText(PresenterFixtures.moments(), PresenterFixtures.decisionLines()).text(detail)).contains("""
                Worked: active 2h19m of 3h11m
                """, """
                Validation 1 is still at work in its Checks stage
                Draft: https://github.com/example-owner/harness/pull/7 open, a draft (seen 2026-10-15 09:30 UTC)
                Cost: workers 28 tokens (1 in, 20 cache read, 3 cache write, 4 out); pipeline unknown
                """);
    }

    @Test
    void showsATaskWithItsDecisionNotesAndTimeline() {
        Task item = PresenterFixtures.captainItem()
                .noted("Ask before the season.")
                .held(PresenterFixtures.openDecision().holdOnItsTask());
        TaskDetail detail = new TaskDetail(item, List.of(), List.of(PresenterFixtures.openDecision()), null, null, null, null, List.of(),
                List.of(new RecordedEvent(1, AT, Actor.PRIMARY, "TaskAdded", item.id()), new RecordedEvent(2, AT, Actor.PRIMARY, "DecisionRaised", item.id())));

        assertThat(new TaskDetailText(PresenterFixtures.moments(), PresenterFixtures.decisionLines()).text(detail)).isEqualTo("""
                lamp-choice  captain  queued
                Choose the lamp
                Projects: -
                Since: 2026-10-15
                Held (decision, until your word): D58 Which lamp? (since 2026-10-15 09:30 UTC)

                D58  lamp-choice  Which lamp?
                  Both work; one is simpler.
                  (A) The simple way
                  (B) The thorough way
                  Recommended: A - it is enough

                Notes
                  Ask before the season.

                Timeline
                  2026-10-15 09:30 UTC  primary  task added
                  2026-10-15 09:30 UTC  primary  decision raised
                """);
    }

    @Test
    void showsTheStageATaskIsAtAndEveryStageItReached() {
        Task merged = new Task(new TaskId("lantern"), PresenterFixtures.lantern().intake(), TaskStage.MERGED, "", Holds.none(), AT, null);
        TaskDetail detail = new TaskDetail(merged, List.of(), List.of(), null, null, null, null, List.of(
                new StageReached(AT, TaskStage.WORKING, "dispatched"),
                new StageReached(AT.plus(Duration.ofMinutes(90)), TaskStage.DELIVERED, "its worker reported done"),
                new StageReached(AT.plus(Duration.ofMinutes(95)), TaskStage.CHANGING, "its worker reported working"),
                new StageReached(AT.plus(Duration.ofMinutes(100)), TaskStage.MERGED, "merged at 7e23dd8; 1 commit not landed: b30e15a")),
                List.of(new RecordedEvent(1, AT, Actor.PRIMARY, "TaskAdded", merged.id())));

        assertThat(new TaskDetailText(PresenterFixtures.moments(), PresenterFixtures.decisionLines()).text(detail)).startsWith("""
                lantern  ship  merged
                """).contains("""
                Stages
                  2026-10-15 09:30 UTC  working    dispatched
                  2026-10-15 11:00 UTC  delivered  its worker reported done
                  2026-10-15 11:05 UTC  changing   its worker reported working
                  2026-10-15 11:10 UTC  merged     merged at 7e23dd8; 1 commit not landed: b30e15a

                Timeline
                """);
    }
}
