package io.github.ythibos.edi.speech;

import io.github.ythibos.edi.speech.character.EffectCharacter;

public record Delivery(String voice, float speed, double melody, double pitch, double effect, EffectCharacter character) {

    public Delivery {
        if (voice.isBlank() || !(speed > 0) || !(melody >= 0) || !Double.isFinite(pitch) || !(effect >= 0) || !Double.isFinite(effect)) {
            throw new IllegalArgumentException("a delivery names a voice, a speed above 0, a melody and an effect of 0 or more, and a pitch in semitones");
        }
    }
}
