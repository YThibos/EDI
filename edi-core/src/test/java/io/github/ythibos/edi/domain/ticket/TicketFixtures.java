package io.github.ythibos.edi.domain.ticket;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import io.github.ythibos.edi.domain.delivery.StepAfterLanding;
import io.github.ythibos.edi.domain.delivery.StepKind;
import io.github.ythibos.edi.domain.delivery.StepStanding;
import io.github.ythibos.edi.domain.delivery.StepStanding.TickedByTheCaptain;
import io.github.ythibos.edi.domain.delivery.StepsOfALanding;
import io.github.ythibos.edi.domain.delivery.WrittenStep;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.task.Holds;
import io.github.ythibos.edi.domain.task.Intake;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.domain.task.TaskStage;

final class TicketFixtures {

    static final Instant MORNING = Instant.parse("2026-12-08T08:00:00Z");
    static final SliceMoments NOTHING_COMPLETE = new SliceMoments(Map.of(), (_, _) -> false);
    static final Set<WorkKey> NO_EVERGREEN = Set.of();

    private TicketFixtures() {
    }

    static Instant atMinute(int minute) {
        return MORNING.plusSeconds(60L * minute);
    }

    static SliceMoments completedAtMinutes(Map<String, Integer> minuteOfEachShip) {
        return keyedAndCompletedAtMinutes(Map.of(), minuteOfEachShip);
    }

    static SliceMoments keyedAndCompletedAtMinutes(Map<String, Integer> minuteEachShipJoinedItsKey, Map<String, Integer> minuteEachShipCompleted) {
        Map<TaskId, Instant> keyings = minuteEachShipJoinedItsKey.entrySet().stream()
                .collect(Collectors.toMap(keying -> new TaskId(keying.getKey()), keying -> atMinute(keying.getValue())));
        return new SliceMoments(keyings, (ship, moment) -> Optional.ofNullable(minuteEachShipCompleted.get(ship.id().value()))
                .map(TicketFixtures::atMinute).filter(moment::isAfter).isPresent());
    }

    static Task merged(String id, String key, String project, int minute) {
        return task(id, TaskKind.SHIP, key, project, TaskStage.MERGED, minute);
    }

    static Task working(String id, String key, String project, int minute) {
        return task(id, TaskKind.SHIP, key, project, TaskStage.WORKING, minute);
    }

    static Task task(String id, TaskKind kind, String key, String project, TaskStage stage, int minute) {
        Intake intake = new Intake(kind, key + " " + id, List.of(new ProjectName(project)), key == null ? null : WorkKey.parse(key), null, List.of(), null,
                null);
        Instant created = atMinute(minute);
        return new Task(new TaskId(id), intake, stage, "", Holds.none(), created, stage.isClosed() ? created : null);
    }

    static StepsOfALanding landing(String task, Set<Integer> closed, WrittenStep... steps) {
        TaskId id = new TaskId(task);
        List<StepAfterLanding> numbered = IntStream.range(0, steps.length)
                .mapToObj(index -> new StepAfterLanding(id, index + 1, steps[index])).toList();
        Map<Integer, StepStanding> standings = closed.stream().collect(Collectors.toMap(number -> number, _ -> new TickedByTheCaptain()));
        return new StepsOfALanding(id, numbered, standings, List.of(), List.of());
    }

    static WrittenStep look(String text) {
        return new WrittenStep(StepKind.LOOK, "looks", text, List.of());
    }

    static WrittenStep test(String text) {
        return new WrittenStep(StepKind.TEST, text, List.of());
    }

    static WrittenStep todo(String text) {
        return new WrittenStep(StepKind.DO, text, List.of());
    }
}
