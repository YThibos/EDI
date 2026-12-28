package io.github.ythibos.edi.speech.kokoro;

import java.util.Arrays;

final class SilenceTrim {

    private static final int FRAME = 2048;
    private static final int HOP = 512;
    private static final double QUIETEST_SOUND_DB = -60;
    private static final double SMALLEST_POWER = 1e-10;

    private SilenceTrim() {
    }

    static Trimmed trimmed(float[] audio) {
        double[] power = framePowers(audio);
        double loudest = Arrays.stream(power).max().orElse(0);
        int first = -1;
        int last = -1;
        for (int frame = 0; frame < power.length; frame++) {
            if (decibels(power[frame], loudest) > QUIETEST_SOUND_DB) {
                first = first < 0 ? frame : first;
                last = frame;
            }
        }
        if (first < 0) {
            return new Trimmed(new float[0], 0);
        }
        int start = first * HOP;
        int end = Math.min(audio.length, (last + 1) * HOP);
        return new Trimmed(Arrays.copyOfRange(audio, start, end), start);
    }

    private static double[] framePowers(float[] audio) {
        float[] padded = new float[audio.length + FRAME];
        System.arraycopy(audio, 0, padded, FRAME / 2, audio.length);
        double[] power = new double[1 + (padded.length - FRAME) / HOP];
        for (int frame = 0; frame < power.length; frame++) {
            double sum = 0;
            for (int at = frame * HOP; at < frame * HOP + FRAME; at++) {
                sum += (double) padded[at] * padded[at];
            }
            power[frame] = sum / FRAME;
        }
        return power;
    }

    private static double decibels(double power, double reference) {
        return 10 * Math.log10(Math.max(SMALLEST_POWER, power)) - 10 * Math.log10(Math.max(SMALLEST_POWER, reference));
    }

    static final class Trimmed {

        private final float[] audio;
        private final int head;

        Trimmed(float[] audio, int head) {
            this.audio = audio;
            this.head = head;
        }

        float[] audio() {
            return audio;
        }

        int head() {
            return head;
        }
    }
}
