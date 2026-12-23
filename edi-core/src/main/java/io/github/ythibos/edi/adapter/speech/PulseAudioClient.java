package io.github.ythibos.edi.adapter.speech;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class PulseAudioClient {

    public static final String PLAYER = "pacat";
    public static final String PACKAGE = "pulseaudio-utils";

    private final String searchPath;

    public PulseAudioClient(@Value("${edi.machine.path}") String searchPath) {
        this.searchPath = searchPath;
    }

    public boolean isInstalled() {
        return Arrays.stream(searchPath.split(File.pathSeparator)).filter(directory -> !directory.isBlank())
                .map(directory -> Path.of(directory, PLAYER))
                .anyMatch(player -> Files.isRegularFile(player) && Files.isExecutable(player));
    }
}
