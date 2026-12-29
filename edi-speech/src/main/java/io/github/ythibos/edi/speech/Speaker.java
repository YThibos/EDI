package io.github.ythibos.edi.speech;

import static java.util.concurrent.TimeUnit.NANOSECONDS;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.function.Consumer;

import io.github.ythibos.edi.speech.playback.Player;

final class Speaker implements AutoCloseable {

    private final SpeechEngine engine;
    private final Player player;
    private final Duration staleAfter;
    private final Consumer<RecitalEnd> whenATextEnds;
    private final ScheduledExecutorService deadlines = Executors.newSingleThreadScheduledExecutor(Thread.ofVirtual().factory());
    private Recital current = Recital.silence();
    private int finishedBefore;

    Speaker(SpeechEngine engine, Player player, Duration staleAfter, Consumer<RecitalEnd> whenATextEnds) {
        this.engine = engine;
        this.player = player;
        this.staleAfter = staleAfter;
        this.whenATextEnds = whenATextEnds;
    }

    synchronized SpeakerReport speak(String text, Delivery delivery) {
        current.stop();
        List<String> sentences = Sentences.in(text);
        replaceTheCurrentWith(sentences.isEmpty() ? Recital.silence() : Recital.begun(sentences, delivery, engine, player, whenATextEnds));
        dropUnlessHeardInTime(current);
        return report();
    }

    synchronized SpeakerReport stop() {
        current.stop();
        return report();
    }

    synchronized SpeakerReport report() {
        int spoken = finishedBefore + (current.hasFinished() ? 1 : 0);
        return current.end().map(end -> SpeakerReport.of(end, spoken)).orElseGet(() -> SpeakerReport.speaking(spoken));
    }

    @Override
    public void close() {
        stop();
        deadlines.shutdownNow();
        closeTheEngineAfterTheSentenceInPreparation();
    }

    private void replaceTheCurrentWith(Recital next) {
        if (current.hasFinished()) {
            finishedBefore++;
        }
        current = next;
    }

    private void dropUnlessHeardInTime(Recital recital) {
        deadlines.schedule(() -> recital.dropUnlessHeard(staleAfter), staleAfter.toNanos(), NANOSECONDS);
    }

    private void closeTheEngineAfterTheSentenceInPreparation() {
        synchronized (engine) {
            engine.close();
        }
    }
}
