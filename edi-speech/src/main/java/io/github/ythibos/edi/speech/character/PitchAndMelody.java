package io.github.ythibos.edi.speech.character;

import java.util.Arrays;

import io.github.ythibos.edi.speech.world.VoiceAnalysis;
import io.github.ythibos.edi.speech.world.World;

final class PitchAndMelody {

    private final World world;
    private final Melody melody;
    private final double semitones;

    PitchAndMelody(World world, Melody melody, double semitones) {
        this.world = world;
        this.melody = melody;
        this.semitones = semitones;
    }

    double[] reshaped(double[] voice, int sampleRate) {
        try (VoiceAnalysis analysis = world.analysed(voice, sampleRate)) {
            return world.synthesised(analysis, shifted(melody.widened(analysis.pitch())));
        }
    }

    private double[] shifted(double[] pitch) {
        double factor = Math.pow(2, semitones / 12);
        return Arrays.stream(pitch).map(value -> value * factor).toArray();
    }
}
