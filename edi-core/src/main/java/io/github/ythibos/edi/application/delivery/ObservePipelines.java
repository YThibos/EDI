package io.github.ythibos.edi.application.delivery;

import java.nio.file.Files;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.process.ProgramFailure;
import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.PipelineRunStore;
import io.github.ythibos.edi.adapter.store.WorkerStore;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.port.Pipeline;
import io.github.ythibos.edi.application.validation.StartValidation;
import io.github.ythibos.edi.application.worker.SteerWorker;
import io.github.ythibos.edi.application.worker.SteerWorker.StoredSteer;
import io.github.ythibos.edi.application.worker.WorkerContext;
import io.github.ythibos.edi.application.worker.WorkerContext.Workplace;
import io.github.ythibos.edi.domain.delivery.PipelineRun;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.PipelineRunFinished;
import io.github.ythibos.edi.domain.event.DomainEvent.PipelineRunSeen;
import io.github.ythibos.edi.domain.project.DeliveryMode;
import io.github.ythibos.edi.domain.task.ChangeCause;
import io.github.ythibos.edi.domain.task.TaskId;

@Service
public class ObservePipelines {

    private static final Logger LOG = LoggerFactory.getLogger(ObservePipelines.class);

    private final WorkerStore workers;
    private final PipelineRunStore runs;
    private final EventLog events;
    private final WorkerContext context;
    private final Pipeline pipeline;
    private final FollowMerges merges;
    private final SteerWorker steering;
    private final StartValidation validations;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public ObservePipelines(WorkerStore workers, PipelineRunStore runs, EventLog events, WorkerContext context, Pipeline pipeline,
            FollowMerges merges, SteerWorker steering, StartValidation validations, Clock clock, TransactionTemplate transaction) {
        this.workers = workers;
        this.runs = runs;
        this.events = events;
        this.context = context;
        this.pipeline = pipeline;
        this.merges = merges;
        this.steering = steering;
        this.validations = validations;
        this.clock = clock;
        this.transaction = transaction;
    }

    public void observe() {
        workplacesWithAPipeline().forEach(this::observe);
    }

    public void observeAfresh(Workplace workplace) {
        if (runsAPipeline(workplace)) {
            observe(workplace);
        }
    }

    public void observeAfreshThePipelineOf(TaskId task) {
        observeAfresh(transaction.execute(_ -> context.of(task)));
    }

    private List<Workplace> workplacesWithAPipeline() {
        return transaction.execute(_ -> workers.serving().stream()
                .map(worker -> context.of(worker.id().task()))
                .filter(ObservePipelines::runsAPipeline)
                .toList());
    }

    private static boolean runsAPipeline(Workplace workplace) {
        return workplace.isAShip() && workplace.delivery() == DeliveryMode.DRAFT_REVIEW && !workplace.project().validation().isEdisOfRecord()
                && Files.isDirectory(workplace.worktree());
    }

    private void observe(Workplace workplace) {
        try {
            pipeline.latestRunOf(workplace.worktree(), workplace.dispatch().branch()).ifPresent(latest -> observed(workplace, latest));
        } catch (ProgramFailure unreadable) {
            LOG.warn("The pipeline of {} could not be read: {}", workplace.task().id(), unreadable.getMessage());
        }
    }

    private void observed(Workplace workplace, PipelineRun latest) {
        TaskId task = workplace.task().id();
        transaction.execute(_ -> recordedWhenNew(task, latest)).ifPresent(recorded -> {
            followed(task, recorded);
            validations.shadow(workplace, latest);
        });
    }

    private Optional<RecordedRun> recordedWhenNew(TaskId task, PipelineRun latest) {
        Optional<PipelineRun> known = runs.latestOf(task);
        if (known.filter(latest::equals).isPresent()) {
            return Optional.empty();
        }
        Instant now = clock.now();
        runs.save(task, latest, now);
        Optional<PipelineRun> sameRun = known.filter(earlier -> earlier.id().equals(latest.id()));
        Optional<StoredSteer> returned = sameRun.isEmpty() ? started(task, latest, now) : Optional.empty();
        if (!latest.isRunning() && sameRun.map(PipelineRun::isRunning).orElse(true)) {
            events.record(new PipelineRunFinished(task, latest), Actor.CORE, now);
        }
        return Optional.of(new RecordedRun(returned));
    }

    private Optional<StoredSteer> started(TaskId task, PipelineRun latest, Instant now) {
        events.record(new PipelineRunSeen(task, latest), Actor.CORE, now);
        return steering.changedWithoutItsWorker(task, ChangeCause.PIPELINE_RUN_STARTED, Actor.CORE, now);
    }

    private void followed(TaskId task, RecordedRun recorded) {
        recorded.returnedToItsWorker().ifPresent(steering::announced);
        merges.followTheRequestOf(task);
    }

    private record RecordedRun(Optional<StoredSteer> returnedToItsWorker) {
    }
}
