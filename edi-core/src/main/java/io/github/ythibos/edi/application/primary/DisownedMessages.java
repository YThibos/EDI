package io.github.ythibos.edi.application.primary;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.CaptainMessageStore;
import io.github.ythibos.edi.adapter.store.CaptainWordStore;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.port.WorkerRuntime;
import io.github.ythibos.edi.domain.authority.NotTypedMessage;

@Service
public class DisownedMessages {

    private static final Logger LOG = LoggerFactory.getLogger(DisownedMessages.class);

    private final CaptainMessageStore messages;
    private final CaptainWordStore words;
    private final WorkerRuntime runtime;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public DisownedMessages(CaptainMessageStore messages, CaptainWordStore words, WorkerRuntime runtime, Clock clock, TransactionTemplate transaction) {
        this.messages = messages;
        this.words = words;
        this.runtime = runtime;
        this.clock = clock;
        this.transaction = transaction;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void timerMessagesRecordedAsTypedInEverySession() {
        sessionsToCheck().forEach(this::attemptedInItsOwnTranscript);
    }

    public void timerMessagesRecordedAsTypedIn(UUID session, String transcript) {
        if (transcript != null && transaction.execute(_ -> messages.holdsTypedMessagesNotYetChecked(session))) {
            runtime.scheduledPromptsIn(transcript).ifPresentOrElse(scheduled -> takenBack(session, scheduled), () -> leftUnchecked(session, "could not be read"));
        }
    }

    public List<NotTypedMessage> toTell() {
        return transaction.execute(_ -> toldAt(clock.now()));
    }

    private List<UUID> sessionsToCheck() {
        try {
            return transaction.execute(_ -> messages.sessionsHoldingTypedMessagesNotYetChecked());
        } catch (RuntimeException failure) {
            LOG.warn("The sessions whose messages a timer may have submitted could not be listed: {}", failure.getMessage());
            return List.of();
        }
    }

    private void attemptedInItsOwnTranscript(UUID session) {
        try {
            Optional<String> transcript = runtime.transcriptOnTheDefaultLoginOf(session);
            transcript.ifPresentOrElse(path -> timerMessagesRecordedAsTypedIn(session, path), () -> neverToBeChecked(session));
        } catch (RuntimeException failure) {
            LOG.warn("The messages of session {} were not checked against its transcript: {}", session, failure.getMessage());
        }
    }

    private void neverToBeChecked(UUID session) {
        transaction.executeWithoutResult(_ -> messages.markedChecked(session));
        leftUnchecked(session, "was not found");
    }

    private void leftUnchecked(UUID session, String why) {
        LOG.warn("The messages of session {} were not checked against its transcript, which {}.", session, why);
    }

    private void takenBack(UUID session, List<String> scheduled) {
        transaction.executeWithoutResult(_ -> disowned(session, scheduled, clock.now()));
    }

    private void disowned(UUID session, List<String> scheduled, Instant at) {
        List<NotTypedMessage> disowned = messages.disownedAsScheduled(session, scheduled);
        words.voidWordsCited(session, disowned, at);
    }

    private List<NotTypedMessage> toldAt(Instant at) {
        List<NotTypedMessage> waiting = messages.notYetTold();
        messages.told(waiting, at);
        return waiting;
    }
}
