package io.github.ythibos.edi.speech;

import java.lang.foreign.Arena;
import java.lang.foreign.SymbolLookup;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

public final class InstalledSpeech {

    public static final String FILES_PROPERTY = "edi.speech.files";
    public static final String LIBRARIES_PROPERTY = "edi.speech.libraries";

    private InstalledSpeech() {
    }

    public static SpeechFiles files() {
        return given().orElseThrow(() -> new IllegalStateException("no speech files given with -D" + FILES_PROPERTY));
    }

    public static SpeechLibraries libraries() {
        return new SpeechLibraries(Path.of(System.getProperty(LIBRARIES_PROPERTY, "target/lib")));
    }

    static Optional<SpeechFiles> given() {
        return Optional.ofNullable(System.getProperty(FILES_PROPERTY)).filter(path -> !path.isBlank()).map(Path::of).map(SpeechFiles::new);
    }

    static boolean installedForTheProcessor(SpeechFiles files) {
        return Files.isRegularFile(files.kokoroModel()) && Files.isRegularFile(files.kokoroVoices()) && Files.isDirectory(files.espeak());
    }

    @SuppressWarnings("restricted") // opening the driver by its soname only asks the dynamic loader whether a graphics card driver is installed
    static boolean graphicsCardDriverPresent() {
        try (Arena arena = Arena.ofConfined()) {
            SymbolLookup.libraryLookup("libcuda.so.1", arena);
            return true;
        } catch (IllegalArgumentException absent) {
            return false;
        }
    }
}
