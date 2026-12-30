package io.github.ythibos.edi.application.primary;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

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

    public void timerMessagesRecordedAsTypedIn(UUID session, String transcript) {
        if (transcript != null && sessionsChecked.add(session)) {
            List<String> scheduled = runtime.scheduledPromptsIn(transcript);
            if (!scheduled.isEmpty()) {
                transaction.executeWithoutResult(_ -> disowned(session, scheduled, clock.now()));
            }
        }
    }

    public List<NotTypedMessage> toTell(UUID session) {
        return transaction.execute(_ -> toldIn(session, clock.now()));
    }

    private void disowned(UUID session, List<String> scheduled, Instant at) {
        List<NotTypedMessage> disowned = messages.disownedAsScheduled(session, scheduled);
        words.voidWordsCited(session, disowned, at);
    }

    private List<NotTypedMessage> toldIn(UUID session, Instant at) {
        List<NotTypedMessage> waiting = messages.notYetToldOf(session);
        messages.told(session, waiting, at);
        return waiting;
    }
}
