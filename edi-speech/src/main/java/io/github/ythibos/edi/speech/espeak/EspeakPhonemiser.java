package io.github.ythibos.edi.speech.espeak;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import io.github.ythibos.edi.speech.PythonText;

public final class EspeakPhonemiser {

    private static final String LINE_ENDS = "\r\n";

    private final Espeak espeak;

    private EspeakPhonemiser(Espeak espeak) {
        this.espeak = espeak;
    }

    public static EspeakPhonemiser load(Path espeakDirectory) {
        return new EspeakPhonemiser(Espeak.load(espeakDirectory));
    }

    public String phonemes(String text) {
        List<String> lines = nonBlankLines(PythonText.strip(text));
        if (lines.isEmpty()) {
            return "";
        }
        PunctuatedLines punctuated = Punctuation.preserved(lines);
        List<String> chunks = punctuated.chunks().stream().map(this::spoken).toList();
        List<ChunksInContext> context = Punctuation.inlineGroups(punctuated.lines()).stream()
                .map(group -> new ChunksInContext(group, spoken(punctuated.joined(group))))
                .toList();
        return String.join("\n", Punctuation.restored(chunks, punctuated.lines(), context));
    }

    private static List<String> nonBlankLines(String text) {
        return Arrays.stream(PythonText.strip(text, LINE_ENDS).split("\n", -1))
                .map(line -> PythonText.strip(line, LINE_ENDS))
                .filter(line -> !PythonText.strip(line).isEmpty())
                .toList();
    }

    private String spoken(String chunk) {
        String line = PythonText.strip(espeak.phonemes(chunk)).replace("\n", " ").replace("  ", " ");
        if (line.isEmpty()) {
            return "";
        }
        return String.join(" ", Arrays.stream(line.split(" ", -1)).map(word -> PythonText.strip(word).replace("_", "")).toList()) + " ";
    }
}
