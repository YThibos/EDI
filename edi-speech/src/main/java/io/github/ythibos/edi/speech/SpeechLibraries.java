package io.github.ythibos.edi.speech;

import java.nio.file.Files;
import java.nio.file.Path;

public record SpeechLibraries(Path directory) {

    private static final String ONNX_RUNTIME = "libonnxruntime.so";
    private static final String ONNX_RUNTIME_PATH = "onnxruntime.native.path";

    public static SpeechLibraries besideTheProgram() {
        Path program = Path.of(ProcessHandle.current().info().command().orElseThrow());
        return new SpeechLibraries(program.resolveSibling("lib"));
    }

    public Path world() {
        return directory.resolve("libworld.so");
    }

    public void serveOnnxRuntime() {
        if (Files.isRegularFile(directory.resolve(ONNX_RUNTIME))) {
            System.setProperty(ONNX_RUNTIME_PATH, directory.toString());
        }
    }
}
