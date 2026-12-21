package io.github.ythibos.edi.application.ticket;

import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.PlanStore;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.domain.plan.Plan;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.ticket.Ticket;
import io.github.ythibos.edi.domain.ticket.Tickets;

@Service
public class TicketsQuery {

    private final TaskStore tasks;
    private final PlanStore plans;
    private final TransactionTemplate transaction;

    public TicketsQuery(TaskStore tasks, PlanStore plans, TransactionTemplate transaction) {
        this.tasks = tasks;
        this.plans = plans;
        this.transaction = transaction;
    }

    public List<Ticket> ticketsOf(Collection<Task> seeds) {
        return transaction.execute(_ -> {
            Gathering gathering = new Gathering();
            seeds.forEach(gathering::around);
            return Tickets.gather(gathering.tasks.values(), gathering.plans.values());
        });
    }

    public Optional<Ticket> ticket(WorkKey key) {
        return transaction.execute(_ -> {
            List<Task> seeds = plans.contains(key) ? plans.get(key).tasks().stream().map(tasks::get).toList() : tasks.keyedOn(key);
            return ticketsOf(seeds).stream().filter(ticket -> ticket.key().equals(key)).findFirst();
        });
    }

    private final class Gathering {

        private final Map<TaskId, Task> tasks = new LinkedHashMap<>();
        private final Map<WorkKey, Plan> plans = new LinkedHashMap<>();
        private final Set<WorkKey> keysGathered = new HashSet<>();

        private void around(Task seed) {
            onTheKeyOf(seed).forEach(this::withItsPlan);
        }

        private List<Task> onTheKeyOf(Task task) {
            tasks.putIfAbsent(task.id(), task);
            WorkKey key = task.intake().workKey();
            if (key == null) {
                return List.of(task);
            }
            if (!keysGathered.add(key)) {
                return List.of();
            }
            List<Task> keyed = TicketsQuery.this.tasks.keyedOn(key);
            keyed.forEach(other -> tasks.putIfAbsent(other.id(), other));
            return keyed;
        }

        private void withItsPlan(Task task) {
            TicketsQuery.this.plans.headingOfTheSlice(task.id()).filter(heading -> !plans.containsKey(heading.key()))
                    .map(heading -> TicketsQuery.this.plans.get(heading.key()))
                    .ifPresent(this::withItsSlices);
        }

        private void withItsSlices(Plan plan) {
            plans.put(plan.key(), plan);
            plan.tasks().stream().map(TicketsQuery.this.tasks::get).forEach(this::onTheKeyOf);
        }
    }
}
