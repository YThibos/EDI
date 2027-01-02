package io.github.ythibos.edi.application.primary;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.process.ProcessTable;
import io.github.ythibos.edi.adapter.store.CaptainMessageStore;
import io.github.ythibos.edi.adapter.store.PrimarySessionStore;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.adapter.store.WakeStore;
import io.github.ythibos.edi.application.decision.OvertakenDecisions;
import io.github.ythibos.edi.application.decision.UndeliveredAnswersQuery;
import io.github.ythibos.edi.application.look.RecordTheCaptainsLook;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.port.WorkerRuntime;
import io.github.ythibos.edi.application.presence.ChangePresence;
import io.github.ythibos.edi.application.rule.FiredRules;
import io.github.ythibos.edi.application.wake.WakeStreams;
import io.github.ythibos.edi.application.worker.HookAnswer;
import io.github.ythibos.edi.domain.authority.AnsweredQuestion;
import io.github.ythibos.edi.domain.authority.NotTypedReason;
import io.github.ythibos.edi.domain.authority.TypedMessage;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.primary.PrimarySession;
import io.github.ythibos.edi.domain.primary.Prompt;
import io.github.ythibos.edi.domain.primary.PromptId;
import io.github.ythibos.edi.domain.primary.SessionProcess;
import io.github.ythibos.edi.domain.primary.SessionSource;
import io.github.ythibos.edi.domain.primary.SessionStart;
import io.github.ythibos.edi.domain.primary.Standing;
import io.github.ythibos.edi.domain.primary.TurnCircumstances;
import io.github.ythibos.edi.domain.primary.TurnEnd;
import io.github.ythibos.edi.domain.primary.TurnKind;
import io.github.ythibos.edi.domain.primary.TurnStop;
import io.github.ythibos.edi.domain.reply.NumberedAsks;
import io.github.ythibos.edi.domain.reply.Reply;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.rule.RuleFired;
import io.github.ythibos.edi.domain.rule.RuleOutcome;
import io.github.ythibos.edi.domain.rule.RuleReason;
import io.github.ythibos.edi.domain.task.TaskState;
import io.github.ythibos.edi.domain.wake.WakeKind;
import io.github.ythibos.edi.domain.worker.LimitStop;

@Service
public class PrimaryHooks {

    private final PrimarySessionStore sessions;
    private final PrimarySessions roles;
    private final CaptainMessageStore captainMessages;
    private final DisownedMessages disowned;
    private final MessagesAwaitingTheirSource awaiting;
    private final ChangePresence presence;
    private final TaskStore tasks;
    private final ProcessTable processes;
    private final WakeStreams streams;
    private final WakeStore wakes;
    private final WorkerRuntime runtime;
    private final FiredRules firedRules;
    private final UndeliveredAnswersQuery undeliveredAnswers;
    private final OvertakenDecisions overtaken;
    private final RecordTheCaptainsLook captainsLook;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public PrimaryHooks(PrimarySessionStore sessions, PrimarySessions roles, CaptainMessageStore captainMessages, DisownedMessages disowned, MessagesAwaitingTheirSource awaiting,
            ChangePresence presence, TaskStore tasks,
            ProcessTable processes, WakeStreams streams, WakeStore wakes, WorkerRuntime runtime, FiredRules firedRules,
            UndeliveredAnswersQuery undeliveredAnswers, OvertakenDecisions overtaken, RecordTheCaptainsLook captainsLook, Clock clock,
            TransactionTemplate transaction) {
        this.sessions = sessions;
        this.roles = roles;
        this.captainMessages = captainMessages;
        this.disowned = disowned;
        this.awaiting = awaiting;
        this.presence = presence;
        this.tasks = tasks;
        this.processes = processes;
        this.streams = streams;
        this.wakes = wakes;
        this.runtime = runtime;
        this.firedRules = firedRules;
        this.undeliveredAnswers = undeliveredAnswers;
        this.overtaken = overtaken;
        this.captainsLook = captainsLook;
        this.clock = clock;
        this.transaction = transaction;
    }

    public SessionStart sessionStarted(UUID id, Long claudePid, SessionSource source) {
        SessionStart start = registeredStart(id, claudePid, source);
        remindOfOpenDecisionsNamedByAnswers(start);
        return start;
    }

    public Prompt promptSubmitted(UUID id, Long claudePid, PromptId promptId, String text, String transcript) {
        awaiting.settledIn(id, transcript);
        disowned.timerMessagesRecordedAsTypedIn(id, transcript);
        Prompt prompt = new Prompt(text, runtime.sourceRecordedOf(transcript, promptId, text));
        transaction.executeWithoutResult(_ -> {
            Instant now = clock.now();
            PrimarySession known = registered(id, now);
            PrimarySession session = known.runningIn(processAfter(prompt, known, identified(claudePid))).promptSubmitted(turnKindOf(prompt), promptId, now);
            sessions.save(session);
            recorded(session, prompt, promptId, now);
        });
        return prompt;
    }

    public List<TypedMessage> messagesSettled(UUID id, String transcript) {
        awaiting.settledIn(id, transcript);
        return notesClaimedIn(id);
    }

    public void messagesSettledLeavingTheirNotesOwed(UUID id, String transcript) {
        awaiting.settledIn(id, transcript);
    }

    public List<TypedMessage> notesClaimedIn(UUID id) {
        return awaiting.notesClaimedIn(id);
    }

    public HookAnswer dialogAnswered(UUID id, PromptId promptId, List<AnsweredQuestion> answers) {
        transaction.executeWithoutResult(_ -> {
            Instant now = clock.now();
            PrimarySession session = registered(id, now);
            sessions.save(answers.isEmpty() ? session : session.dialogAnswered(promptId, now));
            answers.forEach(answer -> captainMessages.recordDialogAnswer(id, answer, now));
        });
        return HookAnswer.PROCEED;
    }

    public TurnStop stopping(UUID id, PromptId promptId, Reply reply) {
        TurnStop stop = transaction.execute(_ -> sessions.get(id).map(session -> answeredStop(session.movedToTheTurnOf(promptId, clock.now()), reply))
                .orElseGet(() -> TurnStop.ofAnUnknownSession(reply)));
        TurnEnd end = stop.end();
        if (end.holdsTheStop()) {
            firedRules.record(new RuleFired(ruleHolding(end), RuleOutcome.REFUSED, Actor.PRIMARY, null, id, RuleReason.of(end.instruction())));
        }
        return stop;
    }

    public HookAnswer stopFailed(UUID id, String transcript) {
        Optional<PrimarySession> stopped = transaction.execute(_ -> sessions.get(id));
        stopped.flatMap(session -> runtime.usageLimitStopIn(transcript, session.startedAt()))
                .map(LimitStop::limit)
                .ifPresent(limit -> transaction.executeWithoutResult(_ -> sessions.get(id)
                        .ifPresent(session -> sessions.save(session.stoppedOn(limit, clock.now())))));
        return HookAnswer.PROCEED;
    }

    public HookAnswer notified(UUID id, String kind) {
        transaction.executeWithoutResult(_ -> sessions.get(id).ifPresent(session -> sessions.save(session.notified(kind, clock.now()))));
        return HookAnswer.PROCEED;
    }

    public HookAnswer sessionEnded(UUID id, Long claudePid) {
        transaction.executeWithoutResult(_ -> sessions.get(id).filter(session -> !outlivesTheEndOf(claudePid, session)).ifPresent(this::ended));
        return HookAnswer.PROCEED;
    }

    public void sitrepShown(UUID id) {
        transaction.executeWithoutResult(_ -> sessions.get(id).filter(PrimarySession::isInATurnTheCaptainTyped)
                .ifPresent(_ -> captainsLook.ofTheSitrepShownInATypedTurn()));
    }

    private SessionStart registeredStart(UUID id, Long claudePid, SessionSource source) {
        SessionProcess process = identified(claudePid).orElse(null);
        return transaction.execute(_ -> {
            Instant now = clock.now();
            Optional<PrimarySession> known = sessions.get(id);
            PrimarySession session = known.map(earlier -> earlier.restarted(process)).orElseGet(() -> PrimarySession.started(id, process, now));
            sessions.save(session);
            if (roles.role().isVacant()) {
                claim(session, now);
            }
            return new SessionStart(source.isALaunch(), known.isEmpty(), roles.role().standingOf(id));
        });
    }

    private Optional<SessionProcess> identified(Long claudePid) {
        return Optional.ofNullable(claudePid).flatMap(processes::identify);
    }

    private void remindOfOpenDecisionsNamedByAnswers(SessionStart start) {
        if (start.standing() == Standing.PRIMARY) {
            overtaken.flagEveryOneStillWaiting();
        }
    }

    private void claim(PrimarySession claimant, Instant now) {
        sessions.save(claimant.claimed(roles.role().claimMomentAt(now)));
    }

    private PrimarySession registered(UUID id, Instant now) {
        return sessions.get(id).orElseGet(() -> PrimarySession.started(id, null, now));
    }

    private SessionProcess processAfter(Prompt prompt, PrimarySession session, Optional<SessionProcess> submitting) {
        Optional<SessionProcess> recorded = Optional.ofNullable(session.process()).filter(processes::isRunning);
        return (prompt.mayBeTheCaptains() ? submitting.or(() -> recorded) : recorded.or(() -> submitting)).orElse(null);
    }

    private TurnKind turnKindOf(Prompt prompt) {
        return wakes.kindsOf(prompt.wakesNamed()).stream().map(WakeKind::turnKind).reduce(prompt.turnKind(), TurnKind::orTheMorePressing);
    }

    private void recorded(PrimarySession session, Prompt prompt, PromptId promptId, Instant at) {
        if (prompt.text().isBlank()) {
            return;
        }
        switch (prompt.origin()) {
            case CAPTAIN -> captainTyped(session, prompt, at);
            case SCHEDULED_TASK -> notTyped(session, prompt, NotTypedReason.SCHEDULED_TASK, at);
            case UNKNOWN_SOURCE -> unplaced(session, prompt, promptId, at);
            default -> {
            }
        }
    }

    private void captainTyped(PrimarySession session, Prompt prompt, Instant at) {
        captainMessages.recordTyped(session.id(), prompt.text(), at);
        claim(session.openedAgainByTheMessageTypedAt(at), at);
        presence.captainTypedAt(at);
    }

    private void notTyped(PrimarySession session, Prompt prompt, NotTypedReason reason, Instant at) {
        captainMessages.recordNotTyped(session.id(), prompt.text(), reason, at);
    }

    private void unplaced(PrimarySession session, Prompt prompt, PromptId promptId, Instant at) {
        if (prompt.awaitsItsSource()) {
            captainMessages.recordAwaitingItsSource(session.id(), prompt.text(), at, promptId);
        } else {
            notTyped(session, prompt, NotTypedReason.UNKNOWN_SOURCE, at);
        }
    }

    private TurnStop answeredStop(PrimarySession session, Reply reply) {
        Standing standing = roles.role().standingOf(session.id());
        TurnEnd end = standing == Standing.PRIMARY ? endOf(session, reply) : TurnEnd.ENDS;
        sessions.save(end.holdsTheStop() ? session.stopHeld(end, reply, clock.now()) : session.turnEnded());
        return new TurnStop(end, standing, session.turnKind(), session.answerEndedBy(reply));
    }

    private TurnEnd endOf(PrimarySession session, Reply reply) {
        return TurnEnd.of(session.turn(), new TurnCircumstances(!tasks.inState(TaskState.IN_FLIGHT).isEmpty(), streams.liveOf(session.id()).isPresent(),
                session.wasAskedForAWaitSince(streams.lastStartedIn(session.id())), !undeliveredAnswers.waiting().isEmpty(), lacksItsHeadings(session, reply)));
    }

    private boolean lacksItsHeadings(PrimarySession session, Reply reply) {
        return session.isInATurnTheCaptainTyped() && !reply.holdsARenderedHeading()
                && captainMessages.sentIn(session.id()).lastTyped().filter(session::isInTheTurnThatTook).map(NumberedAsks::in).filter(NumberedAsks::needHeadings).isPresent();
    }

    private static Rule ruleHolding(TurnEnd end) {
        return switch (end) {
            case LAYS_OUT_THE_REPLY -> Rule.REPLY_WITHOUT_HEADINGS;
            case LISTENS_WHILE_IDLE -> Rule.ONE_WAKE_STREAM;
            case CARRIES_THE_ANSWERS, STARTS_THE_WAIT, ENDS -> Rule.TURN_END_WITH_WORK_PENDING;
        };
    }

    private boolean outlivesTheEndOf(Long claudePid, PrimarySession session) {
        return session.isRecordedInAnotherProcessThan(claudePid) && processes.isRunning(session.process());
    }

    private void ended(PrimarySession session) {
        Instant now = clock.now();
        sessions.save(session.ended(now));
        wakes.acknowledgeDeliveredTo(session.id(), now);
    }
}
