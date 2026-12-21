package io.github.ythibos.edi.domain.ticket;

import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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

    private Tickets(Collection<Task> tasks, Collection<Plan> plans) {
        planOfEachSlice = planOfEachSlice(plans);
        planOfEachSliceKey = planOfEachSliceKey(tasks, planOfEachSlice);
    }

    public static List<Ticket> gather(Collection<Task> tasks, Collection<Plan> plans) {
        Tickets tickets = new Tickets(tasks, plans);
        Map<WorkKey, List<Task>> slicesOfEachTicket = tasks.stream().filter(Tickets::isASlice).distinct()
                .sorted(Comparator.comparing(Task::created).thenComparing(task -> task.id().value()))
                .flatMap(task -> tickets.ticketKeyOf(task).map(key -> Map.entry(key, task)).stream())
                .collect(Collectors.groupingBy(Map.Entry::getKey, LinkedHashMap::new, Collectors.mapping(Map.Entry::getValue, Collectors.toList())));
        return slicesOfEachTicket.entrySet().stream().map(ticket -> new Ticket(ticket.getKey(), ticket.getValue())).toList();
    }

    private static boolean isASlice(Task task) {
        return task.intake().kind() == TaskKind.SHIP && task.stage() != TaskStage.DROPPED;
    }

    private Optional<WorkKey> ticketKeyOf(Task task) {
        WorkKey ownKey = task.intake().workKey();
        return Optional.ofNullable(planOfEachSlice.get(task.id()))
                .or(() -> Optional.ofNullable(ownKey).map(planOfEachSliceKey::get))
                .or(() -> Optional.ofNullable(ownKey));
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
