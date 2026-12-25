package io.github.ythibos.edi.speech.character;

import java.util.Arrays;

public final class LoudnessLevelling {

    private static final double FRAME_SECONDS = 0.02;
    private static final double ACTIVE_WITHIN_DB = 40;

    private final double activeSpeechDb;
    private final double peakCeiling;

    public LoudnessLevelling(double activeSpeechDb, double peakCeilingDb) {
        this.activeSpeechDb = activeSpeechDb;
        this.peakCeiling = Math.pow(10, peakCeilingDb / 20);
    }

    public double[] levelled(double[] voice, int sampleRate) {
        double gain = Math.pow(10, (activeSpeechDb - activeSpeechLevel(voice, sampleRate)) / 20);
        double[] levelled = Arrays.stream(voice).map(sample -> sample * gain).toArray();
        double peak = Arrays.stream(levelled).map(Math::abs).max().orElse(0);
        return peak > peakCeiling ? Arrays.stream(levelled).map(this::softlyLimited).toArray() : levelled;
    }

    private static double activeSpeechLevel(double[] voice, int sampleRate) {
        double[] energy = frameEnergies(voice, (int) (FRAME_SECONDS * sampleRate));
        double threshold = Arrays.stream(energy).max().orElse(0) * Math.pow(10, -ACTIVE_WITHIN_DB / 20);
        double meanSquare = Arrays.stream(energy).filter(level -> level > threshold).map(level -> level * level).average().orElse(0);
        return 20 * Math.log10(Math.sqrt(meanSquare));
    }

    private static double[] frameEnergies(double[] voice, int frame) {
        double[] energy = new double[voice.length / frame];
        for (int at = 0; at < energy.length; at++) {
            double sum = 0;
            for (int sample = at * frame; sample < (at + 1) * frame; sample++) {
                sum += voice[sample] * voice[sample];
            }
            energy[at] = Math.sqrt(sum / frame);
        }
        return energy;
    }

    private double softlyLimited(double sample) {
        return Math.tanh(sample / peakCeiling) * peakCeiling;
    }
}
