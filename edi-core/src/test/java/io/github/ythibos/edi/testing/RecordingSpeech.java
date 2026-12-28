package io.github.ythibos.edi.testing;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.ythibos.edi.application.port.Speech;
import io.github.ythibos.edi.domain.speech.SpeechState;
import io.github.ythibos.edi.domain.speech.SpokenReply;

public final class RecordingSpeech implements Speech {

    public static final String STOPPED = "(stopped)";

    private final List<String> heard = new CopyOnWriteArrayList<>();
    private final AtomicInteger rounds = new AtomicInteger();
    private final SpeechState state;

    public RecordingSpeech(Instant at) {
        this.state = SpeechState.off(at);
    }

    @Override
    public void speak(SpokenReply reply) {
        heard.add(reply.words());
    }

    @Override
    public void stop() {
        heard.add(STOPPED);
    }

    @Override
    public SpeechState state() {
        return state;
    }

    @Override
    public void keepToTheSwitch() {
        rounds.incrementAndGet();
    }

    public List<String> heard() {
        return List.copyOf(heard);
    }

    public int roundsAsked() {
        return rounds.get();
    }
}
