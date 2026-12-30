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
    private final ReplyHearings hearings;

    public ChangeSpeech(PersonalConfiguration personal, Speech speech, ReplyHearings hearings) {
        this.personal = personal;
        this.speech = speech;
        this.hearings = hearings;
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
        return hearings.inForce(personal.speech(), speech.state());
    }
}
