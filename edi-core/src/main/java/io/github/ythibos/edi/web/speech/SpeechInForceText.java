package io.github.ythibos.edi.web.speech;

import java.math.BigDecimal;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.application.speech.SpeechInForce;
import io.github.ythibos.edi.domain.speech.Delivery;
import io.github.ythibos.edi.domain.speech.HeardReply;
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
        return "Speech: " + switchOf(speech.settings()) + stateOf(speech.state()) + ".\n" + lastRepliesOf(speech)
                + deliveryOf(speech.settings().delivery());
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

    private String lastRepliesOf(SpeechInForce speech) {
        if (!speech.settings().on()) {
            return "";
        }
        return speech.lastToWhatTheCaptainTyped().map(reply -> lastReplyOf("Last reply to what the captain typed", reply)).orElse("")
                + speech.lastOther().map(reply -> lastReplyOf("Last other reply", reply)).orElse("");
    }

    private String lastReplyOf(String label, HeardReply reply) {
        return label + ": " + moments.minute(reply.at()) + " - " + SpeechWords.hearingOf(reply.hearing()) + ".\n";
    }

    private static String deliveryOf(Delivery delivery) {
        return "Delivery: voice " + delivery.voice().word() + ", speed " + shown(delivery.speed()) + ", melody " + shown(delivery.melody())
                + ", pitch " + shown(delivery.pitch()) + " semitones, effect " + shown(delivery.effect()) + " in the " + delivery.character().word()
                + " character, at most " + delivery.longest().characters() + " characters of a reply.\n";
    }

    private static String shown(double value) {
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }
}
