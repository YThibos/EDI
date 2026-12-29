package io.github.ythibos.edi.speech.character;

import io.github.ythibos.edi.speech.Delivery;
import io.github.ythibos.edi.speech.SpeechEngine;
import io.github.ythibos.edi.speech.SpokenSentence;
import io.github.ythibos.edi.speech.world.World;

public final class SpeechCharacter implements SpeechEngine {

    private final SpeechEngine engine;
    private final World world;
    private final double lowCutHz;
    private final LoudnessLevelling levelling;

    public SpeechCharacter(SpeechEngine engine, World world, double lowCutHz, LoudnessLevelling levelling) {
        this.engine = engine;
        this.world = world;
        this.lowCutHz = lowCutHz;
        this.levelling = levelling;
    }

    @Override
    public SpokenSentence speak(String sentence, Delivery delivery) {
        SpokenSentence plain = engine.speak(sentence, delivery);
        int rate = plain.sampleRate();
        double[] reshaped = pitchAndMelodyOf(delivery).reshaped(plain.samples(), rate);
        return plain.withSamples(levelling.levelled(effectOf(delivery).applied(reshaped, rate), rate));
    }

    @Override
    public void close() {
        engine.close();
    }

    private PitchAndMelody pitchAndMelodyOf(Delivery delivery) {
        return new PitchAndMelody(world, Melody.widenedBy(delivery.melody()), delivery.pitch());
    }

    private EffectChain effectOf(Delivery delivery) {
        return new EffectChain(delivery.effect(), lowCutHz, delivery.character());
    }
}
