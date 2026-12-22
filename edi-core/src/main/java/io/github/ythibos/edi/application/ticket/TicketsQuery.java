package io.github.ythibos.edi.application.ticket;

import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.home.MachineProfile;
import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.PlanStore;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.domain.delivery.StepsOfALanding;
import io.github.ythibos.edi.domain.plan.Plan;
import io.github.ythibos.edi.domain.plan.PlanHeading;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.ticket.SliceCompletion;
import io.github.ythibos.edi.domain.ticket.SliceMoments;
import io.github.ythibos.edi.domain.ticket.Ticket;
import io.github.ythibos.edi.domain.ticket.Tickets;

@Service
public class TicketsQuery {

    private final TaskStore tasks;
    private final PlanStore plans;
    private final EventLog events;
    private final MachineProfile machine;
    private final TransactionTemplate transaction;

    public TicketsQuery(TaskStore tasks, PlanStore plans, EventLog events, MachineProfile machine, TransactionTemplate transaction) {
        this.tasks = tasks;
        this.plans = plans;
        this.events = events;
        this.machine = machine;
        this.transaction = transaction;
    }

    public List<Ticket> ticketsOf(Collection<Task> seeds) {
        return transaction.execute(_ -> {
            Gathering gathering = new Gathering();
            seeds.forEach(gathering::around);
            Map<TaskId, StepsOfALanding> landings = landingOfEachTask();
            SliceMoments moments = new SliceMoments(events.latestKeyingOfEachTask(), ship -> completionOf(ship, landings));
            return Tickets.gather(gathering.tasks.values(), gathering.plans.values(), moments, machine.tracker().evergreen());
        });
    }

    public Optional<Ticket> ticket(WorkKey key) {
        return transaction.execute(_ -> {
            List<Task> seeds = plans.contains(key) ? plans.get(key).tasks().stream().map(tasks::get).toList() : tasks.keyedOn(key);
            return ticketsOf(seeds).stream().filter(ticket -> ticket.key().equals(key)).findFirst();
        });
    }

    public boolean isEvergreen(WorkKey key) {
        return machine.tracker().evergreen().contains(key);
    }

    private Map<TaskId, StepsOfALanding> landingOfEachTask() {
        return StepsOfALanding.amongEvents(events.stepEventsAfterMerges()).stream().collect(Collectors.toMap(StepsOfALanding::task, Function.identity()));
    }

    private Optional<Instant> completionOf(Task ship, Map<TaskId, StepsOfALanding> landings) {
        return Optional.of(ship).filter(candidate -> SliceCompletion.isComplete(candidate, Optional.ofNullable(landings.get(candidate.id()))))
                .map(complete -> SliceCompletion.momentOf(complete, events.stagesOf(complete.id()), events.timelineOf(complete.id())));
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
            return key == null ? List.of(task) : onThe(key);
        }

        private List<Task> onThe(WorkKey key) {
            if (!keysGathered.add(key)) {
                return List.of();
            }
            List<Task> keyed = TicketsQuery.this.tasks.keyedOn(key);
            keyed.forEach(other -> tasks.putIfAbsent(other.id(), other));
            return keyed;
        }

        private void withItsPlan(Task task) {
            planKeyOf(task).filter(key -> !plans.containsKey(key))
                    .map(TicketsQuery.this.plans::get)
                    .ifPresent(this::withItsSlices);
        }

        private Optional<WorkKey> planKeyOf(Task task) {
            return TicketsQuery.this.plans.headingOfTheSlice(task.id()).map(PlanHeading::key)
                    .or(() -> Optional.ofNullable(task.intake().workKey()).filter(TicketsQuery.this.plans::contains));
        }

        private void withItsSlices(Plan plan) {
            plans.put(plan.key(), plan);
            onThe(plan.key());
            plan.tasks().stream().map(TicketsQuery.this.tasks::get).forEach(this::onTheKeyOf);
        }
    }
}
