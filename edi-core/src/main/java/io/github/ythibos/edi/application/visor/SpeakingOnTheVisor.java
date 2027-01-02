package io.github.ythibos.edi.application.visor;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.home.VisorPictures;
import io.github.ythibos.edi.application.port.Speech;
import io.github.ythibos.edi.domain.speech.SpeechCondition;
import io.github.ythibos.edi.domain.visor.Visor;

@Component
public class SpeakingOnTheVisor {

    private static final Logger LOG = LoggerFactory.getLogger(SpeakingOnTheVisor.class);

    private final Speech speech;
    private final VisorPictures pictures;

    public SpeakingOnTheVisor(Speech speech, VisorPictures pictures) {
        this.speech = speech;
        this.pictures = pictures;
    }

    Visor over(Visor stateOfTheFleet) {
        return isSpeaking() && hasAPicture() ? Visor.SPEAKING : stateOfTheFleet;
    }

    private boolean isSpeaking() {
        return speech.lastKnownState().condition() == SpeechCondition.SPEAKING;
    }

    private boolean hasAPicture() {
        try {
            return pictures.showSpeaking();
        } catch (RuntimeException unreadable) {
            LOG.warn("The visor shows no speaking, because its settings cannot be followed: {}", unreadable.getMessage());
            return false;
        }
    }
}
