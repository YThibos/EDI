package io.github.ythibos.edi.speech;

import java.nio.file.Path;
import java.time.Duration;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import io.github.ythibos.edi.speech.playback.SpeechPlayer;

record ProgramSettings(Path home, SpeechDevice device, int threads, Duration staleAfter, SpeechPlayer player, Optional<Path> libraries) {

    static final String USAGE = "usage: edi-speech --home <EDI home> --device cpu|cuda --threads <count> --stale-after <ISO-8601 duration>"
            + " --player pulse|windows [--libraries <directory>]";

    private static final Set<String> REQUIRED = Set.of("--home", "--device", "--threads", "--stale-after", "--player");
    private static final String LIBRARIES = "--libraries";

    static ProgramSettings parsed(String[] arguments) {
        Map<String, String> options = optionsIn(arguments);
        if (!options.keySet().containsAll(REQUIRED)) {
            throw new IllegalArgumentException(USAGE);
        }
        try {
            return new ProgramSettings(Path.of(options.get("--home")), SpeechDevice.named(options.get("--device")),
                    Integer.parseInt(options.get("--threads")), Duration.parse(options.get("--stale-after")),
                    SpeechPlayer.named(options.get("--player")), Optional.ofNullable(options.get(LIBRARIES)).map(Path::of));
        } catch (DateTimeParseException | IllegalArgumentException unreadable) {
            throw new IllegalArgumentException(USAGE, unreadable);
        }
    }

    ProgramSettings {
        if (threads < 1 || !staleAfter.isPositive()) {
            throw new IllegalArgumentException(USAGE);
        }
    }

    SpeechFiles speechFiles() {
        return SpeechFiles.inHome(home);
    }

    SpeechLibraries speechLibraries() {
        return libraries.map(SpeechLibraries::new).orElseGet(SpeechLibraries::besideTheProgram);
    }

    Path socket() {
        return home.resolve("state").resolve("speech.socket");
    }

    private static Map<String, String> optionsIn(String[] arguments) {
        if (arguments.length % 2 != 0) {
            throw new IllegalArgumentException(USAGE);
        }
        Map<String, String> options = new HashMap<>();
        for (int at = 0; at < arguments.length; at += 2) {
            if (!REQUIRED.contains(arguments[at]) && !LIBRARIES.equals(arguments[at])) {
                throw new IllegalArgumentException(USAGE);
            }
            options.put(arguments[at], arguments[at + 1]);
        }
        return options;
    }
}
