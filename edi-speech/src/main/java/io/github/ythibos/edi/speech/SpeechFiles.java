package io.github.ythibos.edi.speech;

import java.nio.file.Path;

public record SpeechFiles(Path directory) {

    public static SpeechFiles inHome(Path ediHome) {
        return new SpeechFiles(ediHome.resolve("speech"));
    }

    public Path kokoroModel() {
        return directory.resolve("kokoro/kokoro-v1.0.onnx");
    }

    public Path kokoroVoices() {
        return directory.resolve("kokoro/voices-v1.0.bin");
    }

    public Path espeak() {
        return directory.resolve("espeak-ng");
    }

    public Path cuda() {
        return directory.resolve("cuda");
    }
}
