package io.github.ythibos.edi.application.speech;

import org.springframework.stereotype.Service;

import io.github.ythibos.edi.adapter.home.PersonalConfiguration;
import io.github.ythibos.edi.application.port.Speech;
import io.github.ythibos.edi.domain.speech.SpeechChange;
import io.github.ythibos.edi.domain.speech.SpeechSettings;

@Service
public class ChangeSpeech {

    private final PersonalConfiguration personal;
    private final Speech speech;

    public ChangeSpeech(PersonalConfiguration personal, Speech speech) {
        this.personal = personal;
        this.speech = speech;
    }

    public SpeechInForce change(SpeechChange change) {
        personal.changeSpeech(change);
        if (change.switches()) {
            speech.switched();
        }
        return inForce();
    }

    public SpeechSettings settings() {
        return personal.speech();
    }

    public SpeechInForce inForce() {
        return new SpeechInForce(personal.speech(), speech.state());
    }
}
