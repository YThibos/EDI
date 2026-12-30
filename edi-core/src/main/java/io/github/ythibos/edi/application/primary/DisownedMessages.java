package io.github.ythibos.edi.application.primary;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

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

    private final Set<UUID> sessionsChecked = ConcurrentHashMap.newKeySet();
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
        transaction.execute(_ -> messages.sessionsHoldingTypedMessagesWithoutAnEntryRead()).forEach(this::timerMessagesRecordedAsTypedInItsOwnTranscript);
    }

    public void timerMessagesRecordedAsTypedIn(UUID session, String transcript) {
        if (transcript != null && !sessionsChecked.contains(session)) {
            runtime.scheduledPromptsIn(transcript).ifPresent(scheduled -> takenBack(session, scheduled));
        }
    }

    public List<NotTypedMessage> toTell() {
        return transaction.execute(_ -> toldAt(clock.now()));
    }

    private void timerMessagesRecordedAsTypedInItsOwnTranscript(UUID session) {
        Optional<String> transcript = runtime.transcriptOnTheDefaultLoginOf(session);
        transcript.ifPresent(path -> timerMessagesRecordedAsTypedIn(session, path));
    }

    private void takenBack(UUID session, List<String> scheduled) {
        transaction.executeWithoutResult(_ -> disowned(session, scheduled, clock.now()));
        sessionsChecked.add(session);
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
