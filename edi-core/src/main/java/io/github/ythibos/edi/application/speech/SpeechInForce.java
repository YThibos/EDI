package io.github.ythibos.edi.application.speech;

import io.github.ythibos.edi.domain.speech.SpeechSettings;
import io.github.ythibos.edi.domain.speech.SpeechState;

public record SpeechInForce(SpeechSettings settings, SpeechState state) {
}
