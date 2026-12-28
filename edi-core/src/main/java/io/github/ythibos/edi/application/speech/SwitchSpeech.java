package io.github.ythibos.edi.application.speech;

import org.springframework.stereotype.Service;

import io.github.ythibos.edi.adapter.home.PersonalConfiguration;
import io.github.ythibos.edi.application.port.Speech;

@Service
public class SwitchSpeech {

    private final PersonalConfiguration personal;
    private final Speech speech;

    public SwitchSpeech(PersonalConfiguration personal, Speech speech) {
        this.personal = personal;
        this.speech = speech;
    }

    public SpeechInForce switchTo(boolean on) {
        personal.switchSpeech(on);
        speech.keepToTheSwitch();
        return inForce();
    }

    public SpeechInForce inForce() {
        return new SpeechInForce(personal.speech(), speech.state());
    }
}
