package io.github.ythibos.edi.application.primary;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.CaptainMessageStore;
import io.github.ythibos.edi.adapter.store.PrimarySessionStore;
import io.github.ythibos.edi.application.port.WorkerRuntime;
import io.github.ythibos.edi.application.presence.ChangePresence;
import io.github.ythibos.edi.domain.authority.NotTypedMessage;
import io.github.ythibos.edi.domain.authority.TypedMessage;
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

    public List<TypedMessage> settledIn(UUID session, String transcript) {
        return settled(session, transcript, false);
    }

    public List<TypedMessage> settledForGoodIn(UUID session, String transcript) {
        return settled(session, transcript, true);
    }

    public void settledInTheTranscriptOfTheDefaultLogin(UUID session) {
        if (holdsMessagesAwaitingTheirSource(session)) {
            try {
                runtime.transcriptOnTheDefaultLoginOf(session).ifPresentOrElse(transcript -> settledIn(session, transcript), () -> notFound(session));
            } catch (RuntimeException failure) {
                LOG.warn("The messages of session {} awaiting their source were not settled against its transcript: {}", session, failure.getMessage());
            }
        }
    }

    private List<TypedMessage> settled(UUID session, String transcript, boolean forGood) {
        if (transcript == null || !holdsMessagesAwaitingTheirSource(session)) {
            return List.of();
        }
        List<NotTypedMessage> awaiting = transaction.execute(_ -> messages.awaitingTheirSource(session));
        return awaiting.stream().map(message -> settled(message, runtime.sourceRecordedOfTheMessageSentAt(transcript, message.text(), message.sentAt()), forGood))
                .flatMap(Optional::stream).toList();
    }

    private Optional<TypedMessage> settled(NotTypedMessage message, RecordedSource source, boolean forGood) {
        return switch (source) {
            case TYPED_BY_A_PERSON -> Optional.of(transaction.execute(_ -> settledAsTyped(message)));
            case SCHEDULED_TASK -> settledAsNotTyped(message, messages::settledAsScheduled);
            case NOT_RECORDED, ANOTHER_SOURCE -> settledAsNotTyped(message, messages::settledAsUnplaced);
            case NOT_YET_WRITTEN -> forGood ? settledAsNotTyped(message, messages::settledAsUnplaced) : Optional.empty();
        };
    }

    private Optional<TypedMessage> settledAsNotTyped(NotTypedMessage message, Consumer<NotTypedMessage> settling) {
        transaction.executeWithoutResult(_ -> settling.accept(message));
        return Optional.empty();
    }

    private TypedMessage settledAsTyped(NotTypedMessage message) {
        TypedMessage typed = messages.settledAsTyped(message);
        sessions.get(message.session()).ifPresent(session -> sessions.save(typedAndClaimed(session, typed.sentAt())));
        presence.captainTypedAt(typed.sentAt());
        return typed;
    }

    private PrimarySession typedAndClaimed(PrimarySession session, Instant sentAt) {
        return session.typedAfterwards(sentAt).claimed(roles.role().claimMomentAt(sentAt));
    }

    private boolean holdsMessagesAwaitingTheirSource(UUID session) {
        return transaction.execute(_ -> messages.holdsMessagesAwaitingTheirSource(session));
    }

    private void notFound(UUID session) {
        LOG.info("The messages of session {} awaiting their source were not settled, because its transcript was not found on the default login.", session);
    }
}
