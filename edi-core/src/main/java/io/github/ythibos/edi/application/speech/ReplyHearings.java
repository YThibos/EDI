package io.github.ythibos.edi.application.speech;

import java.time.Instant;
import java.util.Optional;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.domain.speech.HeardReply;
import io.github.ythibos.edi.domain.speech.SpeechSettings;
import io.github.ythibos.edi.domain.speech.SpeechState;

@Component
public class ReplyHearings {

    private volatile HeardReply lastToWhatTheCaptainTyped;
    private volatile HeardReply lastOther;
    private volatile Instant lastHandedToSpeechAt = Instant.MIN;

    public void keep(HeardReply reply, boolean toWhatTheCaptainTyped) {
        if (reply.hearing().isHandedToSpeech()) {
            lastHandedToSpeechAt = reply.at();
        }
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

    public boolean handedAReplyToSpeechAfter(Instant at) {
        return lastHandedToSpeechAt.isAfter(at);
    }

    public SpeechInForce inForce(SpeechSettings settings, SpeechState state) {
        return new SpeechInForce(settings, state, lastToWhatTheCaptainTyped(), lastOther());
    }
}
