package io.github.ythibos.edi.speech;

import java.util.Arrays;

public final class SpokenSentence {

    private final double[] samples;
    private final int sampleRate;

    public SpokenSentence(double[] samples, int sampleRate) {
        this.samples = samples.clone();
        this.sampleRate = sampleRate;
    }

    public double[] samples() {
        return samples.clone();
    }

    public int sampleRate() {
        return sampleRate;
    }

    public SpokenSentence withSamples(double[] changed) {
        return new SpokenSentence(changed, sampleRate);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof SpokenSentence spoken && sampleRate == spoken.sampleRate && Arrays.equals(samples, spoken.samples);
    }

    @Override
    public int hashCode() {
        return 31 * Arrays.hashCode(samples) + sampleRate;
    }

    @Override
    public String toString() {
        return "SpokenSentence[" + samples.length + " samples at " + sampleRate + " Hz]";
    }
}
