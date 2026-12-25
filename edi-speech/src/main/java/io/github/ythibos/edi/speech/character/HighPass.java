package io.github.ythibos.edi.speech.character;

record HighPass(double b0, double b1, double b2, double a1, double a2) {

    static HighPass butterworth(double cutoffHz, int sampleRate) {
        double warped = Math.tan(Math.PI * cutoffHz / sampleRate);
        double norm = 1 / (1 + Math.sqrt(2) * warped + warped * warped);
        return new HighPass(norm, -2 * norm, norm, 2 * (warped * warped - 1) * norm, (1 - Math.sqrt(2) * warped + warped * warped) * norm);
    }

    double[] filtered(double[] signal) {
        double[] filtered = new double[signal.length];
        double first = 0;
        double second = 0;
        for (int at = 0; at < signal.length; at++) {
            double in = signal[at];
            double out = b0 * in + first;
            first = b1 * in - a1 * out + second;
            second = b2 * in - a2 * out;
            filtered[at] = out;
        }
        return filtered;
    }
}
