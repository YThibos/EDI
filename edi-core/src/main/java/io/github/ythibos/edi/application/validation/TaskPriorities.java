package io.github.ythibos.edi.application.validation;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.application.delivery.Forges;
import io.github.ythibos.edi.application.worker.WorkerContext;
import io.github.ythibos.edi.application.worker.WorkerContext.Workplace;
import io.github.ythibos.edi.domain.delivery.OpenIssue;
import io.github.ythibos.edi.domain.delivery.RegisteredForge;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskPriority;

@Component
public class TaskPriorities {

    private static final Logger LOG = LoggerFactory.getLogger(TaskPriorities.class);

    private final WorkerContext context;
    private final Forges forges;
    private final TransactionTemplate transaction;
    private volatile Map<TaskId, TaskPriority> lastRead = Map.of();

    public TaskPriorities(WorkerContext context, Forges forges, TransactionTemplate transaction) {
        this.context = context;
        this.forges = forges;
        this.transaction = transaction;
    }

    public TaskPriority of(TaskId task) {
        return lastRead.getOrDefault(task, TaskPriority.NORMAL);
    }

    public void read(Collection<TaskId> tasks) {
        Map<RegisteredForge, List<Workplace>> byForge = tasks.stream().map(this::workplaceOf).flatMap(Optional::stream)
                .filter(TaskPriorities::mayHaveAnIssue)
                .collect(Collectors.groupingBy(workplace -> workplace.project().forge()));
        Map<TaskId, TaskPriority> read = new HashMap<>();
        byForge.forEach((forge, workplaces) -> read.putAll(labelledOn(forge, workplaces)));
        lastRead = Map.copyOf(read);
    }

    private Optional<Workplace> workplaceOf(TaskId task) {
        try {
            return Optional.of(transaction.execute(_ -> context.of(task)));
        } catch (RuntimeException unreadable) {
            LOG.warn("The project of {} could not be read, so its waiting review counts as normal: {}", task, unreadable.getMessage());
            return Optional.empty();
        }
    }

    private static boolean mayHaveAnIssue(Workplace workplace) {
        return workplace.project().forge() != null && workplace.task().intake().workKey() != null;
    }

    private Map<TaskId, TaskPriority> labelledOn(RegisteredForge forge, List<Workplace> workplaces) {
        try {
            List<OpenIssue> issues = forges.serving(forge).openIssues(forge);
            return workplaces.stream().collect(Collectors.toMap(workplace -> workplace.task().id(),
                    workplace -> priorityOf(workplace.task().intake().workKey(), issues)));
        } catch (RuntimeException unanswered) {
            LOG.warn("The priorities on {} could not be read, so its waiting reviews count as normal: {}", forge.repository(), unanswered.getMessage());
            return Map.of();
        }
    }

    private static TaskPriority priorityOf(WorkKey key, List<OpenIssue> issues) {
        Optional<OpenIssue> keyed = issues.stream().filter(issue -> issue.isKeyed(key)).findFirst();
        return keyed.map(issue -> TaskPriority.labelledBy(issue.labels())).orElse(TaskPriority.NORMAL);
    }
}
