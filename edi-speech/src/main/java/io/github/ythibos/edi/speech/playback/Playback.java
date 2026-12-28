package io.github.ythibos.edi.speech.playback;

public interface Playback {

    void play(double[] samples);

    void finish();

    void stop();
}
