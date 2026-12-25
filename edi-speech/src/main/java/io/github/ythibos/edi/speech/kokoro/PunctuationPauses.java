package io.github.ythibos.edi.speech.kokoro;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class PunctuationPauses {

    private static final String SENTENCE_MARKS = ".!?\u2026";
    private static final String CLAUSE_MARKS = ",;:";
    private static final double QUIET_DB = -40;
    private static final double FRAME_SECONDS = 0.01;
    private static final double REACH_SECONDS = 0.15;

    private final int sampleRate;
    private final double sentencePause;
    private final double clausePause;

    PunctuationPauses(int sampleRate, double sentencePause, double clausePause) {
        this.sampleRate = sampleRate;
        this.sentencePause = sentencePause;
        this.clausePause = clausePause;
    }

    float[] lengthened(float[] audio, List<PhonemeTiming> timings) {
        if (timings.isEmpty()) {
            return audio;
        }
        int frame = Math.max(1, (int) (FRAME_SECONDS * sampleRate));
        boolean[] quiet = quietFrames(audio, frame);
        int reach = (int) (REACH_SECONDS / FRAME_SECONDS);
        List<float[]> parts = new ArrayList<>();
        int cut = 0;
        for (PhonemeTiming timing : timings) {
            double wanted = wantedAfter(timing.phoneme());
            if (wanted == 0) {
                continue;
            }
            QuietRun run = QuietRun.around(quiet, (int) (timing.end() * sampleRate) / frame, reach);
            double missing = wanted - run.length() * FRAME_SECONDS;
            if (run.length() == 0 || missing <= 0) {
                continue;
            }
            int middle = (run.start() + run.length() / 2) * frame;
            parts.add(slice(audio, cut, middle));
            parts.add(new float[(int) (missing * sampleRate)]);
            cut = middle;
        }
        if (parts.isEmpty()) {
            return audio;
        }
        parts.add(slice(audio, cut, audio.length));
        return joined(parts);
    }

    private static boolean[] quietFrames(float[] audio, int frame) {
        double[] loudness = new double[audio.length / frame];
        for (int at = 0; at < loudness.length; at++) {
            double sum = 0;
            for (int sample = at * frame; sample < (at + 1) * frame; sample++) {
                sum += (double) audio[sample] * audio[sample];
            }
            loudness[at] = Math.sqrt(sum / frame);
        }
        double threshold = Arrays.stream(loudness).max().orElse(0) * Math.pow(10, QUIET_DB / 20);
        boolean[] quiet = new boolean[loudness.length];
        for (int at = 0; at < loudness.length; at++) {
            quiet[at] = loudness[at] <= threshold;
        }
        return quiet;
    }

    private double wantedAfter(int phoneme) {
        if (SENTENCE_MARKS.indexOf(phoneme) >= 0) {
            return sentencePause;
        }
        if (CLAUSE_MARKS.indexOf(phoneme) >= 0) {
            return clausePause;
        }
        return 0.0;
    }

    private static float[] slice(float[] audio, int from, int to) {
        return to <= from ? new float[0] : Arrays.copyOfRange(audio, from, to);
    }

    private static float[] joined(List<float[]> parts) {
        float[] joined = new float[parts.stream().mapToInt(part -> part.length).sum()];
        int at = 0;
        for (float[] part : parts) {
            System.arraycopy(part, 0, joined, at, part.length);
            at += part.length;
        }
        return joined;
    }

    private record QuietRun(int start, int length) {

        static QuietRun around(boolean[] quiet, int at, int reach) {
            for (int distance = 0; distance <= reach; distance++) {
                for (int index : new int[] {at - distance, at + distance}) {
                    if (index >= 0 && index < quiet.length && quiet[index]) {
                        return extended(quiet, index);
                    }
                }
            }
            return new QuietRun(at, 0);
        }

        private static QuietRun extended(boolean[] quiet, int inside) {
            int start = inside;
            while (start > 0 && quiet[start - 1]) {
                start--;
            }
            int end = inside;
            while (end + 1 < quiet.length && quiet[end + 1]) {
                end++;
            }
            return new QuietRun(start, end - start + 1);
        }
    }
}
