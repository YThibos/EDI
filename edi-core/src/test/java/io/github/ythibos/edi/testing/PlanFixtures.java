package io.github.ythibos.edi.testing;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.plan.Plan;
import io.github.ythibos.edi.domain.plan.PlanGo;
import io.github.ythibos.edi.domain.plan.PlanHeading;
import io.github.ythibos.edi.domain.plan.PlanStandings;
import io.github.ythibos.edi.domain.plan.Slice;
import io.github.ythibos.edi.domain.plan.SliceStanding;
import io.github.ythibos.edi.domain.plan.SliceWait;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.task.AwaitedStage;
import io.github.ythibos.edi.domain.task.Holds;
import io.github.ythibos.edi.domain.task.Intake;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.domain.task.TaskStage;
import io.github.ythibos.edi.domain.task.Wait;

public final class PlanFixtures {

    private static final Instant FILED = Instant.parse("2026-10-13T08:00:00Z");

    private PlanFixtures() {
    }

    public static PlanStandings lightTheHarbour(int slices, Map<Integer, TaskStage> stages) {
        PlanHeading heading = new PlanHeading(WorkKey.parse("HRN-40"), "Light the harbour", new ProjectName("harness"), "docs/research/HRN-40-plan.md",
                PlanGo.named("D44"), 2, null);
        List<SliceStanding> standings = IntStream.rangeClosed(1, slices).mapToObj(number -> standing(number, stages)).toList();
        return new PlanStandings(new Plan(heading, standings.stream().map(SliceStanding::slice).toList()), standings);
    }

    private static SliceStanding standing(int number, Map<Integer, TaskStage> stages) {
        Slice slice = new Slice(number, new TaskId("slice-" + number), CategoryId.IMPLEMENTATION, waitOf(number));
        return new SliceStanding(slice, taskOf(slice, stageOf(number, stages)), waitsOf(number, stages), false);
    }

    private static List<Wait> waitsOf(int number, Map<Integer, TaskStage> stages) {
        return number == 1 ? List.of() : List.of(new Wait(new TaskId("slice-" + (number - 1)), AwaitedStage.MERGED, stageOf(number - 1, stages)));
    }

    private static TaskStage stageOf(int number, Map<Integer, TaskStage> stages) {
        return stages.getOrDefault(number, TaskStage.QUEUED);
    }

    private static SliceWait waitOf(int number) {
        return number == 1 ? new SliceWait.None() : new SliceWait.After(number - 1, AwaitedStage.MERGED);
    }

    private static Task taskOf(Slice slice, TaskStage stage) {
        Intake intake = new Intake(TaskKind.SHIP, "HRN-" + (40 + slice.number()) + " Slice " + slice.number(), List.of(new ProjectName("harness")),
                WorkKey.parse("HRN-" + (40 + slice.number())), null, List.of(), null, null);
        return new Task(slice.task(), intake, stage, "", Holds.none(), FILED, stage.isClosed() ? FILED : null);
    }
}
