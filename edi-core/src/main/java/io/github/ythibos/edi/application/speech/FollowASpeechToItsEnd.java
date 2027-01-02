package io.github.ythibos.edi.application.speech;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.speech.SpeechChanged;
import io.github.ythibos.edi.application.port.Speech;
import io.github.ythibos.edi.domain.speech.SpeechCondition;

@Component
public class FollowASpeechToItsEnd implements AutoCloseable {

    private static final Duration BETWEEN_TWO_LOOKS = Duration.ofMillis(250);

    private final Speech speech;
    private final ScheduledExecutorService looks = Executors.newSingleThreadScheduledExecutor(Thread.ofVirtual().name("speech-follower").factory());
    private Future<?> nextLook = CompletableFuture.completedFuture(null);

    public FollowASpeechToItsEnd(Speech speech) {
        this.speech = speech;
    }

    @EventListener
    public void speechChanged(SpeechChanged changed) {
        if (changed.condition() == SpeechCondition.SPEAKING) {
            lookAgainSoon();
        }
    }

    @Override
    public synchronized void close() {
        looks.shutdownNow();
    }

    private synchronized void lookAgainSoon() {
        nextLook.cancel(false);
        if (!looks.isShutdown()) {
            nextLook = looks.schedule(this::look, BETWEEN_TWO_LOOKS.toMillis(), TimeUnit.MILLISECONDS);
        }
    }

    private void look() {
        if (speech.state().condition() == SpeechCondition.SPEAKING) {
            lookAgainSoon();
        }
    }
}
