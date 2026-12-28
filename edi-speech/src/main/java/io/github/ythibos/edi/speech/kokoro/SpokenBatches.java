package io.github.ythibos.edi.speech.kokoro;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class SpokenBatches {

    private final int sampleRate;
    private final List<float[]> parts = new ArrayList<>();
    private final List<PhonemeTiming> timings = new ArrayList<>();
    private int length;

    SpokenBatches(int sampleRate) {
        this.sampleRate = sampleRate;
    }

    void add(String phonemes, ModelOutput output, double pauseAfter) {
        SilenceTrim.Trimmed trimmed = SilenceTrim.trimmed(output.waveform());
        long[] starts = shiftedStarts(output.phonemeStarts(), trimmed);
        float[] audio = Arrays.copyOf(trimmed.audio(), trimmed.audio().length + (int) (pauseAfter * sampleRate));
        timings.addAll(timingsOf(phonemes, starts));
        parts.add(audio);
        length += audio.length;
    }

    float[] joined(PunctuationPauses pauses) {
        float[] joined = new float[length];
        int at = 0;
        for (float[] part : parts) {
            System.arraycopy(part, 0, joined, at, part.length);
            at += part.length;
        }
        return pauses.lengthened(joined, timings);
    }

    private long[] shiftedStarts(long[] starts, SilenceTrim.Trimmed trimmed) {
        long[] shifted = new long[starts.length];
        for (int at = 0; at < starts.length; at++) {
            shifted[at] = Math.clamp(starts[at] - trimmed.head(), 0, trimmed.audio().length) + length;
        }
        return shifted;
    }

    private List<PhonemeTiming> timingsOf(String phonemes, long[] starts) {
        int[] symbols = phonemes.codePoints().toArray();
        List<PhonemeTiming> spoken = new ArrayList<>();
        for (int at = 0; at < symbols.length && at + 1 < starts.length; at++) {
            spoken.add(new PhonemeTiming(symbols[at], (double) starts[at] / sampleRate, (double) starts[at + 1] / sampleRate));
        }
        return spoken;
    }
}
