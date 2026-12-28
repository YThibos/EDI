package io.github.ythibos.edi.speech.character;

import java.util.Arrays;

public final class EffectChain {

    private static final double FLANGER_MIX = 0.45;
    private static final double FLANGER_DELAY = 0.006;
    private static final double FLANGER_SWEEP = 0.0015;
    private static final double FLANGER_RATE_HZ = 0.25;
    private static final double COMB_MIX = 0.30;
    private static final double COMB_DELAY = 0.0029;
    private static final double RING_MIX = 0.12;
    private static final double RING_CARRIER_HZ = 55;
    private static final double ROOM_MIX = 0.18;
    private static final double[][] REFLECTIONS = {{0.011, 0.5}, {0.017, 0.4}, {0.023, 0.3}, {0.031, 0.2}};
    private static final double PEAK = 0.89;
    private static final double SILENCE = 1e-9;

    private final double strength;
    private final double lowCutHz;
    private final EffectCharacter character;

    public EffectChain(double strength, double lowCutHz, EffectCharacter character) {
        this.strength = strength;
        this.lowCutHz = lowCutHz;
        this.character = character;
    }

    public double[] applied(double[] voice, int sampleRate) {
        double[] shaped = HighPass.butterworth(lowCutHz, sampleRate).filtered(voice);
        shaped = mixed(shaped, 1, strength * character.flanger() * FLANGER_MIX, flanged(shaped, sampleRate));
        shaped = mixed(shaped, 1, strength * character.comb() * COMB_MIX, delayed(shaped, sampleRate, COMB_DELAY));
        double ring = strength * character.ringModulation() * RING_MIX;
        shaped = mixed(shaped, 1 - ring, ring, ringModulated(shaped, sampleRate));
        shaped = mixed(shaped, 1, strength * character.room() * ROOM_MIX, earlyReflections(shaped, sampleRate));
        return peakNormalised(shaped);
    }

    private static double[] mixed(double[] dry, double dryGain, double wetGain, double[] wet) {
        double[] mixed = new double[dry.length];
        for (int at = 0; at < dry.length; at++) {
            mixed[at] = dryGain * dry[at] + wetGain * wet[at];
        }
        return mixed;
    }

    private static double[] flanged(double[] voice, int sampleRate) {
        double[] flanged = new double[voice.length];
        for (int at = 0; at < voice.length; at++) {
            double delay = (FLANGER_DELAY + FLANGER_SWEEP * Math.sin(2 * Math.PI * FLANGER_RATE_HZ * at / sampleRate)) * sampleRate;
            flanged[at] = interpolated(voice, at - delay);
        }
        return flanged;
    }

    private static double interpolated(double[] voice, double position) {
        if (position < 0) {
            return 0.0;
        }
        int before = (int) Math.floor(position);
        if (before >= voice.length - 1) {
            return voice[voice.length - 1];
        }
        return (voice[before + 1] - voice[before]) * (position - before) + voice[before];
    }

    private static double[] delayed(double[] voice, int sampleRate, double seconds) {
        int shift = (int) (seconds * sampleRate);
        double[] delayed = new double[voice.length];
        System.arraycopy(voice, 0, delayed, shift, voice.length - shift);
        return delayed;
    }

    private static double[] ringModulated(double[] voice, int sampleRate) {
        double[] modulated = new double[voice.length];
        for (int at = 0; at < voice.length; at++) {
            modulated[at] = voice[at] * Math.sin(2 * Math.PI * RING_CARRIER_HZ * at / sampleRate);
        }
        return modulated;
    }

    private static double[] earlyReflections(double[] voice, int sampleRate) {
        double[] reflected = new double[voice.length];
        for (double[] reflection : REFLECTIONS) {
            reflected = mixed(reflected, 1, reflection[1], delayed(voice, sampleRate, reflection[0]));
        }
        return reflected;
    }

    private static double[] peakNormalised(double[] voice) {
        double peak = Math.max(SILENCE, Arrays.stream(voice).map(Math::abs).max().orElse(0));
        return Arrays.stream(voice).map(sample -> PEAK * sample / peak).toArray();
    }
}
