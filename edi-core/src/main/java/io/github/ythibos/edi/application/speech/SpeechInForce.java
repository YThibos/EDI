package io.github.ythibos.edi.application.speech;

import java.util.Optional;

import io.github.ythibos.edi.domain.speech.HeardReply;
import io.github.ythibos.edi.domain.speech.SpeechSettings;
import io.github.ythibos.edi.domain.speech.SpeechState;

public record SpeechInForce(SpeechSettings settings, SpeechState state, Optional<HeardReply> lastToWhatTheCaptainTyped, Optional<HeardReply> lastOther) {
}
