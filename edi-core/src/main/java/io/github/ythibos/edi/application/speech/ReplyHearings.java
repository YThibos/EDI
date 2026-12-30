package io.github.ythibos.edi.application.speech;

import java.util.Optional;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.domain.speech.HeardReply;
import io.github.ythibos.edi.domain.speech.SpeechSettings;
import io.github.ythibos.edi.domain.speech.SpeechState;

@Component
public class ReplyHearings {

    private volatile HeardReply lastToWhatTheCaptainTyped;
    private volatile HeardReply lastOther;

    public void keep(HeardReply reply, boolean toWhatTheCaptainTyped) {
        if (toWhatTheCaptainTyped) {
            lastToWhatTheCaptainTyped = reply;
        } else {
            lastOther = reply;
        }
    }

    public Optional<HeardReply> lastToWhatTheCaptainTyped() {
        return Optional.ofNullable(lastToWhatTheCaptainTyped);
    }

    public Optional<HeardReply> lastOther() {
        return Optional.ofNullable(lastOther);
    }

    public SpeechInForce inForce(SpeechSettings settings, SpeechState state) {
        return new SpeechInForce(settings, state, lastToWhatTheCaptainTyped(), lastOther());
    }
}
