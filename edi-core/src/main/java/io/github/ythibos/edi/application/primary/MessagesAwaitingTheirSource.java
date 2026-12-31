package io.github.ythibos.edi.application.primary;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.CaptainMessageStore;
import io.github.ythibos.edi.adapter.store.PrimarySessionStore;
import io.github.ythibos.edi.application.port.WorkerRuntime;
import io.github.ythibos.edi.application.presence.ChangePresence;
import io.github.ythibos.edi.domain.authority.MessageAwaitingItsSource;
import io.github.ythibos.edi.domain.authority.NotTypedMessage;
import io.github.ythibos.edi.domain.authority.TypedMessage;
import io.github.ythibos.edi.domain.primary.PrimaryRole;
import io.github.ythibos.edi.domain.primary.PrimarySession;
import io.github.ythibos.edi.domain.primary.RecordedSource;

@Service
public class MessagesAwaitingTheirSource {

    private static final Logger LOG = LoggerFactory.getLogger(MessagesAwaitingTheirSource.class);

    private final CaptainMessageStore messages;
    private final PrimarySessionStore sessions;
    private final PrimarySessions roles;
    private final ChangePresence presence;
    private final WorkerRuntime runtime;
    private final TransactionTemplate transaction;

    public MessagesAwaitingTheirSource(CaptainMessageStore messages, PrimarySessionStore sessions, PrimarySessions roles, ChangePresence presence,
            WorkerRuntime runtime, TransactionTemplate transaction) {
        this.messages = messages;
        this.sessions = sessions;
        this.roles = roles;
        this.presence = presence;
        this.runtime = runtime;
        this.transaction = transaction;
    }

    public void settledIn(UUID session, String transcript) {
        if (transcript == null || !holdsMessagesAwaitingTheirSource(session)) {
            return;
        }
        try {
            transaction.execute(_ -> messages.awaitingTheirSource(session)).forEach(awaiting -> settled(awaiting.message(), sourceRecordedOf(awaiting, transcript)));
        } catch (RuntimeException failure) {
            unsettled(session, failure);
        }
    }

    public void settledInTheTranscriptOfTheDefaultLogin(UUID session) {
        if (holdsMessagesAwaitingTheirSource(session)) {
            try {
                runtime.transcriptOnTheDefaultLoginOf(session).ifPresentOrElse(transcript -> settledIn(session, transcript), () -> notFound(session));
            } catch (RuntimeException failure) {
                unsettled(session, failure);
            }
        }
    }

    public List<TypedMessage> notesClaimedIn(UUID session) {
        return transaction.execute(_ -> messages.notesClaimedIn(session));
    }

    private boolean holdsMessagesAwaitingTheirSource(UUID session) {
        return transaction.execute(_ -> messages.holdsMessagesAwaitingTheirSource(session));
    }

    private RecordedSource sourceRecordedOf(MessageAwaitingItsSource awaiting, String transcript) {
        NotTypedMessage message = awaiting.message();
        return runtime.sourceRecordedOfTheMessage(transcript, awaiting.prompt(), message.text(), message.sentAt());
    }

    private void settled(NotTypedMessage message, RecordedSource source) {
        switch (source) {
            case TYPED_BY_A_PERSON -> transaction.executeWithoutResult(_ -> settledAsTyped(message));
            case SCHEDULED_TASK -> transaction.executeWithoutResult(_ -> messages.settledAsScheduled(message));
            case NOT_RECORDED, ANOTHER_SOURCE -> transaction.executeWithoutResult(_ -> messages.settledAsUnplaced(message));
            case NOT_YET_WRITTEN -> {
            }
        }
    }

    private void settledAsTyped(NotTypedMessage message) {
        if (messages.settledAsTyped(message)) {
            sessions.get(message.session()).ifPresent(session -> sessions.save(typedAndClaimed(session, message.sentAt())));
            presence.captainTypedAt(message.sentAt());
        }
    }

    private PrimarySession typedAndClaimed(PrimarySession session, Instant sentAt) {
        PrimaryRole role = roles.role();
        PrimarySession typed = session.typedAfterwards(sentAt);
        return role.wasTakenFromAfter(session.id(), sentAt) ? typed : typed.claimed(role.claimMomentAt(sentAt));
    }

    private void unsettled(UUID session, RuntimeException failure) {
        LOG.warn("The messages of session {} awaiting their source were not settled against its transcript: {}", session, failure.getMessage());
    }

    private void notFound(UUID session) {
        LOG.info("The messages of session {} awaiting their source were not settled, because its transcript was not found on the default login.", session);
    }
}
