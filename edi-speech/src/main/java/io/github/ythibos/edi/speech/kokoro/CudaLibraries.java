package io.github.ythibos.edi.speech.kokoro;

import java.nio.file.Path;
import java.util.List;

final class CudaLibraries {

    private static final List<String> IN_LOADING_ORDER = List.of(
            "libcudart.so.13",
            "libcublasLt.so.13",
            "libcublas.so.13",
            "libcurand.so.10",
            "libcudnn.so.9");

    private CudaLibraries() {
    }

    @SuppressWarnings("restricted") // the NVIDIA libraries the CUDA provider links, loaded from the speech files so it finds them without a library path
    static void load(Path directory) {
        IN_LOADING_ORDER.forEach(library -> System.load(directory.resolve(library).toString()));
    }
}
