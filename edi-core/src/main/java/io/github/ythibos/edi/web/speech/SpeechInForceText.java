package io.github.ythibos.edi.web.speech;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.application.speech.SpeechInForce;
import io.github.ythibos.edi.domain.speech.SpeechCondition;
import io.github.ythibos.edi.domain.speech.SpeechSettings;
import io.github.ythibos.edi.domain.speech.SpeechState;
import io.github.ythibos.edi.domain.speech.SpokenTurns;
import io.github.ythibos.edi.web.text.Moments;
import io.github.ythibos.edi.web.text.TextPresenter;

@Component
class SpeechInForceText implements TextPresenter<SpeechInForce> {

    private final Moments moments;

    SpeechInForceText(Moments moments) {
        this.moments = moments;
    }

    @Override
    public Class<SpeechInForce> presents() {
        return SpeechInForce.class;
    }

    @Override
    public String text(SpeechInForce speech) {
        return "Speech: " + switchOf(speech.settings()) + stateOf(speech.state()) + ".\n";
    }

    private static String switchOf(SpeechSettings settings) {
        return settings.on() ? "on, for " + turnsOf(settings.spoken()) + " while the captain is present" : "off";
    }

    private static String turnsOf(SpokenTurns spoken) {
        return switch (spoken) {
            case TYPED_TURNS -> "the primary's replies to what the captain typed";
            case EVERY_TURN -> "every reply the primary finishes";
        };
    }

    private String stateOf(SpeechState state) {
        if (state.condition() == SpeechCondition.OFF) {
            return "";
        }
        String words = SpeechWords.wordsOf(state);
        return "; " + SpeechWords.stateOf(state) + " since " + moments.minute(state.since()) + (words.isEmpty() ? "" : " - " + words);
    }
}
