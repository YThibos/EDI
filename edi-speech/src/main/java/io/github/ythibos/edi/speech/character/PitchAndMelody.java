package io.github.ythibos.edi.speech.character;

import java.util.Arrays;

import io.github.ythibos.edi.speech.world.VoiceAnalysis;
import io.github.ythibos.edi.speech.world.World;

public final class PitchAndMelody {

    private final World world;
    private final Melody melody;
    private final double semitonesDown;

    public PitchAndMelody(World world, Melody melody, double semitonesDown) {
        this.world = world;
        this.melody = melody;
        this.semitonesDown = semitonesDown;
    }

    public double[] reshaped(double[] voice, int sampleRate) {
        try (VoiceAnalysis analysis = world.analysed(voice, sampleRate)) {
            return world.synthesised(analysis, lowered(melody.widened(analysis.pitch())));
        }
    }

    private double[] lowered(double[] pitch) {
        double factor = Math.pow(2, -semitonesDown / 12);
        return Arrays.stream(pitch).map(value -> value * factor).toArray();
    }
}
