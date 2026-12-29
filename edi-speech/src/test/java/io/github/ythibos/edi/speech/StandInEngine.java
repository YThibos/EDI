package io.github.ythibos.edi.speech;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

import io.github.ythibos.edi.testing.Patience;

final class StandInEngine implements SpeechEngine {

    static final int SAMPLE_RATE = 24_000;

    private final BlockingQueue<String> asked = new LinkedBlockingQueue<>();
    private final BlockingQueue<Delivery> deliveries = new LinkedBlockingQueue<>();
    private final Semaphore sentencesAllowed;
    private volatile String failure;

    private StandInEngine(int sentencesAllowed) {
        this.sentencesAllowed = new Semaphore(sentencesAllowed);
    }

    static StandInEngine speakingAtOnce() {
        return new StandInEngine(Integer.MAX_VALUE);
    }

    static StandInEngine holdingEverySentence() {
        return new StandInEngine(0);
    }

    static StandInEngine failingWith(String words) {
        StandInEngine engine = speakingAtOnce();
        engine.failure = words;
        return engine;
    }

    void allowEverySentence() {
        sentencesAllowed.release(Integer.MAX_VALUE / 2);
    }

    String nextSentenceAsked() throws InterruptedException {
        return asked.poll(Patience.FOR_REAL_WORK.toMillis(), TimeUnit.MILLISECONDS);
    }

    Delivery nextDeliveryAsked() throws InterruptedException {
        return deliveries.poll(Patience.FOR_REAL_WORK.toMillis(), TimeUnit.MILLISECONDS);
    }

    boolean wasAskedAnotherSentence() {
        return !asked.isEmpty();
    }

    @Override
    public SpokenSentence speak(String sentence, Delivery delivery) {
        asked.add(sentence);
        deliveries.add(delivery);
        if (failure != null) {
            throw new SpeechFailure(failure);
        }
        sentencesAllowed.acquireUninterruptibly();
        return new SpokenSentence(new double[sentence.length()], SAMPLE_RATE);
    }

    @Override
    public void close() {
    }
}
