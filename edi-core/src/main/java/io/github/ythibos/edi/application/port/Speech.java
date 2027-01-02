package io.github.ythibos.edi.application.port;

import io.github.ythibos.edi.domain.speech.Delivery;
import io.github.ythibos.edi.domain.speech.SpeechState;
import io.github.ythibos.edi.domain.speech.SpokenReply;

public interface Speech {

    void speak(SpokenReply reply, Delivery delivery);

    void stop();

    boolean isReading();

    SpeechState state();

    SpeechState lastKnownState();

    void switched();
}
