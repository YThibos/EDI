package io.github.ythibos.edi.speech.character;

import io.github.ythibos.edi.speech.SpeechEngine;
import io.github.ythibos.edi.speech.SpokenSentence;

public final class SpeechCharacter implements SpeechEngine {

    private final SpeechEngine engine;
    private final PitchAndMelody pitchAndMelody;
    private final EffectChain effect;
    private final LoudnessLevelling levelling;

    public SpeechCharacter(SpeechEngine engine, PitchAndMelody pitchAndMelody, EffectChain effect, LoudnessLevelling levelling) {
        this.engine = engine;
        this.pitchAndMelody = pitchAndMelody;
        this.effect = effect;
        this.levelling = levelling;
    }

    @Override
    public SpokenSentence speak(String sentence) {
        SpokenSentence plain = engine.speak(sentence);
        int rate = plain.sampleRate();
        double[] reshaped = pitchAndMelody.reshaped(plain.samples(), rate);
        return plain.withSamples(levelling.levelled(effect.applied(reshaped, rate), rate));
    }

    @Override
    public void close() {
        engine.close();
    }
}
