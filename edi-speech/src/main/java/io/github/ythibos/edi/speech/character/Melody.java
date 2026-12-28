package io.github.ythibos.edi.speech.character;

import java.util.Arrays;

public record Melody(double widening, double deepestFall, double highestRise) {

    public double[] widened(double[] pitch) {
        double[] voicedLogs = Arrays.stream(pitch).filter(Melody::voiced).map(Math::log).toArray();
        if (widening == 1.0 || voicedLogs.length == 0) {
            return pitch.clone();
        }
        double centre = median(voicedLogs);
        return Arrays.stream(pitch).map(value -> voiced(value) ? Math.exp(centre + held(widening * (Math.log(value) - centre))) : value).toArray();
    }

    private static boolean voiced(double pitch) {
        return pitch > 0;
    }

    private static double median(double[] values) {
        double[] sorted = values.clone();
        Arrays.sort(sorted);
        int middle = sorted.length / 2;
        return sorted.length % 2 == 1 ? sorted[middle] : (sorted[middle - 1] + sorted[middle]) / 2;
    }

    private double held(double deviation) {
        return Math.clamp(deviation, deepestFall, highestRise);
    }
}
