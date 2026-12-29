package io.github.ythibos.edi.speech;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.SynchronousQueue;
import java.util.function.Consumer;

import io.github.ythibos.edi.speech.playback.Playback;
import io.github.ythibos.edi.speech.playback.Player;

final class Recital {

    private static final double PAUSE_BETWEEN_SENTENCES = 0.28;

    private final List<String> sentences;
    private final Delivery delivery;
    private final SpeechEngine engine;
    private final Player player;
    private final Consumer<RecitalEnd> whenItEnds;
    private final SynchronousQueue<SpokenSentence> prepared = new SynchronousQueue<>();
    private final List<Thread> parts = new ArrayList<>();
    private Playback playback;
    private boolean heard;
    private RecitalEnd end;

    private Recital(List<String> sentences, Delivery delivery, SpeechEngine engine, Player player, Consumer<RecitalEnd> whenItEnds, RecitalEnd end) {
        this.sentences = List.copyOf(sentences);
        this.delivery = delivery;
        this.engine = engine;
        this.player = player;
        this.whenItEnds = whenItEnds;
        this.end = end;
    }

    static Recital silence() {
        return new Recital(List.of(), null, null, null, _ -> { }, RecitalEnd.STOPPED);
    }

    static Recital begun(List<String> sentences, Delivery delivery, SpeechEngine engine, Player player, Consumer<RecitalEnd> whenItEnds) {
        Recital recital = new Recital(sentences, delivery, engine, player, whenItEnds, null);
        recital.begin();
        return recital;
    }

    synchronized Optional<RecitalEnd> end() {
        return Optional.ofNullable(end);
    }

    synchronized boolean hasFinished() {
        return end == RecitalEnd.FINISHED;
    }

    void stop() {
        endWith(RecitalEnd.STOPPED);
    }

    void dropUnlessHeard(Duration limit) {
        RecitalEnd dropped = RecitalEnd.dropped(limit);
        if (droppedUnlessHeard(dropped)) {
            whenItEnds.accept(dropped);
        }
    }

    private synchronized void begin() {
        parts.add(Thread.ofVirtual().name("speech-preparation").start(this::prepare));
        parts.add(Thread.ofVirtual().name("speech-playback").start(this::play));
    }

    private void prepare() {
        try {
            for (String sentence : sentences) {
                Optional<SpokenSentence> spoken = spokenUnlessEnded(sentence);
                if (spoken.isEmpty()) {
                    return;
                }
                prepared.put(spoken.get());
            }
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException failure) {
            endWith(RecitalEnd.failed(failure));
        }
    }

    private Optional<SpokenSentence> spokenUnlessEnded(String sentence) {
        synchronized (engine) {
            return end().isPresent() ? Optional.empty() : Optional.of(engine.speak(sentence, delivery));
        }
    }

    private void play() {
        try {
            SpokenSentence first = prepared.take();
            Optional<Playback> heardPlayback = heardFrom(first.sampleRate());
            if (heardPlayback.isPresent()) {
                playToTheEnd(heardPlayback.get(), first);
            }
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException failure) {
            endWith(RecitalEnd.failed(failure));
        }
    }

    private synchronized Optional<Playback> heardFrom(int sampleRate) {
        if (end != null) {
            return Optional.empty();
        }
        heard = true;
        playback = player.start(sampleRate);
        return Optional.of(playback);
    }

    private void playToTheEnd(Playback heardPlayback, SpokenSentence first) throws InterruptedException {
        heardPlayback.play(first.samples());
        for (int next = 1; next < sentences.size(); next++) {
            SpokenSentence sentence = prepared.take();
            heardPlayback.play(afterAPause(sentence));
        }
        heardPlayback.finish();
        endWith(RecitalEnd.FINISHED);
    }

    private static double[] afterAPause(SpokenSentence sentence) {
        double[] samples = sentence.samples();
        int pause = (int) (PAUSE_BETWEEN_SENTENCES * sentence.sampleRate());
        double[] paused = new double[pause + samples.length];
        System.arraycopy(samples, 0, paused, pause, samples.length);
        return paused;
    }

    private void endWith(RecitalEnd ending) {
        if (recorded(ending)) {
            whenItEnds.accept(ending);
        }
    }

    private synchronized boolean recorded(RecitalEnd ending) {
        if (end != null) {
            return false;
        }
        end = ending;
        if (playback != null) {
            playback.stop();
        }
        parts.stream().filter(part -> part != Thread.currentThread()).forEach(Thread::interrupt);
        return true;
    }

    private synchronized boolean droppedUnlessHeard(RecitalEnd dropped) {
        return !heard && recorded(dropped);
    }
}
