package io.github.ythibos.edi.speech;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

record SpeechRequest(Path home, SpeechDevice device, Path wave, Optional<Path> libraries, List<String> sentences) {

    static final String USAGE = "usage: edi-speech --home <EDI home> --device cpu|cuda --to <file.wav> [--libraries <directory>] <sentence>...";

    private static final Set<String> OPTIONS = Set.of("--home", "--device", "--to", "--libraries");

    static SpeechRequest parsed(String[] arguments) {
        Map<String, String> options = new HashMap<>();
        List<String> sentences = new ArrayList<>();
        for (int at = 0; at < arguments.length; at++) {
            if (OPTIONS.contains(arguments[at]) && at + 1 < arguments.length) {
                options.put(arguments[at], arguments[++at]);
            } else {
                sentences.add(arguments[at]);
            }
        }
        if (!options.keySet().containsAll(Set.of("--home", "--device", "--to")) || sentences.isEmpty()) {
            throw new IllegalArgumentException(USAGE);
        }
        return new SpeechRequest(Path.of(options.get("--home")), SpeechDevice.named(options.get("--device")), Path.of(options.get("--to")),
                Optional.ofNullable(options.get("--libraries")).map(Path::of), List.copyOf(sentences));
    }

    SpeechLibraries speechLibraries() {
        return libraries.map(SpeechLibraries::new).orElseGet(SpeechLibraries::besideTheProgram);
    }
}
