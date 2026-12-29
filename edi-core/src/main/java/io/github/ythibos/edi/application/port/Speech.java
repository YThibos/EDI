package io.github.ythibos.edi.application.port;

import io.github.ythibos.edi.domain.speech.SpeechState;
import io.github.ythibos.edi.domain.speech.SpokenReply;

public interface Speech {

    void speak(SpokenReply reply);

    void stop();

    SpeechState state();

    SpeechState lastKnownState();

    void switched();
}
