package io.github.ythibos.edi.application.speech;

import org.springframework.stereotype.Service;

import io.github.ythibos.edi.adapter.home.PersonalConfiguration;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.port.Speech;
import io.github.ythibos.edi.application.presence.PresenceQuery;
import io.github.ythibos.edi.domain.primary.Prompt;
import io.github.ythibos.edi.domain.primary.TurnStop;
import io.github.ythibos.edi.domain.reply.Reply;
import io.github.ythibos.edi.domain.speech.Delivery;
import io.github.ythibos.edi.domain.speech.SpeechSettings;
import io.github.ythibos.edi.domain.speech.SpokenReply;

@Service
public class SpeakFinishedReplies {

    private final Speech speech;
    private final PersonalConfiguration personal;
    private final PresenceQuery presence;
    private final Clock clock;

    public SpeakFinishedReplies(Speech speech, PersonalConfiguration personal, PresenceQuery presence, Clock clock) {
        this.speech = speech;
        this.personal = personal;
        this.presence = presence;
        this.clock = clock;
    }

    public void turnStopped(TurnStop stop) {
        SpeechSettings settings = personal.speech();
        if (isHeardByTheCaptain(stop, settings)) {
            speakTheWordsOf(stop.answer(), settings.delivery());
        }
    }

    public void messageArrived(String text) {
        if (new Prompt(text).isTypedByTheCaptain()) {
            speech.stop();
        }
    }

    private boolean isHeardByTheCaptain(TurnStop stop, SpeechSettings settings) {
        return settings.speaksTheReplyOf(stop, presence.current(), clock.now());
    }

    private void speakTheWordsOf(Reply reply, Delivery delivery) {
        SpokenReply spoken = SpokenReply.of(reply, delivery.longest());
        if (!spoken.isSilent()) {
            speech.speak(spoken, delivery);
        }
    }
}
