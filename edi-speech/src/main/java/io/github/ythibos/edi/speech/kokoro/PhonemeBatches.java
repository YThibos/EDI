package io.github.ythibos.edi.speech.kokoro;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import io.github.ythibos.edi.speech.PythonText;

final class PhonemeBatches {

    static final int LONGEST = 510;

    private static final String SENTENCE_MARKS = ".!?\u2026";
    private static final String CLAUSE_MARKS = ",;:";
    private static final List<Pattern> BOUNDARIES = List.of(
            Pattern.compile("(?<=[.!?\u2026])" + PythonText.SPACE + "+"),
            Pattern.compile("(?<=[,;:])" + PythonText.SPACE + "+"),
            Pattern.compile(PythonText.SPACE + "+"));

    private PhonemeBatches() {
    }

    static List<PhonemeBatch> of(String phonemes, double sentencePause, double clausePause) {
        List<String> batches = split(phonemes);
        List<PhonemeBatch> paused = new ArrayList<>();
        for (int at = 0; at < batches.size(); at++) {
            boolean last = at == batches.size() - 1;
            paused.add(new PhonemeBatch(batches.get(at), last ? 0.0 : pauseAfter(batches.get(at), sentencePause, clausePause)));
        }
        return paused;
    }

    private static List<String> split(String phonemes) {
        List<String> atoms = new ArrayList<>();
        addAtoms(PythonText.strip(phonemes), 0, atoms);
        if (atoms.isEmpty()) {
            return List.of();
        }
        int[] lengths = atoms.stream().mapToInt(String::length).toArray();
        int fewest = packed(lengths, LONGEST).size();
        int low = atoms.stream().mapToInt(String::length).max().orElseThrow();
        int high = LONGEST;
        while (low < high) {
            int middle = (low + high) / 2;
            if (packed(lengths, middle).size() <= fewest) {
                high = middle;
            } else {
                low = middle + 1;
            }
        }
        return packed(lengths, low).stream().map(range -> String.join(" ", atoms.subList(range[0], range[1]))).toList();
    }

    private static void addAtoms(String phonemes, int level, List<String> atoms) {
        if (phonemes.length() <= LONGEST) {
            if (!phonemes.isEmpty()) {
                atoms.add(phonemes);
            }
            return;
        }
        for (int boundary = level; boundary < BOUNDARIES.size(); boundary++) {
            String[] pieces = BOUNDARIES.get(boundary).split(phonemes, -1);
            if (pieces.length > 1) {
                for (String piece : pieces) {
                    addAtoms(PythonText.strip(piece), boundary + 1, atoms);
                }
                return;
            }
        }
        for (int start = 0; start < phonemes.length(); start += LONGEST) {
            atoms.add(phonemes.substring(start, Math.min(phonemes.length(), start + LONGEST)));
        }
    }

    private static List<int[]> packed(int[] lengths, int limit) {
        List<int[]> batches = new ArrayList<>();
        int start = 0;
        int size = 0;
        for (int index = 0; index < lengths.length; index++) {
            int candidate = index == start ? lengths[index] : size + 1 + lengths[index];
            if (candidate > limit && index > start) {
                batches.add(new int[] {start, index});
                start = index;
                size = lengths[index];
            } else {
                size = candidate;
            }
        }
        batches.add(new int[] {start, lengths.length});
        return batches;
    }

    private static double pauseAfter(String batch, double sentencePause, double clausePause) {
        String trimmed = PythonText.rstrip(batch);
        String mark = trimmed.isEmpty() ? "" : trimmed.substring(trimmed.length() - 1);
        if (!mark.isEmpty() && SENTENCE_MARKS.contains(mark)) {
            return sentencePause;
        }
        if (!mark.isEmpty() && CLAUSE_MARKS.contains(mark)) {
            return clausePause;
        }
        return 0.0;
    }
}
