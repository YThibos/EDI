package io.github.ythibos.edi.application.primary;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.home.ExpressionPictures;
import io.github.ythibos.edi.application.personality.AnswerToTheMood;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.port.WorkerRuntime;
import io.github.ythibos.edi.application.visor.ShowTheVisor;
import io.github.ythibos.edi.domain.primary.Prompt;
import io.github.ythibos.edi.domain.primary.PromptId;
import io.github.ythibos.edi.domain.primary.RecordedSource;

@Component
public class ShowTheMessageRead implements AutoCloseable {

    private static final Logger LOG = LoggerFactory.getLogger(ShowTheMessageRead.class);
    private static final List<Duration> WAITS_BEFORE_EACH_LOOK = List.of(Duration.ofMillis(100), Duration.ofMillis(200), Duration.ofMillis(400),
            Duration.ofMillis(800), Duration.ofMillis(1600));

    private final ShowTheVisor visor;
    private final AnswerToTheMood answer;
    private final ExpressionPictures pictures;
    private final WorkerRuntime runtime;
    private final Clock clock;
    private final ScheduledExecutorService looks = Executors.newSingleThreadScheduledExecutor(Thread.ofVirtual().name("message-on-the-visor").factory());

    public ShowTheMessageRead(ShowTheVisor visor, AnswerToTheMood answer, ExpressionPictures pictures, WorkerRuntime runtime, Clock clock) {
        this.visor = visor;
        this.answer = answer;
        this.pictures = pictures;
        this.runtime = runtime;
        this.clock = clock;
    }

    public void messageArrived(Prompt prompt, PromptId id, String transcript) {
        if (!pictures.showAny()) {
            return;
        }
        if (prompt.isTypedByTheCaptain()) {
            read(prompt.text());
        } else if (prompt.awaitsItsSource()) {
            lookLater(new ArrivedMessage(prompt.text(), id, transcript, clock.now()), WAITS_BEFORE_EACH_LOOK);
        }
    }

    @Override
    public void close() {
        looks.shutdownNow();
    }

    private void read(String message) {
        visor.messageRead(answer.to(message));
    }

    private void lookLater(ArrivedMessage message, List<Duration> waits) {
        if (!waits.isEmpty()) {
            looks.schedule(() -> look(message, waits.subList(1, waits.size())), waits.getFirst().toMillis(), TimeUnit.MILLISECONDS);
        }
    }

    private void look(ArrivedMessage message, List<Duration> waitsLeft) {
        try {
            RecordedSource source = runtime.sourceRecordedOfTheMessage(message.transcript(), message.id(), message.text(), message.at());
            if (source == RecordedSource.TYPED_BY_A_PERSON) {
                read(message.text());
            } else if (source == RecordedSource.NOT_YET_WRITTEN) {
                lookLater(message, waitsLeft);
            }
        } catch (RuntimeException failed) {
            LOG.warn("The visor shows no message read, because its source could not be looked up: {}", failed.getMessage());
        }
    }

    private record ArrivedMessage(String text, PromptId id, String transcript, Instant at) {
    }
}
