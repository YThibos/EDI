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
    private final SliceMoments moments;

    private Tickets(Collection<Task> tasks, Collection<Plan> plans, SliceMoments moments) {
        planOfEachSlice = planOfEachSlice(plans);
        planOfEachSliceKey = planOfEachSliceKey(tasks, planOfEachSlice);
        this.moments = moments;
    }

    public static List<Ticket> gather(Collection<Task> tasks, Collection<Plan> plans, SliceMoments moments, Set<WorkKey> evergreen) {
        Tickets tickets = new Tickets(tasks, plans, moments);
        return tickets.shipsOfEachTicket(tasks).entrySet().stream()
                .filter(ships -> !evergreen.contains(ships.getKey()))
                .map(ships -> tickets.ticketOf(ships.getKey(), ships.getValue()))
                .filter(ticket -> !ticket.slices().isEmpty())
                .toList();
    }

    private Map<WorkKey, List<Task>> shipsOfEachTicket(Collection<Task> tasks) {
        return tasks.stream().filter(Tickets::isAShip).distinct()
                .sorted(Comparator.comparing(moments::joinedItsKey).thenComparing(task -> task.id().value()))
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

    private Ticket ticketOf(WorkKey key, List<Task> ships) {
        int start = startOfTheCurrentRound(ships);
        return new Ticket(key, withoutTheDropped(ships.subList(start, ships.size())), withoutTheDropped(ships.subList(0, start)));
    }

    private int startOfTheCurrentRound(List<Task> ships) {
        int start = 0;
        for (int index = 1; index < ships.size(); index++) {
            if (wasOver(ships.subList(start, index), moments.joinedItsKey(ships.get(index)))) {
                start = index;
            }
        }
        return start;
    }

    private boolean wasOver(List<Task> round, Instant nextShipJoined) {
        return round.stream().allMatch(ship -> moments.wasCompleteBefore(ship, nextShipJoined));
    }

    private static List<Task> withoutTheDropped(List<Task> ships) {
        return ships.stream().filter(ship -> ship.stage() != TaskStage.DROPPED).toList();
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
