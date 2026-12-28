package io.github.ythibos.edi.speech.kokoro;

final class ModelOutput {

    private final float[] waveform;
    private final long[] durations;

    ModelOutput(float[] waveform, long[] durations) {
        this.waveform = waveform.clone();
        this.durations = durations.clone();
    }

    float[] waveform() {
        return waveform.clone();
    }

    long[] phonemeStarts() {
        long[] frames = new long[durations.length + 1];
        for (int at = 0; at < durations.length; at++) {
            frames[at + 1] = frames[at] + durations[at];
        }
        double samplesPerFrame = (double) waveform.length / frames[frames.length - 1];
        long[] starts = new long[frames.length - 1];
        for (int at = 1; at < frames.length; at++) {
            starts[at - 1] = (long) Math.rint(frames[at] * samplesPerFrame);
        }
        return starts;
    }
}
