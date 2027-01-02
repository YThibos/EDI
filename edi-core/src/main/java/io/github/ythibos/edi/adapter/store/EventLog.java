package io.github.ythibos.edi.adapter.store;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import io.github.ythibos.edi.domain.decision.CaptainAnswer;
import io.github.ythibos.edi.domain.decision.DecisionNumber;
import io.github.ythibos.edi.domain.delivery.AnswerToAnAsk;
import io.github.ythibos.edi.domain.event.DomainEvent.AskAnswered;
import io.github.ythibos.edi.domain.event.DomainEvent.FindingsAnswered;
import io.github.ythibos.edi.domain.event.DomainEvent.FindingsRaised;
import io.github.ythibos.edi.domain.event.DomainEvent.ReviewCutOff;
import io.github.ythibos.edi.domain.event.DomainEvent.ReviewerLaunched;
import io.github.ythibos.edi.domain.event.DomainEvent.ReviewerParked;
import io.github.ythibos.edi.domain.event.DomainEvent.ReviewerResumed;
import io.github.ythibos.edi.domain.event.DomainEvent.StageFinished;
import io.github.ythibos.edi.domain.event.DomainEvent.StepAfterLandingMet;
import io.github.ythibos.edi.domain.event.DomainEvent.StepFactReadable;
import io.github.ythibos.edi.domain.event.DomainEvent.StepFactUnreadable;
import io.github.ythibos.edi.domain.event.DomainEvent.StoryNotPushed;
import io.github.ythibos.edi.domain.event.DomainEvent.StoryPushed;
import io.github.ythibos.edi.domain.event.DomainEvent.UrgentOnASmallerModel;
import io.github.ythibos.edi.domain.event.DomainEvent.ValidationFailed;
import io.github.ythibos.edi.domain.event.DomainEvent.ValidationPassed;
import io.github.ythibos.edi.domain.event.DomainEvent.ValidationStarted;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkBooked;
import io.github.ythibos.edi.domain.landing.BranchCommit;
import io.github.ythibos.edi.domain.delivery.CheckVerdict;
import io.github.ythibos.edi.domain.delivery.MetFact;
import io.github.ythibos.edi.domain.delivery.RecordedStepEvent;
import io.github.ythibos.edi.domain.delivery.StepCheck;
import io.github.ythibos.edi.domain.delivery.StepEvidence;
import io.github.ythibos.edi.domain.delivery.StepKind;
import io.github.ythibos.edi.domain.delivery.TaskCost;
import io.github.ythibos.edi.domain.delivery.WrittenStep;
import io.github.ythibos.edi.domain.dispatch.Route;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent;
import io.github.ythibos.edi.domain.exchange.ExchangeMessage;
import io.github.ythibos.edi.domain.event.DomainEvent.BoardAnswerRefused;
import io.github.ythibos.edi.domain.event.DomainEvent.BoardAnswered;
import io.github.ythibos.edi.domain.event.DomainEvent.BoardArmed;
import io.github.ythibos.edi.domain.event.DomainEvent.BoardClosed;
import io.github.ythibos.edi.domain.event.DomainEvent.BoardReceiptNotSent;
import io.github.ythibos.edi.domain.event.DomainEvent.BoardRetired;
import io.github.ythibos.edi.domain.event.DomainEvent.BoardRoundPosted;
import io.github.ythibos.edi.domain.event.DomainEvent.BranchDeliveredToCaptain;
import io.github.ythibos.edi.domain.event.DomainEvent.BranchDeliveryFailed;
import io.github.ythibos.edi.domain.event.DomainEvent.CaptainSaid;
import io.github.ythibos.edi.domain.event.DomainEvent.ChangeAppliedToCaptain;
import io.github.ythibos.edi.domain.event.DomainEvent.ChangeNotApplied;
import io.github.ythibos.edi.domain.event.DomainEvent.ChecksLeftToThePrimary;
import io.github.ythibos.edi.domain.event.DomainEvent.CleanupRefused;
import io.github.ythibos.edi.domain.event.DomainEvent.FollowUpHeldBack;
import io.github.ythibos.edi.domain.event.DomainEvent.CloneRefreshed;
import io.github.ythibos.edi.domain.event.DomainEvent.ContextLimitReached;
import io.github.ythibos.edi.domain.event.DomainEvent.DecisionAnswered;
import io.github.ythibos.edi.domain.event.DomainEvent.DecisionKeptOpen;
import io.github.ythibos.edi.domain.event.DomainEvent.DecisionMaybeOvertaken;
import io.github.ythibos.edi.domain.event.DomainEvent.DecisionRaised;
import io.github.ythibos.edi.domain.event.DomainEvent.DecisionRoundClosed;
import io.github.ythibos.edi.domain.event.DomainEvent.DeclaredWaitEnded;
import io.github.ythibos.edi.domain.event.DomainEvent.DeferredLaunchFailed;
import io.github.ythibos.edi.domain.event.DomainEvent.DeliveryRefused;
import io.github.ythibos.edi.domain.event.DomainEvent.DispatchDeferred;
import io.github.ythibos.edi.domain.event.DomainEvent.DraftClosed;
import io.github.ythibos.edi.domain.event.DomainEvent.ExchangeMessageArrived;
import io.github.ythibos.edi.domain.event.DomainEvent.ExchangeMessageConfirmed;
import io.github.ythibos.edi.domain.event.DomainEvent.ExchangeOutageBegan;
import io.github.ythibos.edi.domain.event.DomainEvent.DraftMerged;
import io.github.ythibos.edi.domain.event.DomainEvent.DraftOpened;
import io.github.ythibos.edi.domain.event.DomainEvent.DraftRecorded;
import io.github.ythibos.edi.domain.event.DomainEvent.HeavyRunsAtOnce;
import io.github.ythibos.edi.domain.event.DomainEvent.HoldDateArrived;
import io.github.ythibos.edi.domain.event.DomainEvent.ItemRead;
import io.github.ythibos.edi.domain.event.DomainEvent.LimitResumeHeldBack;
import io.github.ythibos.edi.domain.event.DomainEvent.LimitResumeTyped;
import io.github.ythibos.edi.domain.event.DomainEvent.LostInOutage;
import io.github.ythibos.edi.domain.event.DomainEvent.MechanicalChangeAccepted;
import io.github.ythibos.edi.domain.event.DomainEvent.MechanicalChangeRefused;
import io.github.ythibos.edi.domain.event.DomainEvent.PrimaryTaskChanging;
import io.github.ythibos.edi.domain.event.DomainEvent.RecheckAsked;
import io.github.ythibos.edi.domain.event.DomainEvent.RecoveryChosen;
import io.github.ythibos.edi.domain.event.DomainEvent.RecoveryCostRecorded;
import io.github.ythibos.edi.domain.event.DomainEvent.RecoveryFailed;
import io.github.ythibos.edi.domain.event.DomainEvent.RequestTextRefused;
import io.github.ythibos.edi.domain.event.DomainEvent.ResearchQueuedFirst;
import io.github.ythibos.edi.domain.event.DomainEvent.ReviewCounted;
import io.github.ythibos.edi.domain.event.DomainEvent.ScoutPromoted;
import io.github.ythibos.edi.domain.event.DomainEvent.SliceDispatched;
import io.github.ythibos.edi.domain.event.DomainEvent.SliceNotDispatched;
import io.github.ythibos.edi.domain.event.DomainEvent.SlicePlanned;
import io.github.ythibos.edi.domain.event.DomainEvent.StageChanged;
import io.github.ythibos.edi.domain.event.DomainEvent.StatusReported;
import io.github.ythibos.edi.domain.event.DomainEvent.StepAfterLandingChecked;
import io.github.ythibos.edi.domain.event.DomainEvent.StepAfterLandingClosed;
import io.github.ythibos.edi.domain.event.DomainEvent.StepAfterLandingNotChecked;
import io.github.ythibos.edi.domain.event.DomainEvent.StepAfterLandingPutBack;
import io.github.ythibos.edi.domain.event.DomainEvent.StepsAfterLandingListed;
import io.github.ythibos.edi.domain.event.DomainEvent.StopReplaced;
import io.github.ythibos.edi.domain.event.DomainEvent.SteerAcknowledged;
import io.github.ythibos.edi.domain.event.DomainEvent.SteerNotReceived;
import io.github.ythibos.edi.domain.event.DomainEvent.SteerReceived;
import io.github.ythibos.edi.domain.event.DomainEvent.SteerSent;
import io.github.ythibos.edi.domain.event.DomainEvent.TaskAdded;
import io.github.ythibos.edi.domain.event.DomainEvent.TaskAdopted;
import io.github.ythibos.edi.domain.event.DomainEvent.TaskCleanedUp;
import io.github.ythibos.edi.domain.event.DomainEvent.TaskCostRecorded;
import io.github.ythibos.edi.domain.event.DomainEvent.TaskRetiredOnItsOwn;
import io.github.ythibos.edi.domain.event.DomainEvent.TaskCostRecounted;
import io.github.ythibos.edi.domain.event.DomainEvent.TaskDispatched;
import io.github.ythibos.edi.domain.event.DomainEvent.TaskDone;
import io.github.ythibos.edi.domain.event.DomainEvent.TaskDropped;
import io.github.ythibos.edi.domain.event.DomainEvent.TaskHeld;
import io.github.ythibos.edi.domain.event.DomainEvent.TaskImported;
import io.github.ythibos.edi.domain.event.DomainEvent.TaskKeyed;
import io.github.ythibos.edi.domain.event.DomainEvent.TaskNoted;
import io.github.ythibos.edi.domain.event.DomainEvent.TaskReleased;
import io.github.ythibos.edi.domain.event.DomainEvent.TaskRetitled;
import io.github.ythibos.edi.domain.event.DomainEvent.TicketAddedToSprint;
import io.github.ythibos.edi.domain.event.DomainEvent.TicketChoiceRefused;
import io.github.ythibos.edi.domain.event.DomainEvent.TicketCreated;
import io.github.ythibos.edi.domain.event.DomainEvent.TicketLinked;
import io.github.ythibos.edi.domain.event.DomainEvent.TicketTransitioned;
import io.github.ythibos.edi.domain.event.DomainEvent.TicketUpdateRefused;
import io.github.ythibos.edi.domain.event.DomainEvent.ToolCallRefused;
import io.github.ythibos.edi.domain.event.DomainEvent.UsageLimitReached;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkDiscarded;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerAskedToTrust;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerBusyTooLong;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerDied;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerLaunchFailed;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerNotified;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerRanOnAnotherLogin;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerRelaunched;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerRetired;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerSessionEnded;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerStale;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerStarted;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerStopMissed;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerStopRequested;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerSilentSinceLaunch;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerStillStoppedOnAnError;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerStoppedOnAnError;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerQuestionUnanswered;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerTurnEnded;
import io.github.ythibos.edi.domain.event.RecordedEvent;
import io.github.ythibos.edi.domain.status.StatusReport;
import io.github.ythibos.edi.domain.task.Hold;
import io.github.ythibos.edi.domain.task.Intake;
import io.github.ythibos.edi.domain.task.StageChange;
import io.github.ythibos.edi.domain.task.StageReached;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskStage;
import io.github.ythibos.edi.domain.validation.Reviewer;
import io.github.ythibos.edi.domain.validation.StageName;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.validation.ValidationStage;
import io.github.ythibos.edi.domain.wake.Wake;
import io.github.ythibos.edi.domain.wake.WakeRule;
import io.github.ythibos.edi.domain.worker.ErrorStop;
import io.github.ythibos.edi.domain.worker.TokenUsage;
import io.github.ythibos.edi.domain.worker.WorkerId;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

@Component
public class EventLog {

    private static final String STAGE_DERIVED = "StageDerived";
    private static final List<String> STEP_EVENTS_AFTER_MERGES = List.of(StepsAfterLandingListed.class.getSimpleName(), StepAfterLandingClosed.class.getSimpleName(),
            StepAfterLandingChecked.class.getSimpleName(), StepAfterLandingNotChecked.class.getSimpleName(), StepAfterLandingPutBack.class.getSimpleName(),
            StepAfterLandingMet.class.getSimpleName(), StepFactUnreadable.class.getSimpleName(), StepFactReadable.class.getSimpleName(),
            StopReplaced.class.getSimpleName(), AskAnswered.class.getSimpleName());

    private final JdbcClient store;
    private final JsonMapper json;
    private final WakeStore wakes;
    private final ApplicationEventPublisher publisher;

    public EventLog(JdbcClient store, JsonMapper json, WakeStore wakes, ApplicationEventPublisher publisher) {
        this.store = store;
        this.json = json;
        this.wakes = wakes;
        this.publisher = publisher;
    }

    public void record(DomainEvent event, Actor actor, Instant at) {
        long sequence = store.sql("insert into event (at, actor, type, task_id, payload) values (:at, :actor, :type, :task, :payload) returning sequence")
                .param("at", Columns.text(at))
                .param("actor", actor.name())
                .param("type", event.getClass().getSimpleName())
                .param("task", Columns.textOf(event.task()))
                .param("payload", json.writeValueAsString(payloadOf(event)))
                .query((row, _) -> row.getLong(1))
                .single();
        WakeRule.wakeFor(event, actor).ifPresent(wake -> queue(sequence, wake, at));
        if (actor.equals(Actor.PRIMARY) && event.task() != null) {
            wakes.acknowledgeActedOn(event.task(), at);
        }
        publisher.publishEvent(new EventRecorded(sequence, event));
    }

    public List<LoggedEvent> after(long sequence, int most) {
        return store.sql("select sequence, at, actor, type, task_id, payload from event where sequence > :sequence order by sequence limit :most")
                .param("sequence", sequence)
                .param("most", most)
                .query((row, _) -> loggedEvent(row))
                .list();
    }

    public List<LoggedEvent> ofTypesSince(Set<String> types, Instant since) {
        return store.sql("select sequence, at, actor, type, task_id, payload from event where type in (:types) order by sequence")
                .param("types", List.copyOf(types))
                .query((row, _) -> loggedEvent(row))
                .list()
                .stream()
                .filter(event -> !event.at().isBefore(since))
                .toList();
    }

    public List<LoggedEvent> ofTask(TaskId task) {
        return store.sql("select sequence, at, actor, type, task_id, payload from event where task_id = :task order by sequence")
                .param("task", task.value())
                .query((row, _) -> loggedEvent(row))
                .list();
    }

    public Optional<Instant> finishOf(Validation validation, StageName stage) {
        return store.sql("""
                        select at from event where task_id = :task and type = :finished
                          and json_extract(payload, '$.validation') = :validation and json_extract(payload, '$.stage') = :stage
                        order by sequence desc limit 1""")
                .param("task", validation.task().value())
                .param("finished", StageFinished.class.getSimpleName())
                .param("validation", validation.id().value())
                .param("stage", stage.word())
                .query((row, _) -> Columns.instant(row.getString("at")))
                .optional();
    }

    public Optional<TaskId> latestTaskActedOnBy(Set<Actor> actors) {
        return store.sql("select task_id from event where actor in (:actors) and task_id is not null order by sequence desc limit 1")
                .param("actors", actors.stream().map(Actor::name).toList())
                .query((row, _) -> new TaskId(row.getString("task_id")))
                .optional();
    }

    public Map<DecisionNumber, Instant> firstRaisesOn(TaskId task) {
        Map<DecisionNumber, Instant> firstRaises = new HashMap<>();
        store.sql("select json_extract(payload, '$.number') as number, at from event where task_id = :task and type = :raised order by sequence")
                .param("task", task.value())
                .param("raised", DecisionRaised.class.getSimpleName())
                .query((row, _) -> Map.entry(DecisionNumber.parse(row.getString("number")), Columns.instant(row.getString("at"))))
                .list()
                .forEach(raise -> firstRaises.putIfAbsent(raise.getKey(), raise.getValue()));
        return firstRaises;
    }

    public Map<TaskId, Instant> latestKeyingOfEachTask() {
        Map<TaskId, Instant> keyings = new HashMap<>();
        store.sql("select task_id, at from event where type = :keyed order by sequence")
                .param("keyed", TaskKeyed.class.getSimpleName())
                .query((row, _) -> Map.entry(new TaskId(row.getString("task_id")), Columns.instant(row.getString("at"))))
                .list()
                .forEach(keying -> keyings.put(keying.getKey(), keying.getValue()));
        return keyings;
    }

    public List<RecordedEvent> timelineOf(TaskId task) {
        return store.sql("select sequence, at, actor, type from event where task_id = :task order by sequence")
                .param("task", task.value())
                .query((row, _) -> new RecordedEvent(
                        row.getLong("sequence"),
                        Columns.instant(row.getString("at")),
                        new Actor(row.getString("actor")),
                        row.getString("type"),
                        task))
                .list();
    }

    public List<StageReached> stagesOf(TaskId task) {
        return store.sql("select at, type, payload from event where task_id = :task and type in (:types) order by sequence")
                .param("task", task.value())
                .param("types", List.of(STAGE_DERIVED, StageChanged.class.getSimpleName()))
                .query((row, _) -> stageReached(row))
                .list();
    }

    public boolean holdsAnItemReadingOf(TaskId task) {
        return store.sql("select exists (select 1 from event where task_id = :task and type = :read)")
                .param("task", task.value())
                .param("read", ItemRead.class.getSimpleName())
                .query(Boolean.class)
                .single();
    }

    public Optional<CleanupRefused> latestCleanupRefusalOf(TaskId task) {
        return store.sql("select payload from event where task_id = :task and type = :refused order by sequence desc limit 1")
                .param("task", task.value())
                .param("refused", CleanupRefused.class.getSimpleName())
                .query((row, _) -> new CleanupRefused(task, findingsOf(json.readTree(row.getString("payload")))))
                .optional();
    }

    public List<BranchCommit> commitsAfterTheMergedHeadOf(TaskId task) {
        return store.sql("""
                        select payload from event
                        where task_id = :task and type in (:types) and coalesce(json_extract(payload, '$.to'), json_extract(payload, '$.stage')) = :merged
                        order by sequence desc limit 1""")
                .param("task", task.value())
                .param("types", List.of(STAGE_DERIVED, StageChanged.class.getSimpleName()))
                .param("merged", TaskStage.MERGED.word())
                .query((row, _) -> commitsOf(json.readTree(row.getString("payload"))))
                .optional()
                .orElse(List.of());
    }

    public Optional<FollowUpHeldBack> latestFollowUpHeldBackOf(TaskId task) {
        return store.sql("select payload from event where task_id = :task and type = :heldBack order by sequence desc limit 1")
                .param("task", task.value())
                .param("heldBack", FollowUpHeldBack.class.getSimpleName())
                .query((row, _) -> followUpHeldBack(task, json.readTree(row.getString("payload"))))
                .optional();
    }

    public List<DomainEvent> stepEventsAfterMerges() {
        return recordedStepEventsAfterMerges().stream().map(RecordedStepEvent::event).toList();
    }

    public List<RecordedStepEvent> recordedStepEventsAfterMerges() {
        return store.sql("select at, type, task_id, payload from event where type in (:types) order by sequence")
                .param("types", STEP_EVENTS_AFTER_MERGES)
                .query((row, _) -> new RecordedStepEvent(Columns.instant(row.getString("at")),
                        stepEvent(row.getString("type"), new TaskId(row.getString("task_id")), json.readTree(row.getString("payload")))))
                .list();
    }

    private static DomainEvent stepEvent(String type, TaskId task, JsonNode payload) {
        if (type.equals(StepsAfterLandingListed.class.getSimpleName())) {
            return new StepsAfterLandingListed(task, writtenStepsOf(payload.path("steps")), textsOf(payload.path("goodToKnow")),
                    textsOf(payload.path("proven")));
        }
        int step = payload.path("step").asInt();
        if (type.equals(StepAfterLandingClosed.class.getSimpleName())) {
            return new StepAfterLandingClosed(task, step, payload.path("verbatim").asString());
        }
        if (type.equals(StepAfterLandingNotChecked.class.getSimpleName())) {
            return new StepAfterLandingNotChecked(task, step, payload.path("because").asString(), Columns.instant(payload.path("at").asString()));
        }
        if (type.equals(StopReplaced.class.getSimpleName())) {
            return new StopReplaced(task, step, new TaskId(payload.path("by").asString()), payload.path("because").asString(null));
        }
        if (type.equals(StepAfterLandingMet.class.getSimpleName())) {
            return new StepAfterLandingMet(task, step, metFactOf(payload));
        }
        if (type.equals(StepFactUnreadable.class.getSimpleName())) {
            return new StepFactUnreadable(task, step, payload.path("because").asString());
        }
        if (type.equals(StepFactReadable.class.getSimpleName())) {
            return new StepFactReadable(task, step);
        }
        if (type.equals(AskAnswered.class.getSimpleName())) {
            return new AskAnswered(task, step, AnswerToAnAsk.named(payload.path("answer").asString()), payload.path("asked").asString(),
                    Columns.instant(payload.path("at").asString()));
        }
        return type.equals(StepAfterLandingPutBack.class.getSimpleName())
                ? new StepAfterLandingPutBack(task, step, stepEvidenceOf(payload))
                : new StepAfterLandingChecked(task, step, stepCheckOf(payload));
    }

    private static MetFact metFactOf(JsonNode payload) {
        return new MetFact(payload.path("fact").asString(), payload.path("shownBy").asString(), Columns.instant(payload.path("at").asString()));
    }

    private static StepEvidence stepEvidenceOf(JsonNode payload) {
        return payload.has("fact") ? metFactOf(payload) : stepCheckOf(payload);
    }

    private static StepCheck stepCheckOf(JsonNode payload) {
        return new StepCheck(payload.path("command").asString(), payload.path("answer").asString(), CheckVerdict.named(payload.path("verdict").asString()),
                Columns.instant(payload.path("at").asString()));
    }

    private static List<WrittenStep> writtenStepsOf(JsonNode steps) {
        return steps.valueStream().map(EventLog::writtenStep).toList();
    }

    private static WrittenStep writtenStep(JsonNode step) {
        return step.isString()
                ? WrittenStep.unmarked(step.asString())
                : new WrittenStep(StepKind.named(step.path("kind").asString()), step.path("reason").asString(null), step.path("text").asString(),
                        step.path("fact").asString(null), textsOf(step.path("checklist")));
    }

    private static List<String> textsOf(JsonNode array) {
        return array.valueStream().map(text -> text.asString("")).toList();
    }

    private static List<String> findingsOf(JsonNode payload) {
        return payload.path("findings").valueStream().map(finding -> finding.asString("")).toList();
    }

    private static FollowUpHeldBack followUpHeldBack(TaskId task, JsonNode payload) {
        return new FollowUpHeldBack(task, commitsOf(payload), payload.path("heldBy").asString());
    }

    private static List<BranchCommit> commitsOf(JsonNode payload) {
        return payload.path("notLanded").valueStream()
                .map(commit -> new BranchCommit(commit.path("id").asString(), commit.path("subject").asString(), false))
                .toList();
    }

    private ObjectNode payloadOf(DomainEvent event) {
        ObjectNode payload = json.createObjectNode();
        return switch (event) {
            case TaskAdded added -> withIntake(payload, added.intake());
            case TaskNoted noted -> payload.put("note", noted.note());
            case TaskRetitled retitled -> payload.put("title", retitled.title());
            case ItemRead read -> withEach(payload, "asked", read.reading().asked().stream().map(DecisionNumber::toString).toList());
            case TaskHeld held -> withHold(payload, held.hold());
            case DecisionRaised raised -> payload.put("number", raised.number().toString()).put("title", raised.card().title())
                    .put("urgent", raised.card().urgent());
            case DecisionAnswered answered -> withAnswer(payload.put("number", answered.number().toString()), answered.answer());
            case DecisionRoundClosed closed -> payload.put("number", closed.number().toString()).put("title", closed.title())
                    .put("opened", Columns.text(closed.opened()));
            case TaskReleased released -> withEachHold(payload, released.released());
            case TaskDone _ -> payload;
            case StageChanged changed -> withChange(payload, changed.change());
            case DispatchDeferred deferred -> withEach(payload.put("project", deferred.project().value())
                    .put("category", deferred.category().value())
                    .put("running", deferred.working().size())
                    .put("capacity", deferred.capacity()), "workers", deferred.working().stream().map(WorkerId::toString).toList());
            case DeferredLaunchFailed failed -> payload.put("because", failed.because());
            case TaskDispatched dispatched -> payload.put("worker", dispatched.worker().toString())
                    .put("category", dispatched.category().value())
                    .put("model", dispatched.route().route().model().value())
                    .put("effort", effortOf(dispatched.route().route()))
                    .put("choice", dispatched.route().choice())
                    .put("branch", dispatched.branch().toString())
                    .put("because", dispatched.because());
            case WorkerStarted started -> payload.put("worker", started.worker().toString());
            case WorkerLaunchFailed failed -> payload.put("worker", failed.worker().toString()).put("pane", failed.pane().word());
            case WorkerAskedToTrust asked -> payload.put("worker", asked.worker().toString()).put("directory", asked.directory());
            case WorkerRetired retired -> payload.put("worker", retired.worker().toString()).put("because", retired.because());
            case StatusReported reported -> withStatus(payload.put("worker", Columns.textOf(reported.worker())), reported.report());
            case SteerSent sent -> payload.put("number", sent.number()).put("resolves", Columns.textOf(sent.resolves()));
            case SteerReceived received -> payload.put("number", received.number()).put("proof", received.proof());
            case SteerAcknowledged acknowledged -> payload.put("number", acknowledged.number());
            case SteerNotReceived notReceived -> payload.put("number", notReceived.number());
            case ToolCallRefused refused -> payload.put("worker", refused.worker().toString()).put("rule", refused.rule().word());
            case MechanicalChangeAccepted accepted -> payload.put("worker", accepted.worker().toString());
            case MechanicalChangeRefused refused -> payload.put("worker", refused.worker().toString()).put("because", refused.because());
            case BranchDeliveredToCaptain delivered -> payload.put("branch", delivered.branch().toString());
            case BranchDeliveryFailed failed -> payload.put("branch", failed.branch().toString()).put("because", failed.because());
            case WorkerRelaunched relaunched -> payload.put("worker", relaunched.worker().toString())
                    .put("launch", relaunched.launch().word())
                    .put("model", relaunched.route().route().model().value())
                    .put("effort", effortOf(relaunched.route().route()))
                    .put("choice", relaunched.route().choice())
                    .put("because", relaunched.because());
            case WorkerNotified notified -> payload.put("worker", notified.worker().toString()).put("kind", notified.kind());
            case WorkerSessionEnded ended -> payload.put("worker", ended.worker().toString()).put("reason", ended.reason());
            case WorkerTurnEnded ended -> payload.put("worker", ended.worker().toString());
            case WorkerStoppedOnAnError stopped -> withErrorStop(payload.put("worker", stopped.worker().toString()), stopped.stop());
            case WorkerStillStoppedOnAnError stopped -> withErrorStop(payload.put("worker", stopped.worker().toString()), stopped.stop());
            case WorkerSilentSinceLaunch silent -> payload.put("worker", silent.worker().toString()).put("launchedAt", Columns.text(silent.launchedAt()));
            case WorkerRanOnAnotherLogin ran -> payload.put("worker", ran.worker().toString())
                    .put("login", ran.login().value())
                    .put("ranIn", ran.ranIn())
                    .put("shouldHaveRunIn", ran.shouldHaveRunIn());
            case UsageLimitReached reached -> payload.put("worker", reached.worker().toString())
                    .put("limit", reached.limit().name())
                    .put("resetsAt", Columns.text(reached.limit().resetsAt()));
            case ContextLimitReached reached -> payload.put("worker", reached.worker().toString()).put("fullSince", Columns.text(reached.fullSince()));
            case WorkerStopMissed missed -> payload.put("worker", missed.worker().toString()).put("stoppedAt", Columns.text(missed.stoppedAt()))
                    .put("message", missed.message()).put("noticeTyped", missed.noticeTyped());
            case LimitResumeTyped typed -> payload.put("worker", typed.worker().toString());
            case LimitResumeHeldBack heldBack -> payload.put("worker", heldBack.worker().toString()).put("pane", heldBack.pane().word());
            case WorkerDied died -> payload.put("worker", died.worker().toString()).put("cause", died.cause().word());
            case WorkerStale stale -> payload.put("worker", stale.worker().toString()).put("quietSince", Columns.text(stale.quietSince()));
            case UrgentOnASmallerModel below -> payload.put("worker", below.worker().toString())
                    .put("runsOn", below.runsOn().toString()).put("urgent", below.urgent().toString())
                    .put("heldByAnOverride", below.heldByAnOverride());
            case WorkerBusyTooLong busy -> payload.put("worker", busy.worker().toString()).put("busySince", Columns.text(busy.busySince()));
            case HeavyRunsAtOnce atOnce -> withEach(payload.put("worker", atOnce.worker().toString()).put("run", atOnce.run().words()), "beside",
                    atOnce.beside().stream().map(other -> other.worker() + " " + other.run().words()).toList());
            case DeclaredWaitEnded ended -> withStatus(payload.put("worker", ended.worker().toString()), ended.pause());
            case WorkerQuestionUnanswered unanswered -> withStatus(payload.put("worker", unanswered.worker().toString())
                    .put("askedAt", Columns.text(unanswered.askedAt())), unanswered.question());
            case LostInOutage lost -> payload.put("worker", lost.worker().toString()).put("number", lost.number()).put("cause", lost.cause().word());
            case RecoveryChosen chosen -> payload.put("number", chosen.number()).put("action", chosen.action().word());
            case RecoveryFailed failed -> payload.put("number", failed.number()).put("because", failed.because());
            case WorkerStopRequested stopped -> payload.put("worker", stopped.worker().toString());
            case RecoveryCostRecorded cost -> withTokens(payload.put("worker", cost.worker().toString()).put("launch", cost.launch().word()),
                    cost.tokens());
            case HoldDateArrived due -> payload.put("until", due.until().toString());
            case DeliveryRefused refused -> withEach(payload.put("worker", refused.worker().toString()), "gaps", refused.gaps());
            case DraftRecorded recorded -> payload.put("url", recorded.address().url());
            case DraftOpened opened -> payload.put("url", opened.address().url());
            case DraftMerged merged -> payload.put("url", merged.address().url()).put("landedCommit", merged.landedCommit());
            case DraftClosed closed -> payload.put("url", closed.address().url());
            case StepsAfterLandingListed listed -> withEach(
                    withEach(withWrittenSteps(payload, listed.steps()), "goodToKnow", listed.goodToKnow()), "proven", listed.proven());
            case StepAfterLandingClosed closed -> payload.put("step", closed.step()).put("verbatim", closed.verbatim());
            case StepAfterLandingChecked checked -> withStepCheck(payload.put("step", checked.step()), checked.check());
            case StepAfterLandingNotChecked notChecked -> payload.put("step", notChecked.step()).put("because", notChecked.because())
                    .put("at", Columns.text(notChecked.at()));
            case StepAfterLandingPutBack putBack -> withStepEvidence(payload.put("step", putBack.step()), putBack.evidence());
            case ChecksLeftToThePrimary left -> withEach(payload, "steps", left.checks().stream().map(check -> check.call().toString()).toList());
            case StepAfterLandingMet met -> withMetFact(payload.put("step", met.step()), met.met());
            case StepFactUnreadable unreadable -> payload.put("step", unreadable.step()).put("because", unreadable.because());
            case StepFactReadable readable -> payload.put("step", readable.step());
            case StopReplaced replaced -> payload.put("step", replaced.step()).put("by", replaced.by().value()).put("because", replaced.because());
            case AskAnswered answered -> payload.put("step", answered.step()).put("answer", answered.answer().word()).put("asked", answered.asked())
                    .put("at", Columns.text(answered.at()));
            case RequestTextRefused refused -> withEach(payload.put("url", refused.address().url()), "findings", refused.findings());
            case CloneRefreshed refreshed -> payload.put("project", refreshed.project().value()).put("commit", refreshed.commit());
            case ChangeAppliedToCaptain applied -> withEach(payload, "files", applied.files());
            case ChangeNotApplied notApplied -> payload.put("because", notApplied.because());
            case CleanupRefused refused -> withEach(payload, "findings", refused.findings());
            case FollowUpHeldBack heldBack -> withCommits(payload.put("heldBy", heldBack.heldBy()), heldBack.notLanded());
            case TaskCleanedUp _ -> payload;
            case TaskRetiredOnItsOwn retired -> payload.put("reason", retired.reason()).put("promotionOwed", retired.promotionOwed());
            case PrimaryTaskChanging changing -> payload.put("because", changing.because());
            case TaskCostRecorded recorded -> withCost(payload, recorded.cost());
            case TaskCostRecounted recounted -> withRecount(payload, recounted);
            case ValidationStarted started -> withValidation(payload, started.validation())
                    .put("target", started.validation().target().name())
                    .put("baseCommit", started.validation().baseCommit());
            case StageFinished finished -> withStage(withValidation(payload, finished.validation()), finished.stage());
            case FindingsRaised raised -> withFindings(withStage(withValidation(payload, raised.validation()), raised.stage()), raised.stage());
            case FindingsAnswered answered -> withAnswer(withValidation(payload, answered.validation()).put("stage", answered.stage().word()),
                    answered);
            case ValidationPassed passed -> withValidation(payload, passed.validation());
            case ValidationFailed failed -> withValidation(payload, failed.validation());
            case ReviewerLaunched launched -> withReviewer(withValidation(payload, launched.validation()), launched.reviewer());
            case ReviewerParked parked -> withReviewer(withValidation(payload, parked.validation()), parked.reviewer())
                    .put("limit", parked.reviewer().limitPark().limit().name())
                    .put("resetsAt", Columns.text(parked.reviewer().limitPark().limit().resetsAt()));
            case ReviewerResumed resumed -> withReviewer(withValidation(payload, resumed.validation()), resumed.reviewer());
            case ReviewCutOff cutOff -> withReviewer(withValidation(payload, cutOff.validation()), cutOff.reviewer())
                    .put("cause", cutOff.reviewer().cutOff().cause().word())
                    .put("because", cutOff.reviewer().cutOff().reason())
                    .put("startsAgain", cutOff.startsAgain());
            case TaskKeyed keyed -> payload.put("key", keyed.key().toString());
            case TicketCreated created -> payload.put("key", created.key().toString());
            case TicketChoiceRefused refused -> payload.put("because", refused.because());
            case TicketAddedToSprint added -> payload.put("key", added.key().toString()).put("sprint", added.sprint());
            case TicketLinked linked -> payload.put("key", linked.key().toString()).put("url", linked.url());
            case TicketTransitioned transitioned -> payload.put("key", transitioned.key().toString())
                    .put("from", transitioned.from())
                    .put("to", transitioned.to());
            case TicketUpdateRefused refused -> payload.put("key", refused.key().toString())
                    .put("update", refused.update())
                    .put("because", refused.because());
            case WorkBooked booked -> payload.put("key", booked.key().toString())
                    .put("minutes", booked.minutes())
                    .put("from", Columns.text(booked.from()))
                    .put("workedUntil", Columns.text(booked.workedUntil()));
            case StoryPushed pushed -> payload.put("key", pushed.key().toString()).put("file", pushed.file());
            case StoryNotPushed notPushed -> payload.put("key", notPushed.key().toString()).put("because", notPushed.because());
            case ResearchQueuedFirst queued -> payload.put("research", queued.research().value()).put("category", queued.category().value());
            case ReviewCounted counted -> payload.put("rounds", counted.review().rounds()).put("findings", counted.review().findings());
            case RecheckAsked asked -> payload.put("number", asked.number().toString()).put("note", asked.note());
            case DecisionMaybeOvertaken maybe -> payload.put("number", maybe.number().toString())
                    .put("namedBy", maybe.namedBy().toString())
                    .put("asksForTheTicket", maybe.asksForTheTicket());
            case DecisionKeptOpen kept -> payload.put("number", kept.number().toString()).put("despite", kept.despite().toString());
            case BoardArmed armed -> withEach(payload.put("board", armed.board().value()).put("file", armed.file()), "bound",
                    armed.bound().stream().map(DecisionNumber::toString).toList());
            case BoardRoundPosted posted -> payload.put("board", posted.board().value()).put("link", posted.link()).put("questions", posted.questions());
            case BoardAnswered answered -> payload.put("board", answered.board().value())
                    .put("round", answered.round())
                    .put("prompts", answered.prompts())
                    .put("sessionEnded", answered.sessionEnded())
                    .put("workerGone", answered.workerGone());
            case BoardReceiptNotSent unsent -> payload.put("board", unsent.board().value())
                    .put("file", unsent.file())
                    .put("round", unsent.round())
                    .put("because", unsent.because());
            case BoardClosed closed -> payload.put("board", closed.board().value());
            case BoardRetired retired -> payload.put("board", retired.board().value());
            case BoardAnswerRefused refused -> payload.put("number", refused.number().toString())
                    .put("board", refused.board().value())
                    .put("round", refused.round())
                    .put("verbatim", refused.verbatim())
                    .put("because", refused.because());
            case CaptainSaid said -> payload.put("verbatim", said.verbatim());
            case ScoutPromoted promoted -> payload.put("ship", promoted.ship().value());
            case SlicePlanned planned -> payload.put("plan", planned.plan().toString()).put("number", planned.number()).put("wait", planned.awaits().words());
            case SliceDispatched dispatched -> payload.put("plan", dispatched.plan().toString())
                    .put("number", dispatched.number())
                    .put("worker", Columns.textOf(dispatched.worker()));
            case SliceNotDispatched refused -> payload.put("plan", refused.plan().toString())
                    .put("number", refused.number())
                    .put("because", refused.because());
            case TaskDropped dropped -> withEach(payload.put("captainsWord", dropped.captainsWord()), "discarded", dropped.discarded());
            case WorkDiscarded discarded -> withEach(payload.put("captainsWord", discarded.captainsWord()), "discarded", discarded.discarded());
            case TaskImported imported -> payload.put("oldHome", imported.oldHome());
            case TaskAdopted adopted -> payload.put("branch", adopted.branch().toString())
                    .put("oldCopy", adopted.oldCopy())
                    .put("session", Columns.textOf(adopted.session()));
            case ExchangeMessageArrived arrived -> withMessage(payload, arrived.message());
            case ExchangeOutageBegan began -> payload.put("since", Columns.text(began.outage().since())).put("cause", began.outage().cause());
            case ExchangeMessageConfirmed confirmed -> payload.put("name", confirmed.name().value());
        };
    }

    private static String effortOf(Route route) {
        return route.namesAnEffort() ? route.effort().word() : null;
    }

    private static ObjectNode withMessage(ObjectNode payload, ExchangeMessage message) {
        return payload.put("name", message.name().value())
                .put("sender", message.sender().value())
                .put("sent", Columns.text(message.sent()))
                .put("wantsAReply", message.wantsAReply());
    }

    private void queue(long sequence, Wake wake, Instant at) {
        wakes.enqueue(sequence, wake, at);
        publisher.publishEvent(new WakeQueued(sequence));
    }

    private LoggedEvent loggedEvent(ResultSet row) throws SQLException {
        return new LoggedEvent(
                row.getLong("sequence"),
                Columns.instant(row.getString("at")),
                new Actor(row.getString("actor")),
                row.getString("type"),
                taskOf(row.getString("task_id")),
                json.readTree(row.getString("payload")));
    }

    private static TaskId taskOf(String written) {
        return written == null ? null : new TaskId(written);
    }

    private StageReached stageReached(ResultSet row) throws SQLException {
        JsonNode payload = json.readTree(row.getString("payload"));
        String stage = payload.path(row.getString("type").equals(STAGE_DERIVED) ? "stage" : "to").asString();
        return new StageReached(Columns.instant(row.getString("at")), TaskStage.named(stage), payload.path("reason").asString());
    }

    private static ObjectNode withEach(ObjectNode payload, String field, List<String> values) {
        ArrayNode array = payload.putArray(field);
        values.forEach(array::add);
        return payload;
    }

    private ObjectNode withCost(ObjectNode payload, TaskCost cost) {
        payload.put("model", cost.routeIfKnown().map(route -> route.model().value()).orElse(null))
                .put("effort", cost.routeIfKnown().filter(Route::namesAnEffort).map(route -> route.effort().word()).orElse(null));
        withTokens(payload.putObject("workers"), cost.workers());
        cost.pipelineIfKnown().ifPresentOrElse(pipeline -> withTokens(payload.putObject("pipeline"), pipeline), () -> payload.putNull("pipeline"));
        return payload;
    }

    private ObjectNode withRecount(ObjectNode payload, TaskCostRecounted recounted) {
        withCost(payload.putObject("before"), recounted.before());
        withCost(payload.putObject("after"), recounted.after());
        return payload;
    }

    private static ObjectNode withWrittenSteps(ObjectNode payload, List<WrittenStep> steps) {
        ArrayNode written = payload.putArray("steps");
        steps.forEach(step -> withEach(withItsFact(withItsReason(written.addObject().put("kind", step.kind().word()), step).put("text", step.text()), step),
                "checklist", step.checklist()));
        return payload;
    }

    private static ObjectNode withItsReason(ObjectNode written, WrittenStep step) {
        return step.reason() == null ? written : written.put("reason", step.reason());
    }

    private static ObjectNode withItsFact(ObjectNode written, WrittenStep step) {
        return step.namesAFact() ? written.put("fact", step.fact()) : written;
    }

    private static ObjectNode withStepEvidence(ObjectNode payload, StepEvidence evidence) {
        return switch (evidence) {
            case StepCheck check -> withStepCheck(payload, check);
            case MetFact met -> withMetFact(payload, met);
        };
    }

    private static ObjectNode withMetFact(ObjectNode payload, MetFact met) {
        return payload.put("fact", met.fact()).put("shownBy", met.shownBy()).put("at", Columns.text(met.at()));
    }

    private static ObjectNode withStepCheck(ObjectNode payload, StepCheck check) {
        return payload.put("command", check.command()).put("answer", check.answer()).put("verdict", check.verdict().word()).put("at", Columns.text(check.at()));
    }

    private static ObjectNode withChange(ObjectNode payload, StageChange change) {
        return withCommits(payload.put("from", change.from().word()).put("to", change.to().word()).put("reason", change.reason()), change.notLanded());
    }

    private static ObjectNode withCommits(ObjectNode payload, List<BranchCommit> commits) {
        ArrayNode notLanded = payload.putArray("notLanded");
        commits.forEach(commit -> withCommit(notLanded.addObject(), commit));
        return payload;
    }

    private static ObjectNode withCommit(ObjectNode payload, BranchCommit commit) {
        return payload.put("id", commit.id()).put("subject", commit.subject());
    }

    private static ObjectNode withValidation(ObjectNode payload, Validation validation) {
        return payload.put("validation", validation.id().value()).put("head", validation.head());
    }

    private static ObjectNode withReviewer(ObjectNode payload, Reviewer reviewer) {
        return payload.put("reviewer", reviewer.kind().word()).put("round", reviewer.round()).put("attempt", reviewer.attempt())
                .put("session", reviewer.session().toString());
    }

    private static ObjectNode withStage(ObjectNode payload, ValidationStage stage) {
        return payload.put("stage", stage.name().word()).put("state", stage.state().word());
    }

    private static ObjectNode withFindings(ObjectNode payload, ValidationStage stage) {
        ArrayNode findings = payload.putArray("findings");
        stage.findings().forEach(finding -> findings.addObject()
                .put("severity", finding.severity().word())
                .put("file", finding.file())
                .put("line", finding.line())
                .put("description", finding.description())
                .put("action", finding.action().word())
                .put("rulesCommit", finding.rulesCommit())
                .put("raisedAgainAfter", finding.raisedAgainAfter() == null ? null : finding.raisedAgainAfter().text()));
        return payload;
    }

    private static ObjectNode withAnswer(ObjectNode payload, FindingsAnswered answered) {
        ArrayNode numbers = payload.putArray("findings");
        answered.numbers().forEach(numbers::add);
        return payload.put("answer", answered.answer().kind().word()).put("reason", answered.answer().reason());
    }

    private static ObjectNode withTokens(ObjectNode payload, TokenUsage tokens) {
        return payload.put("input", tokens.input())
                .put("cacheRead", tokens.cacheRead())
                .put("cacheWrite", tokens.cacheWrite())
                .put("output", tokens.output());
    }

    private static ObjectNode withStatus(ObjectNode payload, StatusReport report) {
        return payload.put("state", report.state().word())
                .put("key", Columns.textOf(report.key()))
                .put("until", Columns.text(report.until()))
                .put("text", report.text());
    }

    private static ObjectNode withErrorStop(ObjectNode payload, ErrorStop stop) {
        return payload.put("error", stop.error()).put("stoppedAt", Columns.text(stop.endedAt()));
    }

    private static ObjectNode withIntake(ObjectNode payload, Intake intake) {
        payload.put("kind", intake.kind().word())
                .put("title", intake.title())
                .put("workKey", Columns.textOf(intake.workKey()))
                .put("base", Columns.textOf(intake.base()));
        ArrayNode projects = payload.putArray("projects");
        intake.projects().forEach(project -> projects.add(project.value()));
        ArrayNode blockers = payload.putArray("blockedBy");
        intake.blockedBy().forEach(blocker -> blockers.add(blocker.value()));
        return payload;
    }

    private static ObjectNode withHold(ObjectNode payload, Hold hold) {
        payload.put("kind", hold.kind().word());
        if (hold instanceof Hold.OutsideWait outside) {
            payload.put("party", outside.party());
        }
        return payload.put("reason", hold.why()).put("until", Columns.text(hold.until()));
    }

    private static ObjectNode withEachHold(ObjectNode payload, List<Hold> holds) {
        ArrayNode released = payload.putArray("released");
        holds.forEach(hold -> withHold(released.addObject(), hold));
        return payload;
    }

    private static ObjectNode withAnswer(ObjectNode payload, CaptainAnswer answer) {
        payload.put("verbatim", answer.verbatim())
                .put("option", Columns.textOf(answer.option()))
                .put("interpretation", answer.interpretation())
                .put("channel", answer.channel().word());
        return answer.closesAsOvertaken() ? payload.put("overtakenBy", answer.overtakenBy().toString()) : payload;
    }
}
