package io.github.ythibos.edi.testing;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import io.github.ythibos.edi.application.port.Speech;
import io.github.ythibos.edi.domain.speech.Delivery;
import io.github.ythibos.edi.domain.speech.SpeechCondition;
import io.github.ythibos.edi.domain.speech.SpeechState;
import io.github.ythibos.edi.domain.speech.SpokenReply;

public final class RecordingSpeech implements Speech {

    public static final String STOPPED = "(stopped)";

    private final List<String> heard = new CopyOnWriteArrayList<>();
    private final List<Delivery> deliveries = new CopyOnWriteArrayList<>();
    private volatile SpeechState state;

    public RecordingSpeech(Instant at) {
        this.state = SpeechState.off(at);
    }

    @Override
    public void speak(SpokenReply reply, Delivery delivery) {
        heard.add(reply.words());
        deliveries.add(delivery);
    }

    @Override
    public void stop() {
        heard.add(STOPPED);
    }

    @Override
    public boolean isReading() {
        return state.condition() == SpeechCondition.SPEAKING;
    }

    @Override
    public SpeechState state() {
        return state;
    }

    @Override
    public SpeechState lastKnownState() {
        return state;
    }

    @Override
    public void switched() {
    }

    public void enters(SpeechCondition condition) {
        state = new SpeechState(condition, state.since(), "");
    }

    public List<String> heard() {
        return List.copyOf(heard);
    }

    public List<String> spoken() {
        return heard.stream().filter(words -> !STOPPED.equals(words)).toList();
    }

    public List<Delivery> deliveries() {
        return List.copyOf(deliveries);
    }
}
