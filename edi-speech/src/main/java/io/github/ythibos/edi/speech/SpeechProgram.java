package io.github.ythibos.edi.speech;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public final class SpeechProgram {

    private static final double PAUSE_BETWEEN_SENTENCES = 0.28;
    private static final int USAGE_ERROR = 2;

    private SpeechProgram() {
    }

    public static void main(String[] arguments) throws IOException {
        long began = System.nanoTime();
        SpeechRequest request = requestFrom(arguments);
        SpeechLibraries libraries = request.speechLibraries();
        libraries.serveOnnxRuntime();
        try (SpeechEngine speech = SettledSpeech.load(SpeechFiles.inHome(request.home()), libraries, request.device())) {
            List<SpokenSentence> spoken = new ArrayList<>();
            for (String sentence : request.sentences()) {
                spoken.add(timed(speech, sentence));
                reportFirstAudio(spoken, began);
            }
            WaveFile.write(request.wave(), joined(spoken), spoken.getFirst().sampleRate());
        }
    }

    private static SpeechRequest requestFrom(String[] arguments) {
        try {
            return SpeechRequest.parsed(arguments);
        } catch (IllegalArgumentException wrong) {
            System.err.println(wrong.getMessage());
            System.exit(USAGE_ERROR);
            throw wrong;
        }
    }

    private static SpokenSentence timed(SpeechEngine speech, String sentence) {
        long started = System.nanoTime();
        SpokenSentence spoken = speech.speak(sentence);
        double seconds = (System.nanoTime() - started) / 1e9;
        System.out.printf("spoke in %.3f s: %.2f s of audio%n", seconds, (double) spoken.samples().length / spoken.sampleRate());
        return spoken;
    }

    private static void reportFirstAudio(List<SpokenSentence> spoken, long began) {
        if (spoken.size() == 1) {
            System.out.printf("first audio %.3f s after the program began%n", (System.nanoTime() - began) / 1e9);
        }
    }

    private static double[] joined(List<SpokenSentence> spoken) {
        int pause = (int) (PAUSE_BETWEEN_SENTENCES * spoken.getFirst().sampleRate());
        List<double[]> parts = spoken.stream().map(SpokenSentence::samples).toList();
        double[] joined = new double[parts.stream().mapToInt(part -> part.length).sum() + pause * (parts.size() - 1)];
        int at = 0;
        for (double[] part : parts) {
            System.arraycopy(part, 0, joined, at, part.length);
            at += part.length + pause;
        }
        return joined;
    }
}
