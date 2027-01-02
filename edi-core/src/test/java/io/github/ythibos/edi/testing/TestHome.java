package io.github.ythibos.edi.testing;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import javax.sql.DataSource;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.adapter.browser.CaptainsBrowser;
import io.github.ythibos.edi.adapter.browser.WorkersBrowser;
import io.github.ythibos.edi.adapter.build.ProjectBuild;
import io.github.ythibos.edi.adapter.clock.SystemClock;
import io.github.ythibos.edi.adapter.fork.ForkBacklogReader;
import io.github.ythibos.edi.adapter.fork.ForkEnvironment;
import io.github.ythibos.edi.adapter.fork.ForkRoutingRulesReader;
import io.github.ythibos.edi.adapter.git.ExchangeClone;
import io.github.ythibos.edi.adapter.git.Git;
import io.github.ythibos.edi.adapter.git.WorkersClones;
import io.github.ythibos.edi.adapter.git.WorkersCopies;
import io.github.ythibos.edi.adapter.health.CoreMeters;
import io.github.ythibos.edi.adapter.home.DispatchRulesFile;
import io.github.ythibos.edi.adapter.home.HomeSetup;
import io.github.ythibos.edi.adapter.home.EdiConfiguration;
import io.github.ythibos.edi.adapter.home.VisorPictures;
import io.github.ythibos.edi.adapter.home.MachineProfile;
import io.github.ythibos.edi.adapter.home.TaskDirectories;
import io.github.ythibos.edi.adapter.home.WorkersRoot;
import io.github.ythibos.edi.adapter.home.MemoryFiles;
import io.github.ythibos.edi.adapter.home.PersonalConfiguration;
import io.github.ythibos.edi.adapter.home.PersonalLayer;
import io.github.ythibos.edi.adapter.ledger.FleetLedger;
import io.github.ythibos.edi.adapter.machine.MachineBoot;
import io.github.ythibos.edi.adapter.process.ExternalPrograms;
import io.github.ythibos.edi.adapter.process.ProcessTable;
import io.github.ythibos.edi.adapter.registry.ProjectRegistry;
import io.github.ythibos.edi.adapter.runtime.ClaudeLoginFiles;
import io.github.ythibos.edi.adapter.runtime.ClaudeSessions;
import io.github.ythibos.edi.adapter.store.AdoptionStore;
import io.github.ythibos.edi.adapter.store.PrimaryTaskStore;
import io.github.ythibos.edi.adapter.store.BaseMoveSteerStore;
import io.github.ythibos.edi.adapter.store.BoardStore;
import io.github.ythibos.edi.adapter.store.CaptainMessageStore;
import io.github.ythibos.edi.adapter.store.CaptainWordStore;
import io.github.ythibos.edi.adapter.store.CaptainsLookStore;
import io.github.ythibos.edi.adapter.store.CloneRefreshStore;
import io.github.ythibos.edi.adapter.store.ConsoleAccessStore;
import io.github.ythibos.edi.adapter.store.DecisionStore;
import io.github.ythibos.edi.adapter.store.DeliveryStore;
import io.github.ythibos.edi.adapter.store.DispatchStore;
import io.github.ythibos.edi.adapter.store.EventCursorStore;
import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.ExchangeStore;
import io.github.ythibos.edi.adapter.store.InboxStore;
import io.github.ythibos.edi.adapter.store.MemoryCheckStore;
import io.github.ythibos.edi.adapter.store.NoticeStore;
import io.github.ythibos.edi.adapter.store.OneTransactionAtATime;
import io.github.ythibos.edi.adapter.store.OutageStore;
import io.github.ythibos.edi.adapter.store.PipelineReviewStore;
import io.github.ythibos.edi.adapter.store.PlanStore;
import io.github.ythibos.edi.adapter.store.PresenceStore;
import io.github.ythibos.edi.adapter.store.PrimarySessionStore;
import io.github.ythibos.edi.adapter.store.RecoveryCostStore;
import io.github.ythibos.edi.adapter.store.ReviewerStore;
import io.github.ythibos.edi.adapter.store.RuleFirings;
import io.github.ythibos.edi.adapter.store.SparkStore;
import io.github.ythibos.edi.adapter.store.TaskCostStore;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.adapter.store.TicketProposalStore;
import io.github.ythibos.edi.adapter.store.UnplannedShipStore;
import io.github.ythibos.edi.adapter.store.ValidationStore;
import io.github.ythibos.edi.adapter.store.WakeStore;
import io.github.ythibos.edi.adapter.store.WakeStreamStore;
import io.github.ythibos.edi.adapter.store.WorkBookingCutOver;
import io.github.ythibos.edi.adapter.store.WorkKeySequenceStore;
import io.github.ythibos.edi.adapter.store.WorkerStore;
import io.github.ythibos.edi.adapter.tracker.EdiNativeTracker;
import io.github.ythibos.edi.adapter.tracker.GitHubIssuesTracker;
import io.github.ythibos.edi.adapter.tracker.NoTracker;
import io.github.ythibos.edi.adapter.visor.VisorFile;
import io.github.ythibos.edi.adapter.windows.OutlookCalendar;
import io.github.ythibos.edi.adapter.windows.WindowsPowerShell;
import io.github.ythibos.edi.adapter.windows.WindowsToasts;
import io.github.ythibos.edi.application.access.ConsoleAccess;
import io.github.ythibos.edi.application.access.ConsoleHandOffs;
import io.github.ythibos.edi.application.access.OpenConsole;
import io.github.ythibos.edi.application.authority.CaptainsWordEvidence;
import io.github.ythibos.edi.application.board.ArmBoard;
import io.github.ythibos.edi.application.board.BoardDecisionNames;
import io.github.ythibos.edi.application.board.PostBoardRound;
import io.github.ythibos.edi.application.board.BoardListeners;
import io.github.ythibos.edi.application.board.BoardRoundsQuery;
import io.github.ythibos.edi.application.board.ReceiveBoardFeedback;
import io.github.ythibos.edi.application.board.SettleBoardAnswers;
import io.github.ythibos.edi.application.brief.WorkerBriefs;
import io.github.ythibos.edi.application.brief.WrittenBriefs;
import io.github.ythibos.edi.application.decision.AnswerDecision;
import io.github.ythibos.edi.application.call.TickACall;
import io.github.ythibos.edi.application.decision.AskForARecheck;
import io.github.ythibos.edi.application.decision.CloseDecisionRounds;
import io.github.ythibos.edi.application.decision.DecisionListQuery;
import io.github.ythibos.edi.application.decision.DecisionRoundQuery;
import io.github.ythibos.edi.application.decision.OvertakenDecisions;
import io.github.ythibos.edi.application.decision.RaiseDecision;
import io.github.ythibos.edi.application.decision.UndeliveredAnswersQuery;
import io.github.ythibos.edi.application.delivery.AnswerAnAsk;
import io.github.ythibos.edi.application.delivery.AskAboutCriteriaNotMet;
import io.github.ythibos.edi.application.delivery.BaseMoves;
import io.github.ythibos.edi.application.delivery.BaseOnTheForge;
import io.github.ythibos.edi.application.delivery.CaptainCheckouts;
import io.github.ythibos.edi.application.delivery.CleanUpTask;
import io.github.ythibos.edi.application.delivery.CloneRefreshes;
import io.github.ythibos.edi.application.delivery.CopyRetirement;
import io.github.ythibos.edi.application.delivery.CriteriaOfTheItem;
import io.github.ythibos.edi.application.delivery.DeliverAcceptedWork;
import io.github.ythibos.edi.application.delivery.DeliverDraft;
import io.github.ythibos.edi.application.delivery.DeliveryRecords;
import io.github.ythibos.edi.application.delivery.DiscardWork;
import io.github.ythibos.edi.application.delivery.ClaimsOnTheSteps;
import io.github.ythibos.edi.application.delivery.DoneClaims;
import io.github.ythibos.edi.application.delivery.DropTask;
import io.github.ythibos.edi.application.delivery.FollowMerges;
import io.github.ythibos.edi.application.delivery.JudgeStepsByTheirFacts;
import io.github.ythibos.edi.application.delivery.ListStepsOnceMerged;
import io.github.ythibos.edi.application.delivery.StepFactReader;
import io.github.ythibos.edi.application.delivery.FollowUpCarriage;
import io.github.ythibos.edi.application.delivery.FollowUpDecision;
import io.github.ythibos.edi.application.delivery.Forges;
import io.github.ythibos.edi.application.delivery.LandedWorkCheck;
import io.github.ythibos.edi.application.delivery.ProjectOrigins;
import io.github.ythibos.edi.application.delivery.PushBranch;
import io.github.ythibos.edi.application.delivery.ReadTheForge;
import io.github.ythibos.edi.application.delivery.PipelineReadings;
import io.github.ythibos.edi.application.delivery.PushedWorkCheck;
import io.github.ythibos.edi.application.delivery.RecountTaskCosts;
import io.github.ythibos.edi.application.delivery.RetireFinishedWork;
import io.github.ythibos.edi.application.delivery.RequestStages;
import io.github.ythibos.edi.application.delivery.RunsOfRecord;
import io.github.ythibos.edi.application.delivery.RequestTextWatch;
import io.github.ythibos.edi.application.delivery.CheckSteps;
import io.github.ythibos.edi.application.delivery.StepsAfterLanding;
import io.github.ythibos.edi.application.delivery.TaskCosts;
import io.github.ythibos.edi.application.dispatch.AwayLimit;
import io.github.ythibos.edi.application.dispatch.CopyHooks;
import io.github.ythibos.edi.application.dispatch.DispatchTask;
import io.github.ythibos.edi.application.dispatch.GatherBriefFacts;
import io.github.ythibos.edi.application.dispatch.Handovers;
import io.github.ythibos.edi.application.dispatch.IsolatedCopies;
import io.github.ythibos.edi.application.dispatch.LaunchDeferredDispatches;
import io.github.ythibos.edi.application.dispatch.LaunchWorker;
import io.github.ythibos.edi.application.dispatch.ResearchBeforeImplementation;
import io.github.ythibos.edi.application.dispatch.ResearchFirstPilot;
import io.github.ythibos.edi.application.dispatch.ResumeNotes;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.port.Speech;
import io.github.ythibos.edi.application.primary.ShowTheMessageRead;
import io.github.ythibos.edi.application.publish.ReadOutgoingWork;
import io.github.ythibos.edi.application.speech.SpeakFinishedReplies;
import io.github.ythibos.edi.application.speech.ChangeSpeech;
import io.github.ythibos.edi.application.statusline.BranchesOnTheStatusLine;
import io.github.ythibos.edi.application.dispatch.RewriteBrief;
import io.github.ythibos.edi.application.dispatch.RoomForAWorker;
import io.github.ythibos.edi.application.dispatch.TaskBranches;
import io.github.ythibos.edi.application.dispatch.WorkerPlaces;
import io.github.ythibos.edi.application.exchange.CheckTheExchange;
import io.github.ythibos.edi.application.exchange.ConfirmExchangeMessage;
import io.github.ythibos.edi.application.exchange.ExchangeQuery;
import io.github.ythibos.edi.application.fleet.CheckedForTheCaptainQuery;
import io.github.ythibos.edi.application.fleet.DeliveryNotesQuery;
import io.github.ythibos.edi.application.fleet.FleetSnapshotQuery;
import io.github.ythibos.edi.application.fleet.FleetViewQuery;
import io.github.ythibos.edi.application.fleet.TaskLinksQuery;
import io.github.ythibos.edi.application.follow.EventFollowers;
import io.github.ythibos.edi.application.ledger.EmitFleetLedger;
import io.github.ythibos.edi.application.lifecycle.CoreStart;
import io.github.ythibos.edi.application.lifecycle.StopTheCore;
import io.github.ythibos.edi.application.look.CaptainsDeltaQuery;
import io.github.ythibos.edi.application.look.RecordTheCaptainsLook;
import io.github.ythibos.edi.application.memory.DailyMemoryCheck;
import io.github.ythibos.edi.application.memory.MemoryQuery;
import io.github.ythibos.edi.application.memory.WorkaroundTickets;
import io.github.ythibos.edi.application.migration.AdoptForkTask;
import io.github.ythibos.edi.application.migration.BacklogImport;
import io.github.ythibos.edi.application.migration.ExampleConfiguration;
import io.github.ythibos.edi.application.migration.ForkMigrationPlanner;
import io.github.ythibos.edi.application.migration.HomeImportPlanner;
import io.github.ythibos.edi.application.migration.HomeWriter;
import io.github.ythibos.edi.application.migration.MigrateFirstofficer;
import io.github.ythibos.edi.application.personality.AnswerToTheMood;
import io.github.ythibos.edi.application.personality.ChangePersonality;
import io.github.ythibos.edi.application.personality.ExampleQuery;
import io.github.ythibos.edi.application.personality.KeepExamples;
import io.github.ythibos.edi.application.personality.PersonalityQuery;
import io.github.ythibos.edi.application.plan.AddPlan;
import io.github.ythibos.edi.application.plan.CaptainsGo;
import io.github.ythibos.edi.application.plan.DispatchEligibleSlices;
import io.github.ythibos.edi.application.plan.PlanQuery;
import io.github.ythibos.edi.application.port.Tracker;
import io.github.ythibos.edi.application.port.WorkerRuntime;
import io.github.ythibos.edi.application.presence.ChangePresence;
import io.github.ythibos.edi.application.presence.FollowThePresence;
import io.github.ythibos.edi.application.presence.MeetingCalendar;
import io.github.ythibos.edi.application.presence.NoticeTheUnreadableCalendar;
import io.github.ythibos.edi.application.presence.NotifyTheCaptain;
import io.github.ythibos.edi.application.presence.PresenceQuery;
import io.github.ythibos.edi.application.primary.CheckTheSessionAnchor;
import io.github.ythibos.edi.application.primary.DisownedMessages;
import io.github.ythibos.edi.application.primary.FinishTaskItself;
import io.github.ythibos.edi.application.primary.OpenTheConsoleOnRequest;
import io.github.ythibos.edi.application.primary.OpenTheSitrepAtSessionStart;
import io.github.ythibos.edi.application.primary.PrepareThePrimary;
import io.github.ythibos.edi.application.primary.MessagesAwaitingTheirSource;
import io.github.ythibos.edi.application.primary.PrimaryHooks;
import io.github.ythibos.edi.application.primary.PrimarySessions;
import io.github.ythibos.edi.application.primary.PrimaryWaitQuery;
import io.github.ythibos.edi.application.primary.SessionStartDigestQuery;
import io.github.ythibos.edi.application.primary.TakeTaskItself;
import io.github.ythibos.edi.application.publish.CheckedTermsQuery;
import io.github.ythibos.edi.application.publish.DenyLists;
import io.github.ythibos.edi.application.publish.PublicationTargets;
import io.github.ythibos.edi.application.publish.PublishCheck;
import io.github.ythibos.edi.application.rule.FiredRules;
import io.github.ythibos.edi.application.rule.RuleReportQuery;
import io.github.ythibos.edi.application.rule.TakeInSpooledFirings;
import io.github.ythibos.edi.application.spark.CatchSpark;
import io.github.ythibos.edi.application.spark.SortSpark;
import io.github.ythibos.edi.application.statusline.DrawStatusLine;
import io.github.ythibos.edi.application.statusline.StatusLineReadings;
import io.github.ythibos.edi.application.supervision.CurrentRoutes;
import io.github.ythibos.edi.application.supervision.DropFromOutage;
import io.github.ythibos.edi.application.supervision.JudgeWorkers;
import io.github.ythibos.edi.application.supervision.LeaveTheOutageList;
import io.github.ythibos.edi.application.supervision.NoticeDueHolds;
import io.github.ythibos.edi.application.supervision.NoticeUrgentWorkOnASmallerModel;
import io.github.ythibos.edi.application.supervision.OutageHoldList;
import io.github.ythibos.edi.application.supervision.OutageListQuery;
import io.github.ythibos.edi.application.supervision.RecoverFromOutage;
import io.github.ythibos.edi.application.supervision.ResumeAfterUsageLimits;
import io.github.ythibos.edi.application.task.AddTask;
import io.github.ythibos.edi.application.task.BacklogQuery;
import io.github.ythibos.edi.application.task.DecisionReleases;
import io.github.ythibos.edi.application.task.DependantTasks;
import io.github.ythibos.edi.application.task.HoldTask;
import io.github.ythibos.edi.application.task.NoteTask;
import io.github.ythibos.edi.application.task.PromoteScout;
import io.github.ythibos.edi.application.task.RecordItemReading;
import io.github.ythibos.edi.application.task.ReleaseTask;
import io.github.ythibos.edi.application.task.RetitleTask;
import io.github.ythibos.edi.application.task.TaskDetailQuery;
import io.github.ythibos.edi.application.task.TaskListQuery;
import io.github.ythibos.edi.application.task.TaskPriorities;
import io.github.ythibos.edi.application.task.TaskStages;
import io.github.ythibos.edi.application.task.WeekOfWork;
import io.github.ythibos.edi.application.task.WorkedTimes;
import io.github.ythibos.edi.application.ticket.TicketsQuery;
import io.github.ythibos.edi.application.update.InstalledBuild;
import io.github.ythibos.edi.application.update.UpdateWorthQuery;
import io.github.ythibos.edi.application.tracker.BookWorkedTime;
import io.github.ythibos.edi.application.tracker.FollowTickets;
import io.github.ythibos.edi.application.tracker.PushStory;
import io.github.ythibos.edi.application.tracker.JiraProjects;
import io.github.ythibos.edi.application.tracker.KeyTask;
import io.github.ythibos.edi.application.tracker.RefusedTicketUpdates;
import io.github.ythibos.edi.application.tracker.TaskKeys;
import io.github.ythibos.edi.application.tracker.TicketProposals;
import io.github.ythibos.edi.application.tracker.TicketDrifts;
import io.github.ythibos.edi.application.tracker.Trackers;
import io.github.ythibos.edi.application.tracker.WalkTicket;
import io.github.ythibos.edi.application.validation.EndReview;
import io.github.ythibos.edi.application.validation.FinishedStages;
import io.github.ythibos.edi.application.validation.PinnedWorktrees;
import io.github.ythibos.edi.application.validation.PublishStage;
import io.github.ythibos.edi.application.validation.ReportReview;
import io.github.ythibos.edi.application.validation.ReviewQueue;
import io.github.ythibos.edi.application.validation.ReviewerLaunches;
import io.github.ythibos.edi.application.validation.AnswerFindings;
import io.github.ythibos.edi.application.validation.ChecksStage;
import io.github.ythibos.edi.application.validation.ValidationToTheWorker;
import io.github.ythibos.edi.application.validation.ReviewScopes;
import io.github.ythibos.edi.application.validation.StartValidation;
import io.github.ythibos.edi.application.validation.TargetMoves;
import io.github.ythibos.edi.application.validation.SuperviseReviewers;
import io.github.ythibos.edi.application.validation.ValidationQueue;
import io.github.ythibos.edi.application.validation.ValidationStatusQuery;
import io.github.ythibos.edi.application.validation.VerifyStage;
import io.github.ythibos.edi.application.wake.StreamPoll;
import io.github.ythibos.edi.application.wake.WaitForWakes;
import io.github.ythibos.edi.application.wake.WakeStreams;
import io.github.ythibos.edi.application.worker.OpenWorkerQuestionsQuery;
import io.github.ythibos.edi.application.worker.RaiseWorkersAtAStandstill;
import io.github.ythibos.edi.application.worker.RemindOfUnansweredQuestions;
import io.github.ythibos.edi.application.worker.CheckMechanicalChange;
import io.github.ythibos.edi.application.worker.CountRecoveryCost;
import io.github.ythibos.edi.application.worker.GuardToolCall;
import io.github.ythibos.edi.application.visor.ExpressionsOnTheVisor;
import io.github.ythibos.edi.application.visor.ShowTheVisor;
import io.github.ythibos.edi.application.visor.SpeakingOnTheVisor;
import io.github.ythibos.edi.application.worker.HandoverStages;
import io.github.ythibos.edi.application.worker.InboxNotice;
import io.github.ythibos.edi.application.worker.MirrorWorker;
import io.github.ythibos.edi.application.worker.NoticeFullContexts;
import io.github.ythibos.edi.application.worker.NoticeHeavyRunsAtOnce;
import io.github.ythibos.edi.application.worker.NoticeMissedStops;
import io.github.ythibos.edi.application.worker.NoticeMissedLaunches;
import io.github.ythibos.edi.application.worker.NoticeOverdueSteers;
import io.github.ythibos.edi.application.worker.PrimaryProjectChanges;
import io.github.ythibos.edi.application.worker.RecordStatus;
import io.github.ythibos.edi.application.worker.RelaunchWorker;
import io.github.ythibos.edi.application.worker.SteerWorker;
import io.github.ythibos.edi.application.worker.StopWorker;
import io.github.ythibos.edi.application.worker.WorkerContext;
import io.github.ythibos.edi.application.worker.WorkerDetailQuery;
import io.github.ythibos.edi.application.worker.WorkerHooks;
import io.github.ythibos.edi.application.worker.WorkerInbox;
import io.github.ythibos.edi.application.worker.WorkerListQuery;
import io.github.ythibos.edi.application.worker.WorkerTokens;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.delivery.ForgeKind;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.dispatch.ItemReading;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.task.Holds;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskStage;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.validation.ValidationId;
import io.github.ythibos.edi.domain.validation.ValidationOutcome;
import io.github.ythibos.edi.domain.visor.Expression;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

public final class TestHome {

    private static final String WORKERS_ROOT = "workers";
    public static final Instant START = Instant.parse("2026-10-15T09:00:00Z");
    public static final Duration LONGEST_WAIT_FOR_CHECKS = Duration.ofHours(2);

    private final EdiHome home;
    private boolean requiringDeliveryNotes;
    private final JdbcClient jdbc;
    private final TransactionTemplate transaction;
    private final TaskStore tasks;
    private final DecisionStore decisions;
    private final EventLog events;
    private final RuleFirings ruleFirings;
    private final ProjectRegistry registry;
    private final MachineProfile machineProfile;
    private final JsonMapper json = new JsonMapper();
    private final CoreMeters meters = new CoreMeters(new SimpleMeterRegistry());
    private final DispatchStore dispatches;
    private final WorkerStore workers;
    private final WorkerTokens workerTokens;
    private final InboxStore inbox;
    private final FakeWorkerRuntime runtime;
    private final ManualClock clock;
    private final StatusLineReadings statusLineReadings;
    private final ConsoleHandOffs consoleHandOffs;
    private final ExternalPrograms programs = new ExternalPrograms();
    private final Git git = new Git(programs);
    private InstalledBuild installedBuild;
    private final WorkersCopies workersCopies = new WorkersCopies(git);
    private ProjectBuild build = new ProjectBuild(programs);
    private final ProcessTable processes = new ProcessTable();
    private final WakeStore wakes;
    private final PrimarySessionStore primarySessions;
    private final ObservedReplyHearings replyHearings = new ObservedReplyHearings();
    private Speech speech = new RecordingSpeech(START);
    private final NoticeStore notices;
    private final OutageStore outages;
    private final RecoveryCostStore recoveryCosts;
    private final DeliveryStore deliveries;
    private final CloneRefreshStore cloneRefreshes;
    private final TaskCostStore taskCosts;
    private final FakeForge forge;
    private final FakeForge gitLabForge;
    private final WorkersRoot workersRoot;
    private final FakeJira jira = new FakeJira();
    private Tracker jiraAdapter = jira;
    private final WorkKeySequenceStore workKeySequences;
    private final TicketProposalStore ticketProposals;
    private final EventCursorStore eventCursors;
    private final UnplannedShipStore unplannedShips;
    private final PipelineReviewStore reviews;
    private final BoardStore boards;
    private final CaptainWordStore captainWords;
    private final DisownedMessages disownedMessages;
    private final CaptainMessageStore captainMessages;
    private final SparkStore sparks;
    private final PresenceStore presence;
    private final AdoptionStore adoptions;
    private final PrimaryTaskStore primaryTasks;
    private final ValidationStore validations;
    private final ReviewerStore reviewers;
    private PinnedWorktrees pinnedWorktrees;
    private ValidationQueue validationQueue;
    private ValidationsQueuedByHand validationsQueuedByHand;
    private String oldPauseResurfaceSeconds = "";
    private final FakeBoardHost boardHost = new FakeBoardHost();
    private WindowsStandIn windowsSide;
    private String searchPath;
    private MeetingCalendar meetingCalendar;
    private BoardListeners boardListeners;
    private NoticeHeavyRunsAtOnce heavyRunsAtOnce;
    private CheckTheExchange exchangeCheck;
    private final CoreStart coreStart;
    private ReviewQueue reviewQueue;
    private TaskPriorities taskPriorities;
    private ReviewerLaunches reviewerLaunches;

    private TestHome(EdiHome home, DataSource store, FakeWorkerRuntime runtime, ManualClock clock) {
        this.home = home;
        this.runtime = runtime;
        this.clock = clock;
        this.coreStart = new CoreStart(clock);
        this.statusLineReadings = new StatusLineReadings(clock);
        this.consoleHandOffs = new ConsoleHandOffs(clock);
        this.forge = new FakeForge(ForgeKind.GITHUB, clock);
        this.gitLabForge = new FakeForge(ForgeKind.GITLAB, clock);
        this.jdbc = JdbcClient.create(store);
        this.transaction = new TransactionTemplate(new OneTransactionAtATime(store));
        this.tasks = new TaskStore(jdbc);
        this.decisions = new DecisionStore(jdbc);
        this.wakes = new WakeStore(jdbc, meters);
        this.events = new EventLog(jdbc, json, wakes, _ -> { });
        this.ruleFirings = new RuleFirings(jdbc);
        this.machineProfile = new MachineProfile(home);
        this.workersRoot = workersRootIn(home);
        this.registry = new ProjectRegistry(home, machineProfile);
        this.dispatches = new DispatchStore(jdbc);
        this.workers = new WorkerStore(jdbc);
        this.workerTokens = new WorkerTokens(workers, transaction);
        this.inbox = new InboxStore(jdbc);
        this.primarySessions = new PrimarySessionStore(jdbc);
        this.notices = new NoticeStore(jdbc);
        this.outages = new OutageStore(jdbc);
        this.recoveryCosts = new RecoveryCostStore(jdbc);
        this.deliveries = new DeliveryStore(jdbc);
        this.cloneRefreshes = new CloneRefreshStore(jdbc);
        this.taskCosts = new TaskCostStore(jdbc);
        this.workKeySequences = new WorkKeySequenceStore(jdbc);
        this.ticketProposals = new TicketProposalStore(jdbc);
        this.eventCursors = new EventCursorStore(jdbc);
        this.unplannedShips = new UnplannedShipStore(jdbc);
        this.reviews = new PipelineReviewStore(jdbc);
        this.boards = new BoardStore(jdbc);
        this.captainWords = new CaptainWordStore(jdbc);
        this.captainMessages = new CaptainMessageStore(jdbc);
        this.disownedMessages = new DisownedMessages(captainMessages, captainWords, runtime, clock, transaction);
        this.sparks = new SparkStore(jdbc);
        this.presence = new PresenceStore(jdbc, _ -> { });
        this.adoptions = new AdoptionStore(jdbc);
        this.primaryTasks = new PrimaryTaskStore(jdbc);
        this.validations = new ValidationStore(jdbc);
        this.reviewers = new ReviewerStore(jdbc);
    }

    public static WorkersRoot workersRootIn(EdiHome home) {
        return new WorkersRoot(home, new MachineProfile(home), home.root().resolve(WORKERS_ROOT).toString());
    }

    public static TestHome in(Path directory) throws IOException {
        return openedIn(directory, new FakeWorkerRuntime(), new ManualClock(START)).on(MachineFixture.current());
    }

    public TestHome on(MachineFixture machine) throws IOException {
        return writing("config/machine.yaml", machine.profile());
    }

    public TestHome restarted() throws IOException {
        return openedIn(home.root(), runtime, clock);
    }

    public void restartTheMachine() throws IOException {
        Files.writeString(bootIdFile(home.root()), UUID.randomUUID().toString());
        runtime.loseTheServer();
    }

    private static TestHome openedIn(Path directory, FakeWorkerRuntime runtime, ManualClock clock) throws IOException {
        DataSource store = MigratedStore.openedAt(new EdiHome(directory).store());
        if (!Files.exists(bootIdFile(directory))) {
            Files.writeString(bootIdFile(directory), UUID.randomUUID().toString());
        }
        EdiHome home = new EdiHome(directory);
        new TaskDirectories(home, workersRootIn(home)).moveToTheWorkersRoot();
        return new TestHome(home, store, runtime, clock);
    }

    private static Path bootIdFile(Path directory) {
        return directory.resolve("boot_id");
    }

    public TestHome registering(String projectsYaml) throws IOException {
        Files.createDirectories(home.projectRegistry().getParent());
        Files.writeString(home.projectRegistry(), projectsYaml);
        return this;
    }

    public TestHome withTheClaudeLogin(String login, Path configDirectory) throws IOException {
        YAMLMapper yaml = new YAMLMapper();
        ObjectNode profile = (ObjectNode) yaml.readTree(Files.readString(home.machineProfile()));
        ObjectNode claude = profile.get("claude") instanceof ObjectNode existing ? existing : profile.putObject("claude");
        ObjectNode logins = claude.get("logins") instanceof ObjectNode existing ? existing : claude.putObject("logins");
        logins.putObject(login).put("configDirectory", configDirectory.toString());
        return writing("config/machine.yaml", yaml.writeValueAsString(profile));
    }

    public TestHome writing(String file, String content) throws IOException {
        Path written = home.root().resolve(file);
        Files.createDirectories(written.getParent());
        Files.writeString(written, content);
        return this;
    }

    public TestHome withAPlaceholderForEveryExpression(String setting) throws IOException {
        StringBuilder profile = new StringBuilder("visor:\n  " + setting + "\n  pictures:\n");
        for (Expression expression : Expression.values()) {
            String picture = "visor/" + expression.word() + ".png";
            writing(picture, "a plain placeholder");
            profile.append("    ").append(expression.word()).append(": ").append(picture).append("\n");
        }
        return writing("config/machine.yaml", profile.toString());
    }

    public TestHome speakingThrough(Speech program) {
        speech = program;
        return this;
    }

    public TestHome storing(List<Task> fixtureTasks) {
        transaction.executeWithoutResult(_ -> fixtureTasks.forEach(tasks::insert));
        return this;
    }

    public TestHome storingWithTheirItemsRead(List<Task> fixtureTasks) {
        storing(fixtureTasks);
        fixtureTasks.stream().filter(task -> ItemReading.isOwedBefore(CategoryId.IMPLEMENTATION, task.intake())).map(Task::id).forEach(this::itemReadOf);
        return this;
    }

    public void itemReadOf(TaskId ship) {
        recordItemReading().record(new TaskReference.ById(ship), new ItemReading(List.of()), Actor.PRIMARY);
    }

    public void putInFlight(TaskId id) {
        putAt(id, TaskStage.WORKING);
    }

    public void markDone(TaskId id) {
        putAt(id, TaskStage.RETIRED);
    }

    public void putAt(TaskId id, TaskStage stage) {
        transaction.executeWithoutResult(_ -> {
            Task task = tasks.get(id);
            tasks.update(new Task(task.id(), task.intake(), stage, task.notes(), stage.isClosed() ? Holds.none() : task.holds(), task.created(),
                    stage.isClosed() ? clock.now() : null));
        });
    }

    public void inOneTransaction(Runnable work) {
        transaction.executeWithoutResult(_ -> work.run());
    }

    public TestHome continuingDecisionsFrom(int highestNumberSoFar) {
        jdbc.sql("update meta set value = :highest where name = 'decision_seq'").param("highest", highestNumberSoFar).update();
        return this;
    }

    public ManualClock clock() {
        return clock;
    }

    public JdbcClient jdbc() {
        return jdbc;
    }

    public TaskStore tasks() {
        return tasks;
    }

    public DecisionStore decisions() {
        return decisions;
    }

    public TransactionTemplate transaction() {
        return transaction;
    }

    public CoreMeters meters() {
        return meters;
    }

    public FiredRules firedRules() {
        return new FiredRules(ruleFirings, Duration.ofDays(400), clock, transaction);
    }

    public TakeInSpooledFirings takeInSpooledFirings() {
        return new TakeInSpooledFirings(home, ruleFirings, json, transaction);
    }

    public RuleReportQuery ruleReport() {
        return new RuleReportQuery(ruleFirings, transaction);
    }

    public EventLog events() {
        return events;
    }

    public ProjectRegistry registry() {
        return registry;
    }

    public AddTask addTask() {
        return new AddTask(tasks, events, registry, taskKeys(), ticketProposals(), clock, transaction);
    }

    public PlanStore plans() {
        return new PlanStore(jdbc);
    }

    public AddPlan addPlan() {
        return new AddPlan(addTask(), captainsGo(), plans(), events, registry, clock, transaction);
    }

    public PlanQuery planQuery() {
        return new PlanQuery(plans(), tasks, dispatches, transaction);
    }

    public DispatchEligibleSlices dispatchEligibleSlices() {
        return new DispatchEligibleSlices(plans(), planQuery(), captainsGo(), dispatchTask(), roomForAWorker(), events, clock, transaction);
    }

    public CaptainsGo captainsGo() {
        return new CaptainsGo(decisions, tasks, captainsWord(), transaction);
    }

    public TaskLinksQuery taskLinks() {
        return new TaskLinksQuery(workersRoot, registry, trackers(), dispatches, deliveries, runsOfRecord(), boards, decisions, transaction);
    }

    public Trackers trackers() {
        return new Trackers(List.of(jiraAdapter, new EdiNativeTracker(workKeySequences), new GitHubIssuesTracker(), new NoTracker()), machineProfile());
    }

    public TaskKeys taskKeys() {
        return new TaskKeys(registry, trackers());
    }

    public TicketProposals ticketProposals() {
        return new TicketProposals(ticketProposals, tasks, decisions, raiseDecision(), overtakenDecisions(), events, ruleFirings, registry, trackers(),
                clock, transaction);
    }

    public KeyTask keyTask() {
        return new KeyTask(tasks, events, taskKeys(), ticketProposals(), captainsWord(), decisionReleases(), clock, transaction);
    }

    public WalkTicket walkTicket() {
        return new WalkTicket(new JiraProjects(registry), trackers());
    }

    public TicketDrifts ticketDrifts() {
        return new TicketDrifts(new JiraProjects(registry), trackers(), forges(), git);
    }

    public FakeJira jira() {
        return jira;
    }

    public TestHome buildingWith(ProjectBuild projectBuild) {
        build = projectBuild;
        return this;
    }

    public TestHome trackingWith(Tracker adapter) {
        jiraAdapter = adapter;
        return this;
    }

    public NoteTask noteTask() {
        return new NoteTask(tasks, events, rewriteBrief(), clock, transaction);
    }

    public RetitleTask retitleTask() {
        return new RetitleTask(tasks, events, clock, transaction);
    }

    public RecordItemReading recordItemReading() {
        return new RecordItemReading(tasks, decisions, events, clock, transaction);
    }

    public RewriteBrief rewriteBrief() {
        return new RewriteBrief(tasks, dispatches, workers, registry, gatherBriefFacts(), currentRoutes(), writtenBriefs(),
                transaction);
    }

    public GatherBriefFacts gatherBriefFacts() {
        return new GatherBriefFacts(home, workersRoot, machineProfile(), researchBeforeImplementation(), runtime, stepsAfterLanding(), criteriaOfTheItem());
    }

    public WrittenBriefs writtenBriefs() {
        return new WrittenBriefs(workersRoot, new WorkerBriefs());
    }

    public HoldTask holdTask() {
        return new HoldTask(tasks, events, clock, transaction);
    }

    public ReleaseTask releaseTask() {
        return new ReleaseTask(tasks, decisionReleases(), events, clock, transaction);
    }

    public RaiseDecision raiseDecision() {
        return new RaiseDecision(tasks, decisions, ticketProposals, events, clock, transaction);
    }

    public DecisionRoundQuery decisionRounds() {
        return new DecisionRoundQuery(decisions, tasks, boards, events, transaction);
    }

    public CloseDecisionRounds closeDecisionRounds() {
        return new CloseDecisionRounds(decisionRounds(), decisions, events, clock, transaction);
    }

    public AnswerDecision answerDecision() {
        return new AnswerDecision(tasks, decisions, events, ticketProposals(), decisionReleases(), steerWorker(), overtakenDecisions(), clock, transaction);
    }

    public OvertakenDecisions overtakenDecisions() {
        return new OvertakenDecisions(decisions, events, wakes, ticketProposals, clock, transaction);
    }

    public DecisionReleases decisionReleases() {
        return new DecisionReleases(tasks, decisions, taskStages(), dependantTasks(), events);
    }

    public TaskStages taskStages() {
        return new TaskStages(tasks, events, leaveTheOutageList());
    }

    public LeaveTheOutageList leaveTheOutageList() {
        return new LeaveTheOutageList(outages, tasks, events);
    }

    public BacklogQuery backlog() {
        return new BacklogQuery(tasks, transaction);
    }

    public TaskListQuery taskList() {
        return new TaskListQuery(tasks, transaction);
    }

    public TaskDetailQuery taskDetail() {
        return new TaskDetailQuery(tasks, decisions, deliveries, runsOfRecord(), taskCosts, workedTimes(), events, clock, transaction);
    }

    public WorkerDetailQuery workerDetail() {
        return new WorkerDetailQuery(tasks, workers, inbox, runsOfRecord(), transaction);
    }

    public WeekOfWork weekOfWork() {
        return new WeekOfWork(tasks, taskCosts, reviews, workedTimes(), registry, trackers(), clock, transaction);
    }

    public WorkedTimes workedTimes() {
        return new WorkedTimes(events);
    }

    public DecisionListQuery decisionList() {
        return new DecisionListQuery(decisions, transaction);
    }

    public FleetSnapshotQuery fleetSnapshot() {
        return new FleetSnapshotQuery(tasks, decisions, workers, runsOfRecord(), deliveries, inbox, boards, events, deliveryNotes(), stepsAfterLanding(), planQuery(),
                ticketsQuery(), registry(), updateWorthQuery(), clock, transaction);
    }

    public Path checkout() {
        return home.root().resolve("checkout");
    }

    public InstalledBuild installedBuild() {
        if (installedBuild == null) {
            installedBuild = new InstalledBuild(home, checkout(), git);
        }
        return installedBuild;
    }

    public UpdateWorthQuery updateWorthQuery() {
        return new UpdateWorthQuery(installedBuild(), deliveries, tasks);
    }

    public ForkMigrationPlanner forkMigrationPlanner() {
        return new ForkMigrationPlanner(new ForkBacklogReader(json), homeImportPlanner(), clock);
    }

    public HomeImportPlanner homeImportPlanner() {
        return new HomeImportPlanner(home, registry, machineProfile(), new PersonalConfiguration(home), dispatchRulesFile(), new ExampleConfiguration(),
                new ForkRoutingRulesReader(json), new ForkEnvironment(oldPauseResurfaceSeconds), git);
    }

    public MigrateFirstofficer migrateFirstofficer() {
        return new MigrateFirstofficer(home, forkMigrationPlanner(), backlogImport(), new HomeWriter(home));
    }

    public BacklogImport backlogImport() {
        return new BacklogImport(tasks, decisions, workKeySequences, events, clock, transaction);
    }

    public AdoptForkTask adoptForkTask() {
        return new AdoptForkTask(workersRoot, forkMigrationPlanner(), backlogImport(), tasks, registry, isolatedCopies(), workersCopies, adoptions, claudeSessions(), events, git,
                processes, clock, transaction);
    }

    public ClaudeSessions claudeSessions() {
        return new ClaudeSessions(new ClaudeLoginFiles(home.root()), machineProfile());
    }

    public Path claudeSessionFolders() {
        return home.root().resolve(".claude").resolve("projects");
    }

    public AdoptionStore adoptions() {
        return adoptions;
    }

    public TestHome rememberingTheOldPauseResurface(String seconds) {
        oldPauseResurfaceSeconds = seconds;
        return this;
    }

    public EdiHome home() {
        return home;
    }

    public FakeWorkerRuntime runtime() {
        return runtime;
    }

    public WorkerStore workers() {
        return workers;
    }

    public DispatchStore dispatches() {
        return dispatches;
    }

    public InboxStore inbox() {
        return inbox;
    }

    public Git git() {
        return git;
    }

    public MachineProfile machineProfile() {
        return machineProfile;
    }

    public PrepareThePrimary prepareThePrimary(Path checkout) {
        return new PrepareThePrimary(home, new MemoryFiles(home), new PersonalLayer(checkout), clock);
    }

    public StopTheCore stopTheCore() {
        return new StopTheCore(workerPlaces(), stopWorker(), captainsWord(), reviewerLaunches());
    }

    public PresenceStore presenceStore() {
        return presence;
    }

    public PresenceQuery presenceQuery() {
        return new PresenceQuery(presence, clock, transaction);
    }

    public ChangePresence changePresence() {
        return new ChangePresence(presence, workerPlaces(), meetingCalendar(), clock, transaction);
    }

    public FollowThePresence followThePresence() {
        return new FollowThePresence(presence, primarySessions, meetingCalendar(), new PersonalConfiguration(home), clock, transaction);
    }

    public NotifyTheCaptain notifyTheCaptain() {
        return new NotifyTheCaptain(presence, tasks, windowsToasts(), transaction);
    }

    public DailyMemoryCheck dailyMemoryCheck() {
        return new DailyMemoryCheck(memory(), new MemoryCheckStore(jdbc), windowsToasts(), firedRules(), clock, transaction);
    }

    public synchronized MeetingCalendar meetingCalendar() {
        if (meetingCalendar == null) {
            meetingCalendar = new MeetingCalendar(new OutlookCalendar(programs, machineProfile(), json, windowsPowerShell(), clock), new PersonalConfiguration(home), clock);
        }
        return meetingCalendar;
    }

    public NoticeTheUnreadableCalendar noticeTheUnreadableCalendar() {
        return new NoticeTheUnreadableCalendar(meetingCalendar(), presenceQuery(), windowsToasts());
    }

    public WindowsToasts windowsToasts() {
        return new WindowsToasts(programs, machineProfile(), windowsPowerShell());
    }

    public WindowsPowerShell windowsPowerShell() {
        return new WindowsPowerShell(machineProfile(), windowsSide().windowsDirectory(), searchPath == null ? windowsSide().windowsDirectory().toString() : searchPath);
    }

    public TestHome searchingThePath(String searchPath) {
        this.searchPath = searchPath;
        return this;
    }

    public synchronized WindowsStandIn windowsSide() {
        if (windowsSide == null) {
            try {
                windowsSide = WindowsStandIn.in(home.root().resolve("windows-side"));
            } catch (IOException unwritable) {
                throw new UncheckedIOException(unwritable);
            }
        }
        return windowsSide;
    }

    public WorkKeySequenceStore workKeySequences() {
        return workKeySequences;
    }

    public HomeSetup homeSetup() {
        return new HomeSetup(home);
    }

    public MemoryQuery memory() {
        return new MemoryQuery(new MemoryFiles(home), machineProfile(), new WorkaroundTickets(tasks, registry, trackers(), transaction), clock);
    }

    public DispatchRulesFile dispatchRulesFile() {
        return new DispatchRulesFile(home, json);
    }

    public WorkersRoot workersRoot() {
        return workersRoot;
    }

    public WorkersCopies workersCopies() {
        return workersCopies;
    }

    public IsolatedCopies isolatedCopies() {
        return new IsolatedCopies(workersRoot, git, new WorkersClones(git), workersCopies, new CopyHooks(workersRoot, git), forges());
    }

    public WorkerPlaces workerPlaces() {
        return new WorkerPlaces(workers, tasks, primaryTasks, runsOfRecord(), runtime, processes);
    }

    public WorkerTokens workerTokens() {
        return workerTokens;
    }

    public Path browserCaches() {
        return home.root().resolve("browser-caches");
    }

    private WorkersBrowser workersBrowser() {
        return new WorkersBrowser(programs, home, "", browserCaches());
    }

    public LaunchWorker launchWorker() {
        return launchWorkerOn(runtime);
    }

    public LaunchWorker launchWorkerOn(WorkerRuntime workerRuntime) {
        return new LaunchWorker(home, workersRoot, tasks, dispatches, workers, adoptions, boards, leaveTheOutageList(), events, registry, machineProfile(),
                currentRoutes(), isolatedCopies(), new WorkerPlaces(workers, tasks, primaryTasks, runsOfRecord(), workerRuntime, processes), new WorkerBriefs(),
                writtenBriefs(), gatherBriefFacts(), resumeNotes(), new Handovers(git, workersCopies, resumeNotes(), runsOfRecord(), researchBeforeImplementation(), transaction),
                workerTokens(), workerRuntime, processes, machineBoot(), workersBrowser(), taskStages(), meters, clock, transaction);
    }

    private ResumeNotes resumeNotes() {
        return new ResumeNotes(git, workersCopies, inbox, decisions, transaction);
    }

    public ResearchBeforeImplementation researchBeforeImplementation() {
        return new ResearchBeforeImplementation(workersRoot, tasks, dispatches, unplannedShips, events, clock, transaction);
    }

    public DispatchTask dispatchTask() {
        return new DispatchTask(tasks, dispatches, taskBranches(), primaryTasks, plans(), events, registry, machineProfile(), dispatchRulesFile(), currentRoutes(),
                workerPlaces(), launchWorker(), cloneRefreshes(), researchBeforeImplementation(), awayLimit(), captainsWord(), clock, transaction);
    }

    public LaunchDeferredDispatches launchDeferredDispatches() {
        return new LaunchDeferredDispatches(dispatches, tasks, roomForAWorker(), launchWorker(), events, clock,
                transaction);
    }

    public RoomForAWorker roomForAWorker() {
        return new RoomForAWorker(registry, workerPlaces(), awayLimit(), cloneRefreshes(), transaction);
    }

    public AwayLimit awayLimit() {
        return new AwayLimit(presence, workerPlaces());
    }

    public WorkerContext workerContext() {
        return new WorkerContext(workersRoot, tasks, dispatches, registry);
    }

    public CaptainCheckouts captainCheckouts() {
        return new CaptainCheckouts(git, workersCopies, events, clock, transaction);
    }

    public RecordStatus recordStatus() {
        return new RecordStatus(workers, events, new PersonalConfiguration(home), doneClaims(), deliverAcceptedWork(), followMerges(),
                handoverStages(), clock, transaction);
    }

    public HandoverStages handoverStages() {
        return new HandoverStages(tasks, inbox, deliveryRecords(), taskStages(), askAboutCriteriaNotMet());
    }

    public AskAboutCriteriaNotMet askAboutCriteriaNotMet() {
        return new AskAboutCriteriaNotMet(decisions, raiseDecision(), transaction);
    }

    public CriteriaOfTheItem criteriaOfTheItem() {
        return new CriteriaOfTheItem(forges(), dispatches(), tasks, plans(), transaction);
    }

    public Forges forges() {
        return new Forges(List.of(forge, gitLabForge));
    }

    public DeliveryRecords deliveryRecords() {
        return new DeliveryRecords(forges(), workerContext(), deliveries, validations, events, clock);
    }

    public DoneClaims doneClaims() {
        return new DoneClaims(workerContext(), git, workersCopies, inbox, deliveryRecords(), landedWork(), forges(), publishCheck(), runsOfRecord(), notesOfTheDone(),
                new ClaimsOnTheSteps(stepsAfterLanding(), stepFactReader(), machineProfile), criteriaOfTheItem(), decisions, events, clock, transaction);
    }

    public DeliverAcceptedWork deliverAcceptedWork() {
        return new DeliverAcceptedWork(workerContext(), deliveryRecords(), followMerges(), captainCheckouts(), cleanUpTask(), transaction);
    }

    public CheckedTermsQuery checkedTerms() {
        return new CheckedTermsQuery(registry, new DenyLists(home, new PublicationTargets(workersRoot, git, workersCopies, registry, machineProfile(), forges())));
    }

    public PublishCheck publishCheck() {
        PublicationTargets targets = new PublicationTargets(workersRoot, git, workersCopies, registry, machineProfile(), forges());
        return new PublishCheck(home, git, new GitleaksWhereInstalled(programs, json), targets, new DenyLists(home, targets), new ReadOutgoingWork(git, workersCopies, targets));
    }

    public DeliverDraft deliverDraft() {
        return new DeliverDraft(tasks, workerContext(), publishCheck(), forges(), deliveryRecords(), git, workersCopies, transaction);
    }

    public CloneRefreshes cloneRefreshes() {
        return new CloneRefreshes(cloneRefreshes, registry, git, projectOrigins(), events, clock, transaction);
    }

    public ProjectOrigins projectOrigins() {
        return new ProjectOrigins(git, new WorkersClones(git), workersRoot);
    }

    public void fetchesTheOriginOf(String project) {
        projectOrigins().fetch(registry.entryOf(new ProjectName(project)));
    }

    public PushBranch pushBranch() {
        return new PushBranch(workerContext(), workersCopies, projectOrigins(), baseOnTheForge(), publishCheck(), forges(), deliveryRecords(), git,
                transaction);
    }

    public BaseOnTheForge baseOnTheForge() {
        return new BaseOnTheForge(projectOrigins(), git);
    }

    public ReadTheForge readTheForge() {
        return new ReadTheForge(workerContext(), forges(), transaction);
    }

    public LandedWorkCheck landedWork() {
        return new LandedWorkCheck(git, workersCopies, deliveries, transaction);
    }

    public CleanUpTask cleanUpTask() {
        return new CleanUpTask(tasks, deliveries, taskCosts, reviews, events, workerContext(), landedWork(), costCounting(), pipelineReadings(), copyRetirement(),
                dependantTasks(), taskStages(), clock, transaction);
    }

    public RetireFinishedWork retireFinishedWork() {
        return new RetireFinishedWork(tasks, decisions, boards, events, workerContext(), cleanUpTask(), transaction);
    }

    public TaskCosts costCounting() {
        return new TaskCosts(workers, runtime, pipelineReadings(), clock, transaction);
    }

    public RecountTaskCosts recountTaskCosts() {
        return new RecountTaskCosts(taskCosts, workerContext(), pipelineReadings(), events, clock, transaction);
    }

    public CopyRetirement copyRetirement() {
        return new CopyRetirement(home, workers, boards, events, workersRoot, workersCopies, landedWork(), runtime, boardListeners(), followUpCarriage(), transaction);
    }

    public DropTask dropTask() {
        return new DropTask(tasks, dispatches, events, workerContext(), landedWork(), copyRetirement(), captainsWord(), dependantTasks(),
                ticketProposals(), taskStages(), clock, transaction);
    }

    public DependantTasks dependantTasks() {
        return new DependantTasks(tasks);
    }

    public DiscardWork discardWork() {
        return new DiscardWork(tasks, events, workerContext(), landedWork(), copyRetirement(), captainsWord(), clock, transaction);
    }

    public FollowUpCarriage followUpCarriage() {
        return new FollowUpCarriage(decisions, dispatches, landedWork(), transaction);
    }

    public DropFromOutage dropFromOutage() {
        return new DropFromOutage(leaveTheOutageList(), dropTask(), clock, transaction);
    }

    public PromoteScout promoteScout() {
        return new PromoteScout(tasks, addTask(), events, captainsWord(), workersRoot, clock, transaction);
    }

    public DisownedMessages disownedMessages() {
        return disownedMessages;
    }

    public CaptainWordStore captainWords() {
        return captainWords;
    }

    public CaptainMessageStore captainMessages() {
        return captainMessages;
    }

    public CaptainsWordEvidence captainsWord() {
        return new CaptainsWordEvidence(captainWords, captainMessages, primarySessions, primarySessions(), messagesAwaitingTheirSource(), tasks, decisions, plans(), events, clock, transaction);
    }

    public FollowMerges followMerges() {
        return new FollowMerges(tasks, deliveries, events, registry, workerContext(), forges(), deliveryRecords(), cloneRefreshes(), cleanUpTask(),
                landedWork(), taskStages(), requestStages(), steerWorker(), baseMoves(), followUpDecision(), requestTextWatch(), pushStory(),
                listStepsOnceMerged(), stepsAfterLanding(),
                clock, transaction);
    }

    public PushStory pushStory() {
        return new PushStory(tasks, registry, trackers(), git, events, ruleFirings, clock, transaction);
    }

    public ListStepsOnceMerged listStepsOnceMerged() {
        return new ListStepsOnceMerged(events, deliveryNotes(), stepsAfterLanding(), judgeStepsByTheirFacts());
    }

    public JudgeStepsByTheirFacts judgeStepsByTheirFacts() {
        return new JudgeStepsByTheirFacts(stepsAfterLanding(), stepFactReader(), events, clock, transaction);
    }

    private StepFactReader stepFactReader() {
        return new StepFactReader(updateWorthQuery(), pushStory(), tasks, deliveries, registry, forges(), new EdiConfiguration(home));
    }

    public StepsAfterLanding stepsAfterLanding() {
        return new StepsAfterLanding(events, tasks, ticketsQuery(), updateWorthQuery(), clock, transaction);
    }

    public TicketsQuery ticketsQuery() {
        return new TicketsQuery(tasks, plans(), events, machineProfile, transaction);
    }

    public BaseMoves baseMoves() {
        return new BaseMoves(tasks, deliveries, workerContext(), steerWorker());
    }

    public RequestStages requestStages() {
        return new RequestStages(tasks, deliveries, runsOfRecord(), registry(), taskStages(), steerWorker(), clock, transaction);
    }

    public RequestTextWatch requestTextWatch() {
        return new RequestTextWatch(workerContext(), forges(), publishCheck(), deliveries, events, ruleFirings, steerWorker(), clock, transaction);
    }

    public FollowUpDecision followUpDecision() {
        return new FollowUpDecision(raiseDecision(), tasks, decisions, events, transaction);
    }

    public ValidationStore validations() {
        return validations;
    }

    public StartValidation startValidation() {
        return new StartValidation(workerContext(), deliveries, validations, events, git, workersCopies, projectOrigins(), requestTextWatch(), workersRoot, validationQueue(), reviewScopes(), finishedStages(),
                targetMoves(), handoverStages(), clock, transaction);
    }

    public RunsOfRecord runsOfRecord() {
        return new RunsOfRecord(tasks, registry, validations);
    }

    public TargetMoves targetMoves() {
        return new TargetMoves(steerWorker(), clock, transaction);
    }

    public ReviewScopes reviewScopes() {
        return new ReviewScopes(git);
    }

    public AnswerFindings answerFindings() {
        return new AnswerFindings(validations, workerContext(), git, workersCopies, events, clock, transaction);
    }

    public ValidationToTheWorker validationToTheWorker() {
        return new ValidationToTheWorker(steerWorker());
    }

    public ValidationQueue validationQueue() {
        if (validationQueue == null) {
            validationQueue = new ValidationQueue(verifyStage(), validations, transaction);
        }
        return validationQueue;
    }

    public void settleInShadow(ValidationId validation, ValidationOutcome outcome) {
        jdbc().sql("update validation set outcome = :outcome where id = :id").param("outcome", outcome.words()).param("id", validation.value()).update();
    }

    public void leaveInShadow(Validation validation) {
        jdbc().sql("update validation set role = 'shadow' where id = :id").param("id", validation.id().value()).update();
    }

    public TestHome queueingValidationsByHand() {
        validationsQueuedByHand = new ValidationsQueuedByHand(verifyStage(), validations, transaction);
        validationQueue = validationsQueuedByHand;
        return this;
    }

    public void verifyTheQueuedValidations() {
        validationsQueuedByHand.takeTheQueued().forEach(verifyStage()::verify);
    }

    public VerifyStage verifyStage() {
        return new VerifyStage(validations, pinnedWorktrees(), build, publishCheck(), finishedStages(), validationToTheWorker(), clock, transaction);
    }

    public PinnedWorktrees pinnedWorktrees() {
        if (pinnedWorktrees == null) {
            pinnedWorktrees = new PinnedWorktrees(validations, workerContext(), git, home, transaction);
        }
        return pinnedWorktrees;
    }

    public PublishStage publishStage() {
        return new PublishStage(validations, workerContext(), git, baseOnTheForge(), publishCheck(), forges(), deliveryRecords(), finishedStages(),
                pinnedWorktrees(), transaction);
    }

    public ChecksStage checksStage() {
        return new ChecksStage(validations, deliveries, tasks, workerContext(), forges(), followMerges(), git, projectOrigins(), finishedStages(), steerWorker(),
                targetMoves(), validationToTheWorker(), events, LONGEST_WAIT_FOR_CHECKS, clock, transaction);
    }

    public FinishedStages finishedStages() {
        return new FinishedStages(validations, events, clock);
    }

    public ReviewerStore reviewers() {
        return reviewers;
    }

    public ReviewerLaunches reviewerLaunches() {
        if (reviewerLaunches == null) {
            reviewerLaunches = new ReviewerLaunches(validations, reviewers, reviewQueue(), workerContext(), pinnedWorktrees(), endReview(),
                    machineProfile(), dispatchRulesFile(), workerTokens(), runtime, git, reviewScopes(), criteriaOfTheItem(), deliveryNotes(), home, workersRoot, machineBoot(), events, clock,
                    transaction);
        }
        return reviewerLaunches;
    }

    public void forgetThePrioritiesItRead() {
        taskPriorities = null;
    }

    private TaskPriorities taskPriorities() {
        if (taskPriorities == null) {
            taskPriorities = new TaskPriorities(tasks, registry, forges(), transaction);
        }
        return taskPriorities;
    }

    public ReviewQueue reviewQueue() {
        if (reviewQueue == null) {
            reviewQueue = new ReviewQueue(validations, reviewers, workers, taskPriorities(), clock, transaction);
        }
        return reviewQueue;
    }

    public SuperviseReviewers superviseReviewers() {
        return new SuperviseReviewers(reviewers, validations, endReview(), pinnedWorktrees(), runtime, machineBoot(), coreStart, machineProfile(), events, clock,
                transaction);
    }

    public ReportReview reportReview() {
        return new ReportReview(reviewers, validations, finishedStages(), pinnedWorktrees(), endReview(), runtime, validationToTheWorker(), json, clock,
                transaction);
    }

    public EndReview endReview() {
        return new EndReview(reviewers, validations, finishedStages(), pinnedWorktrees(), runtime, validationToTheWorker(), events, clock, transaction);
    }

    public PipelineReadings pipelineReadings() {
        return new PipelineReadings(validations, reviewers, transaction);
    }

    public ValidationStatusQuery validationStatus() {
        return new ValidationStatusQuery(tasks, validations, reviewers, reviewQueue(), transaction);
    }

    public FakeForge forge() {
        return forge;
    }

    public FakeForge forge(ForgeKind kind) {
        return kind == ForgeKind.GITLAB ? gitLabForge : forge;
    }

    public EventFollowers eventFollowers() {
        EmitFleetLedger fleetLedger = new EmitFleetLedger(machineProfile(), new FleetLedger(home, json), tasks, transaction);
        RefusedTicketUpdates refusals = new RefusedTicketUpdates(events, ruleFirings, clock, transaction);
        BookWorkedTime worklogs = new BookWorkedTime(tasks, registry, trackers(), workedTimes(), events, new WorkBookingCutOver(jdbc), refusals, clock,
                transaction);
        FollowTickets tickets = new FollowTickets(tasks, registry, trackers(), worklogs, refusals, events, clock, transaction);
        ResearchFirstPilot pilot = new ResearchFirstPilot(unplannedShips, tasks, taskCosts, reviews, dispatches, raiseDecision(), events, clock,
                transaction);
        return new EventFollowers(fleetLedger, tickets, pilot, notifyTheCaptain(), events, eventCursors, transaction);
    }

    public TicketProposalStore ticketProposalStore() {
        return ticketProposals;
    }

    public UnplannedShipStore unplannedShips() {
        return unplannedShips;
    }

    public PipelineReviewStore reviews() {
        return reviews;
    }

    public DeliveryStore deliveries() {
        return deliveries;
    }

    public CloneRefreshStore cloneRefreshStore() {
        return cloneRefreshes;
    }

    public TaskCostStore taskCosts() {
        return taskCosts;
    }

    public WorkerInbox workerInbox() {
        return new WorkerInbox(inbox, workers, events, clock, transaction);
    }

    public SteerWorker steerWorker() {
        return new SteerWorker(tasks, workers, primaryTasks, decisions, inbox, new BaseMoveSteerStore(jdbc), events, new InboxNotice(runtime),
                handoverStages(), clock, transaction);
    }

    public WorkerHooks workerHooks() {
        return new WorkerHooks(workers, inbox, events, runtime, countRecoveryCost(), stopWorker(), machineProfile(), firedRules(), clock,
                transaction);
    }

    public ShowTheVisor showTheVisor() {
        return showTheVisorTelling(_ -> { });
    }

    public ShowTheVisor showTheVisorOnTheRealClock(VisorFile file) {
        return showTheVisor(new SystemClock(), file, _ -> { });
    }

    public ShowTheVisor showTheVisorTelling(ApplicationEventPublisher publisher) {
        return showTheVisor(clock, new VisorFile(home), publisher);
    }

    public ShowTheVisor showTheVisorWriting(VisorFile file) {
        return showTheVisor(clock, file, _ -> { });
    }

    private ShowTheVisor showTheVisor(Clock time, VisorFile file, ApplicationEventPublisher publisher) {
        return new ShowTheVisor(fleetSnapshot(), workers, workerList(), runsOfRecord(), new SpeakingOnTheVisor(speech, visorPictures()),
                new ExpressionsOnTheVisor(visorPictures(), time), file, transaction, publisher);
    }

    public ShowTheMessageRead showTheMessageReadOn(ShowTheVisor visor) {
        return new ShowTheMessageRead(visor, new AnswerToTheMood(), visorPictures(), runtime, clock);
    }

    private VisorPictures visorPictures() {
        return new VisorPictures(home, machineProfile);
    }

    public TaskBranches taskBranches() {
        return new TaskBranches(dispatches, adoptions);
    }

    public GuardToolCall guardToolCall() {
        return new GuardToolCall(home, workersRoot, workerContext(), validations, registry, dispatches, machineProfile(), captainsWord(), primaryProjectChanges(),
                runtime, events, firedRules(), clock, transaction);
    }

    public PrimaryProjectChanges primaryProjectChanges() {
        return new PrimaryProjectChanges(home, workersRoot, registry, tasks, primaryTasks, captainsWord(), transaction);
    }

    public TakeTaskItself takeTaskItself() {
        return new TakeTaskItself(workersRoot, tasks, dispatches, primaryTasks, registry, machineProfile(), dispatchRulesFile(), taskBranches(), workerPlaces(),
                cloneRefreshes(), isolatedCopies(), captainsWord(), taskStages(), clock, transaction);
    }

    public FinishTaskItself finishTaskItself() {
        return new FinishTaskItself(tasks, primaryTasks, doneClaims(), taskStages(), deliveryRecords(), askAboutCriteriaNotMet(), deliverAcceptedWork(), clock, transaction);
    }

    public NoticeOverdueSteers noticeOverdueSteers() {
        return new NoticeOverdueSteers(inbox, events, clock, transaction);
    }

    public NoticeMissedLaunches noticeMissedLaunches() {
        return new NoticeMissedLaunches(workers, runtime, events, clock, transaction);
    }

    public MachineBoot machineBoot() {
        return new MachineBoot(bootIdFile(home.root()));
    }

    public ProcessTable processes() {
        return processes;
    }

    public WakeStore wakes() {
        return wakes;
    }

    public PrimarySessionStore primarySessionStore() {
        return primarySessions;
    }

    public NoticeStore notices() {
        return notices;
    }

    public OutageStore outages() {
        return outages;
    }

    public PrimarySessions primarySessions() {
        return new PrimarySessions(primarySessions, processes, transaction);
    }

    public PrimaryWaitQuery primaryWaits() {
        return new PrimaryWaitQuery(primarySessions(), wakeStreams(), tasks, transaction);
    }

    public CatchSpark catchSpark() {
        return new CatchSpark(sparks, tasks, events, registry, clock, transaction);
    }

    public SortSpark sortSpark() {
        return new SortSpark(sparks, clock, transaction);
    }

    public PrimaryHooks primaryHooks() {
        return new PrimaryHooks(primarySessions, primarySessions(), captainMessages, disownedMessages, messagesAwaitingTheirSource(), changePresence(), tasks, processes, wakeStreams(), wakes,
                runtime, firedRules(), undeliveredAnswers(), overtakenDecisions(), recordTheCaptainsLook(), clock, transaction);
    }

    public MessagesAwaitingTheirSource messagesAwaitingTheirSource() {
        return new MessagesAwaitingTheirSource(captainMessages, primarySessions, primarySessions(), followThePresence(), runtime, transaction);
    }

    public ObservedReplyHearings replyHearings() {
        return replyHearings;
    }

    public SpeakFinishedReplies speakFinishedReplies(Speech speech) {
        return new SpeakFinishedReplies(speech, new PersonalConfiguration(home), presenceQuery(), replyHearings, clock);
    }

    public ChangeSpeech changeSpeech(Speech speech) {
        return new ChangeSpeech(new PersonalConfiguration(home), speech, replyHearings);
    }

    public CaptainsLookStore captainsLooks() {
        return new CaptainsLookStore(jdbc);
    }

    public RecordTheCaptainsLook recordTheCaptainsLook() {
        return new RecordTheCaptainsLook(captainsLooks(), clock, transaction);
    }

    public CaptainsDeltaQuery captainsDelta() {
        return new CaptainsDeltaQuery(captainsLooks(), events, tasks, transaction);
    }

    public UndeliveredAnswersQuery undeliveredAnswers() {
        return new UndeliveredAnswersQuery(workers, decisions, inbox, events, transaction);
    }

    public WorkerListQuery workerList() {
        return new WorkerListQuery(workers, runtime, machineBoot(), machineProfile(), clock, transaction);
    }

    public FleetViewQuery fleetView() {
        return new FleetViewQuery(workerList(), tasks, new MirrorWorker(tasks, workers, runtime, transaction), statusLineReadings, primaryWaits(), clock,
                transaction);
    }

    public DrawStatusLine drawStatusLine() {
        return new DrawStatusLine(statusLineReadings, new BranchesOnTheStatusLine(git, workersCopies, workersRoot), primaryWaits());
    }

    public SessionStartDigestQuery sessionStartDigest() {
        return new SessionStartDigestQuery(new CheckTheSessionAnchor(home, checkout()), primarySessions(), primarySessions, fleetSnapshot(), stepsAfterLanding(), workerList(), outages,
                wakes, presenceQuery(), memory(), new HomeSetup(home), personalityQuery(), exchangeQuery(), clock, transaction);
    }

    public ExchangeStore exchangeStore() {
        return new ExchangeStore(jdbc);
    }

    public ExchangeClone exchangeClone() {
        return new ExchangeClone(programs);
    }

    public synchronized CheckTheExchange checkTheExchange() {
        if (exchangeCheck == null) {
            exchangeCheck = new CheckTheExchange(machineProfile, exchangeClone(), exchangeStore(), events, wakes, primarySessions(), clock, transaction);
        }
        return exchangeCheck;
    }

    public ExchangeQuery exchangeQuery() {
        return new ExchangeQuery(machineProfile, checkTheExchange(), exchangeClone(), exchangeStore(), transaction);
    }

    public ConfirmExchangeMessage confirmExchangeMessage() {
        return new ConfirmExchangeMessage(machineProfile, checkTheExchange(), exchangeClone(), exchangeStore(), events, wakes, clock, transaction);
    }

    public PersonalityQuery personalityQuery() {
        return new PersonalityQuery(new PersonalConfiguration(home), presenceQuery(), clock);
    }

    public ChangePersonality changePersonality() {
        return new ChangePersonality(new PersonalConfiguration(home), personalityQuery());
    }

    public ExampleQuery exampleQuery() {
        return new ExampleQuery(new PersonalConfiguration(home), captainMessages);
    }

    public KeepExamples keepExamples() {
        return new KeepExamples(new PersonalConfiguration(home), clock);
    }

    public WaitForWakes waitForWakes() {
        return new WaitForWakes(wakes, wakeStreams(), primarySessions(), decisions, tasks, outages, presence, new PersonalConfiguration(home), clock, transaction);
    }

    public void listenForWakesIn(UUID session) {
        if (wakeStreams().liveOf(session).isEmpty()) {
            waitForWakes().heard(session, new StreamPoll(UUID.randomUUID(), processes.ownId(), true, List.of(), false));
        }
    }

    public WakeStreams wakeStreams() {
        return new WakeStreams(new WakeStreamStore(jdbc), wakes, processes, clock);
    }

    public CountRecoveryCost countRecoveryCost() {
        return new CountRecoveryCost(recoveryCosts, events, runtime, clock, transaction);
    }

    public OutageHoldList outageHoldList() {
        return new OutageHoldList(outages, tasks, notices, events, workerList(), leaveTheOutageList(), clock, transaction);
    }

    public OutageListQuery outageList() {
        return new OutageListQuery(outages, tasks, workers, dispatches, inbox, recoveryCosts,
                currentRoutes(), new PushedWorkCheck(registry, git, workersCopies, workersRoot, clock), workersRoot, transaction);
    }

    public NoticeFullContexts noticeFullContexts() {
        return new NoticeFullContexts(workerList(), workers, runtime, events, clock, transaction);
    }

    public synchronized NoticeHeavyRunsAtOnce noticeHeavyRunsAtOnce() {
        if (heavyRunsAtOnce == null) {
            heavyRunsAtOnce = new NoticeHeavyRunsAtOnce(workers, processes, events, clock, transaction);
        }
        return heavyRunsAtOnce;
    }

    public NoticeMissedStops noticeMissedStops() {
        return new NoticeMissedStops(workerList(), workers, runtime, steerWorker(), events, clock, transaction);
    }

    public RaiseWorkersAtAStandstill raiseWorkersAtAStandstill() {
        return new RaiseWorkersAtAStandstill(workerList(), events, machineProfile(), clock, transaction);
    }

    public RemindOfUnansweredQuestions remindOfUnansweredQuestions() {
        return new RemindOfUnansweredQuestions(workers, inbox, presence, events, machineProfile(), clock, transaction);
    }

    public OpenWorkerQuestionsQuery openWorkerQuestions() {
        return new OpenWorkerQuestionsQuery(workers, clock, transaction);
    }

    public JudgeWorkers judgeWorkers() {
        return new JudgeWorkers(workerList(), inbox, runsOfRecord(), notices, events, outageHoldList(), countRecoveryCost(), machineProfile(), clock,
                transaction);
    }

    public RecoverFromOutage recoverFromOutage() {
        return new RecoverFromOutage(leaveTheOutageList(), tasks, dispatches, primarySessions(), workerList(),
                currentRoutes(), launchWorker(), events, clock, transaction);
    }

    public RelaunchWorker relaunchWorker() {
        return new RelaunchWorker(tasks, workers, boards, workerList(), launchWorker(), transaction);
    }

    public StopWorker stopWorker() {
        return new StopWorker(workersRoot, tasks, workers, runtime, processes, events, clock, transaction);
    }

    public ResumeAfterUsageLimits resumeAfterUsageLimits() {
        return new ResumeAfterUsageLimits(workerList(), runtime, notices, events, clock, transaction);
    }

    public CurrentRoutes currentRoutes() {
        return new CurrentRoutes(dispatchRulesFile(), machineProfile(), taskPriorities(), captainsWord());
    }

    public NoticeUrgentWorkOnASmallerModel noticeUrgentWorkOnASmallerModel() {
        return new NoticeUrgentWorkOnASmallerModel(workerList(), currentRoutes(), taskPriorities(), dispatches, notices, events, clock, transaction);
    }

    public NoticeDueHolds noticeDueHolds() {
        return new NoticeDueHolds(tasks, notices, events, clock, transaction);
    }

    public CheckMechanicalChange checkMechanicalChange() {
        return new CheckMechanicalChange(workers, dispatches, workerContext(), git, workersCopies, build, runtime, launchWorker(), deliverAcceptedWork(),
                doneClaims(), events, handoverStages(), ruleFirings, clock, transaction);
    }

    public BoardStore boards() {
        return boards;
    }

    public FakeBoardHost boardHost() {
        return boardHost;
    }

    public synchronized BoardListeners boardListeners() {
        if (boardListeners == null) {
            boardListeners = new BoardListeners(boards, boardHost, receiveBoardFeedback(), settleBoardAnswers(), transaction);
        }
        return boardListeners;
    }

    public ArmBoard armBoard() {
        return new ArmBoard(workersRoot, tasks, decisions, boards, events, raiseDecision(), boardListeners(), boardDecisionNames(), clock, transaction);
    }

    public PostBoardRound postBoardRound() {
        return new PostBoardRound(boards, decisions, workerPlaces(), boardListeners(), boardDecisionNames(), events, clock, transaction);
    }

    public BoardDecisionNames boardDecisionNames() {
        return new BoardDecisionNames(workersRoot, decisions);
    }

    public BoardRoundsQuery boardRounds() {
        return new BoardRoundsQuery(tasks, events, inbox, boards, transaction);
    }

    public ReceiveBoardFeedback receiveBoardFeedback() {
        return new ReceiveBoardFeedback(boards, decisions, inbox, workerPlaces(), events, new InboxNotice(runtime), settleBoardAnswers(), boardHost, clock,
                transaction);
    }

    public SettleBoardAnswers settleBoardAnswers() {
        return new SettleBoardAnswers(boards, decisions, events, ruleFirings, inbox, workers, new InboxNotice(runtime), answerDecision(), clock, transaction);
    }

    public ConsoleAccess consoleAccess() {
        return new ConsoleAccess(new ConsoleAccessStore(jdbc), clock, transaction);
    }

    public ConsoleHandOffs consoleHandOffs() {
        return consoleHandOffs;
    }

    public OpenTheSitrepAtSessionStart openTheSitrepAtSessionStart(CaptainsBrowser browser) {
        return new OpenTheSitrepAtSessionStart(machineProfile(), new OpenConsole(consoleAccess(), consoleHandOffs(), browser), primarySessions, clock, transaction);
    }

    public OpenTheConsoleOnRequest openTheConsoleOnRequest(CaptainsBrowser browser) {
        return new OpenTheConsoleOnRequest(new OpenConsole(consoleAccess(), consoleHandOffs(), browser), primarySessions, transaction);
    }

    public AskForARecheck askForARecheck() {
        return new AskForARecheck(tasks, decisions, events, clock, transaction);
    }

    public CheckedForTheCaptainQuery checkedForTheCaptain() {
        return new CheckedForTheCaptainQuery(tasks, stepsAfterLanding(), transaction);
    }

    public CheckSteps checkSteps() {
        return new CheckSteps(stepsAfterLanding(), events, clock, transaction);
    }

    public AnswerAnAsk answerAnAsk() {
        return new AnswerAnAsk(stepsAfterLanding(), events, clock, transaction);
    }

    public TickACall tickACall() {
        return new TickACall(stepsAfterLanding());
    }

    public DeliveryNotesQuery deliveryNotes() {
        return new DeliveryNotesQuery(workersRoot);
    }

    public TestHome requiringDeliveryNotes() {
        requiringDeliveryNotes = true;
        return this;
    }

    private DeliveryNotesQuery notesOfTheDone() {
        return requiringDeliveryNotes ? deliveryNotes() : new NothingUnlessStatedNotes(workersRoot);
    }

    public List<String> eventTypesOf(TaskId task) {
        return jdbc.sql("select type from event where task_id = :task order by sequence").param("task", task.value()).query(String.class).list();
    }
}
