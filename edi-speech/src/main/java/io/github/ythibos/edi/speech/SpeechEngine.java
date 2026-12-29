package io.github.ythibos.edi.speech;

public interface SpeechEngine extends AutoCloseable {

    SpokenSentence speak(String sentence, Delivery delivery);

    @Override
    void close();
}
