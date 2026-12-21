package io.github.ythibos.edi.domain.ticket;

import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import io.github.ythibos.edi.domain.plan.Plan;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.domain.task.TaskStage;

public final class Tickets {

    private final Map<TaskId, WorkKey> planOfEachSlice;
    private final Map<WorkKey, WorkKey> planOfEachSliceKey;
    private final Function<Task, Optional<Instant>> completionOf;

    private Tickets(Collection<Task> tasks, Collection<Plan> plans, Function<Task, Optional<Instant>> completionOf) {
        planOfEachSlice = planOfEachSlice(plans);
        planOfEachSliceKey = planOfEachSliceKey(tasks, planOfEachSlice);
        this.completionOf = completionOf;
    }

    public static List<Ticket> gather(Collection<Task> tasks, Collection<Plan> plans, Function<Task, Optional<Instant>> completionOf,
            Set<WorkKey> evergreen) {
        Tickets tickets = new Tickets(tasks, plans, completionOf);
        return tickets.shipsOfEachTicket(tasks).entrySet().stream()
                .filter(ships -> !evergreen.contains(ships.getKey()))
                .map(ships -> new Ticket(ships.getKey(), tickets.slicesOfTheCurrentRound(ships.getValue())))
                .filter(ticket -> !ticket.slices().isEmpty())
                .toList();
    }

    private Map<WorkKey, List<Task>> shipsOfEachTicket(Collection<Task> tasks) {
        return tasks.stream().filter(Tickets::isAShip).distinct()
                .sorted(Comparator.comparing(Task::created).thenComparing(task -> task.id().value()))
                .flatMap(task -> ticketKeyOf(task).map(key -> Map.entry(key, task)).stream())
                .collect(Collectors.groupingBy(Map.Entry::getKey, LinkedHashMap::new, Collectors.mapping(Map.Entry::getValue, Collectors.toList())));
    }

    private static boolean isAShip(Task task) {
        return task.intake().kind() == TaskKind.SHIP;
    }

    private Optional<WorkKey> ticketKeyOf(Task task) {
        WorkKey ownKey = task.intake().workKey();
        return Optional.ofNullable(planOfEachSlice.get(task.id()))
                .or(() -> Optional.ofNullable(ownKey).map(planOfEachSliceKey::get))
                .or(() -> Optional.ofNullable(ownKey));
    }

    private List<Task> slicesOfTheCurrentRound(List<Task> ships) {
        return ships.subList(startOfTheCurrentRound(ships), ships.size()).stream().filter(ship -> ship.stage() != TaskStage.DROPPED).toList();
    }

    private int startOfTheCurrentRound(List<Task> ships) {
        int start = 0;
        Optional<Instant> everyEarlierShipCompleteAt = Optional.of(Instant.MIN);
        for (int index = 0; index < ships.size(); index++) {
            Task ship = ships.get(index);
            if (everyEarlierShipCompleteAt.filter(ship.created()::isAfter).isPresent()) {
                start = index;
            }
            everyEarlierShipCompleteAt = everyEarlierShipCompleteAt.flatMap(moment -> completionOf.apply(ship).map(completed -> later(moment, completed)));
        }
        return start;
    }

    private static Instant later(Instant one, Instant other) {
        return one.isAfter(other) ? one : other;
    }

    private static Map<TaskId, WorkKey> planOfEachSlice(Collection<Plan> plans) {
        Map<TaskId, WorkKey> planOfEachSlice = new HashMap<>();
        plans.forEach(plan -> plan.tasks().forEach(task -> planOfEachSlice.putIfAbsent(task, plan.key())));
        return planOfEachSlice;
    }

    private static Map<WorkKey, WorkKey> planOfEachSliceKey(Collection<Task> tasks, Map<TaskId, WorkKey> planOfEachSlice) {
        Map<WorkKey, WorkKey> planOfEachSliceKey = new HashMap<>();
        tasks.stream().filter(task -> task.intake().workKey() != null && planOfEachSlice.containsKey(task.id()))
                .forEach(task -> planOfEachSliceKey.putIfAbsent(task.intake().workKey(), planOfEachSlice.get(task.id())));
        return planOfEachSliceKey;
    }
}
