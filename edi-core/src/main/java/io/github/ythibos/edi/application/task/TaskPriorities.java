package io.github.ythibos.edi.application.task;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.registry.ProjectRegistry;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.application.delivery.Forges;
import io.github.ythibos.edi.domain.delivery.OpenIssue;
import io.github.ythibos.edi.domain.delivery.RegisteredForge;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.task.Intake;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskPriority;

@Component
public class TaskPriorities {

    private static final Logger LOG = LoggerFactory.getLogger(TaskPriorities.class);

    private final TaskStore tasks;
    private final ProjectRegistry registry;
    private final Forges forges;
    private final TransactionTemplate transaction;
    private final Map<TaskId, TaskPriority> lastRead = new ConcurrentHashMap<>();

    public TaskPriorities(TaskStore tasks, ProjectRegistry registry, Forges forges, TransactionTemplate transaction) {
        this.tasks = tasks;
        this.registry = registry;
        this.forges = forges;
        this.transaction = transaction;
    }

    public TaskPriority of(TaskId task) {
        return lastReadOf(task).orElse(TaskPriority.NORMAL);
    }

    public Optional<TaskPriority> lastReadOf(TaskId task) {
        return Optional.ofNullable(lastRead.get(task));
    }

    public void readUnlessRead(TaskId task) {
        if (lastReadOf(task).isEmpty()) {
            read(List.of(task));
        }
    }

    public void read(Collection<TaskId> asked) {
        Map<TaskId, TaskPriority> read = prioritiesOf(asked.stream().map(this::itemOf).flatMap(Optional::stream).toList());
        lastRead.putAll(read);
        asked.stream().filter(task -> !read.containsKey(task)).forEach(lastRead::remove);
    }

    private Map<TaskId, TaskPriority> prioritiesOf(List<Item> items) {
        Map<TaskId, TaskPriority> read = new HashMap<>();
        items.stream().filter(item -> !item.mayHaveAnIssue()).forEach(item -> read.put(item.task(), TaskPriority.NORMAL));
        items.stream().filter(Item::mayHaveAnIssue).collect(Collectors.groupingBy(Item::forge))
                .forEach((forge, onTheForge) -> read.putAll(labelledOn(forge, onTheForge)));
        return read;
    }

    private Optional<Item> itemOf(TaskId task) {
        try {
            Intake intake = transaction.execute(_ -> tasks.get(task)).intake();
            return Optional.of(new Item(task, registry.entryOf(intake.projects().getFirst()).forge(), intake.workKey()));
        } catch (RuntimeException unreadable) {
            LOG.warn("The project of {} could not be read, so neither could its priority: {}", task, unreadable.getMessage());
            return Optional.empty();
        }
    }

    private Map<TaskId, TaskPriority> labelledOn(RegisteredForge forge, List<Item> items) {
        try {
            List<OpenIssue> issues = forges.serving(forge).openIssues(forge);
            return items.stream().collect(Collectors.toMap(Item::task, item -> priorityOf(item.key(), issues), (first, _) -> first));
        } catch (RuntimeException unanswered) {
            LOG.warn("The priorities on {} could not be read: {}", forge.repository(), unanswered.getMessage());
            return Map.of();
        }
    }

    private static TaskPriority priorityOf(WorkKey key, List<OpenIssue> issues) {
        Optional<OpenIssue> keyed = issues.stream().filter(issue -> issue.isKeyed(key)).findFirst();
        return keyed.map(issue -> TaskPriority.labelledBy(issue.labels())).orElse(TaskPriority.NORMAL);
    }

    private record Item(TaskId task, RegisteredForge forge, WorkKey key) {

        boolean mayHaveAnIssue() {
            return forge != null && key != null;
        }
    }
}
