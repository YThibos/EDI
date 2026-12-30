package io.github.ythibos.edi.application.speech;

import org.springframework.stereotype.Service;

import io.github.ythibos.edi.adapter.home.PersonalConfiguration;
import io.github.ythibos.edi.application.port.Speech;
import io.github.ythibos.edi.domain.reply.Reply;
import io.github.ythibos.edi.domain.speech.Delivery;
import io.github.ythibos.edi.domain.speech.SpeechChange;
import io.github.ythibos.edi.domain.speech.SpeechSettings;
import io.github.ythibos.edi.domain.speech.SpokenReply;

@Service
public class SpeakTheSample {

    public static final String SAMPLE = "Good evening. The build is green, two workers are running, and nothing waits on your decision.";

    private final PersonalConfiguration personal;
    private final Speech speech;
    private final ReplyHearings hearings;

    public SpeakTheSample(PersonalConfiguration personal, Speech speech, ReplyHearings hearings) {
        this.personal = personal;
        this.speech = speech;
        this.hearings = hearings;
    }

    public SpeechInForce speakIn(SpeechChange draft) {
        SpeechSettings kept = personal.speech();
        if (!kept.on()) {
            throw new IllegalArgumentException("Speech is off, so the sample cannot be heard; switch speech on first.");
        }
        Delivery delivery = draft.appliedTo(kept.delivery());
        speech.speak(SpokenReply.of(new Reply(SAMPLE), delivery.longest()), delivery);
        return hearings.inForce(kept, speech.state());
    }
}
