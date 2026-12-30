package io.github.ythibos.edi.application.fleet;

import java.nio.file.Files;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.home.WorkersRoot;
import io.github.ythibos.edi.adapter.registry.ProjectEntry;
import io.github.ythibos.edi.adapter.registry.ProjectRegistry;
import io.github.ythibos.edi.adapter.registry.UnreadableRegistry;
import io.github.ythibos.edi.adapter.store.BoardStore;
import io.github.ythibos.edi.adapter.store.DecisionStore;
import io.github.ythibos.edi.adapter.store.DeliveryStore;
import io.github.ythibos.edi.adapter.store.DispatchStore;
import io.github.ythibos.edi.application.delivery.RunsOfRecord;
import io.github.ythibos.edi.application.tracker.Trackers;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.board.Board;
import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.dispatch.Dispatch;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.validation.RunOfRecord;

@Service
public class TaskLinksQuery {

    public static final String TASK_PAGES = "/api/tasks/";
    static final String REPORT = "report.md";

    private final WorkersRoot workersRoot;
    private final ProjectRegistry registry;
    private final Trackers trackers;
    private final DispatchStore dispatches;
    private final DeliveryStore deliveries;
    private final RunsOfRecord runsOfRecord;
    private final BoardStore boards;
    private final DecisionStore decisions;
    private final TransactionTemplate transaction;

    public TaskLinksQuery(WorkersRoot workersRoot, ProjectRegistry registry, Trackers trackers, DispatchStore dispatches, DeliveryStore deliveries,
            RunsOfRecord runsOfRecord, BoardStore boards, DecisionStore decisions, TransactionTemplate transaction) {
        this.workersRoot = workersRoot;
        this.registry = registry;
        this.trackers = trackers;
        this.dispatches = dispatches;
        this.deliveries = deliveries;
        this.runsOfRecord = runsOfRecord;
        this.boards = boards;
        this.decisions = decisions;
        this.transaction = transaction;
    }

    public Map<TaskId, TaskLinks> linksOf(Collection<Task> tasks) {
        return transaction.execute(_ -> {
            Map<TaskId, TaskLinks> links = new LinkedHashMap<>();
            tasks.forEach(task -> links.computeIfAbsent(task.id(), _ -> linksOf(task)));
            return links;
        });
    }

    private TaskLinks linksOf(Task task) {
        Optional<ProjectEntry> project = task.intake().projects().stream().findFirst().flatMap(this::registered);
        Optional<RunOfRecord> run = runsOfRecord.latestOf(task.id());
        Optional<Delivery> delivery = deliveries.of(task.id());
        return new TaskLinks(
                task.intake().workKey() == null ? null : task.intake().workKey().toString(),
                project.flatMap(entry -> task.intake().workKey() == null ? Optional.empty() : trackers.browseAddressOf(entry, task.intake().workKey()))
                        .orElse(null),
                delivery.map(delivered -> requestOf(delivered, run)).orElse(null),
                dispatches.of(task.id()).map(dispatch -> branchOf(dispatch, project)).orElse(null),
                boards.latestOf(task.id()).map(Board::link).orElse(null),
                pageOf(task, REPORT, "report"),
                decisions.everyOneOfTask(task.id()).stream().map(decision -> decision.number().toString()).toList(),
                delivery.flatMap(delivered -> filesAsLandedOf(delivered, project)).orElse(null));
    }

    private Optional<ProjectEntry> registered(ProjectName project) {
        try {
            return Optional.of(registry.entryOf(project));
        } catch (Refusal | UnreadableRegistry unregistered) {
            return Optional.empty();
        }
    }

    private static TaskLinks.Request requestOf(Delivery delivery, Optional<RunOfRecord> run) {
        return new TaskLinks.Request(delivery.address().url(), delivery.address().number(), delivery.state().word(),
                run.flatMap(RunOfRecord::stepAtWork).orElse(null));
    }

    private static TaskLinks.Branch branchOf(Dispatch dispatch, Optional<ProjectEntry> project) {
        String branch = dispatch.branch().toString();
        return new TaskLinks.Branch(branch, project.map(ProjectEntry::forge).map(forge -> forge.repository().branchUrl(branch)).orElse(null));
    }

    private static Optional<String> filesAsLandedOf(Delivery delivery, Optional<ProjectEntry> project) {
        return Optional.ofNullable(delivery.landedCommit()).flatMap(commit -> project.map(entry -> entry.forge().repository().filesAtUrl(commit)));
    }

    private String pageOf(Task task, String file, String page) {
        return Files.isRegularFile(workersRoot.taskDirectory(task.id()).resolve(file)) ? TASK_PAGES + task.id().value() + "/pages/" + page : null;
    }
}
