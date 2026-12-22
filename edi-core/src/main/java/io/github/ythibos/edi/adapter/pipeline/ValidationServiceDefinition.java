package io.github.ythibos.edi.adapter.pipeline;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import io.github.ythibos.edi.domain.validation.ProxySettings;
import io.github.ythibos.edi.domain.validation.ValidationServiceReading;
import io.github.ythibos.edi.domain.validation.ValidationServiceReading.Installed;
import io.github.ythibos.edi.domain.validation.ValidationServiceReading.NotInstalled;
import io.github.ythibos.edi.domain.validation.ValidationServiceReading.Unreadable;

@Component
public class ValidationServiceDefinition {

    private static final String SERVICE_PREFIX = "no-mistakes-daemon-";
    private static final String SERVICE_SUFFIX = ".service";
    private static final String DROP_IN_DIRECTORY_SUFFIX = ".d";
    private static final String DROP_IN_SUFFIX = ".conf";
    private static final String START_COMMAND = "ExecStart=";
    private static final String ROOT_OPTION = "--root";

    private final Path unitDirectory;
    private final Path systemdRuntime;
    private final String pipelineHome;

    public ValidationServiceDefinition(@Value("${edi.pipeline.service-directory:${XDG_CONFIG_HOME:${user.home}/.config}/systemd/user}") Path unitDirectory,
            @Value("${edi.pipeline.systemd-runtime:/run/systemd/system}") Path systemdRuntime,
            @Value("${edi.pipeline.home:${user.home}/.no-mistakes}") Path pipelineHome) {
        this.unitDirectory = unitDirectory;
        this.systemdRuntime = systemdRuntime;
        this.pipelineHome = pipelineHome.toString();
    }

    public ValidationServiceReading read() {
        if (!Files.isDirectory(systemdRuntime)) {
            return new Unreadable("this machine does not run systemd, which holds the service definition.");
        }
        try {
            return definitionOfTheService().<ValidationServiceReading>map(ValidationServiceDefinition::installed).orElseGet(NotInstalled::new);
        } catch (UncheckedIOException unreadable) {
            return new Unreadable("the service definition cannot be read: " + unreadable.getCause().getMessage());
        }
    }

    private Optional<Path> definitionOfTheService() {
        if (!Files.isDirectory(unitDirectory)) {
            return Optional.empty();
        }
        return filesIn(unitDirectory).filter(ValidationServiceDefinition::isAServiceOfTheTool).sorted().filter(this::runsOnThePipelineHome).findFirst();
    }

    private static Installed installed(Path definition) {
        SystemdEnvironment environment = new SystemdEnvironment().applying(textOf(definition));
        dropInsOf(definition).forEach(dropIn -> environment.applying(textOf(dropIn)));
        return new Installed(definition.getFileName().toString(), new ProxySettings(environment.variables()));
    }

    private static List<Path> dropInsOf(Path definition) {
        Path directory = definition.resolveSibling(definition.getFileName() + DROP_IN_DIRECTORY_SUFFIX);
        if (!Files.isDirectory(directory)) {
            return List.of();
        }
        return filesIn(directory).filter(file -> file.getFileName().toString().endsWith(DROP_IN_SUFFIX)).sorted().toList();
    }

    private static boolean isAServiceOfTheTool(Path unit) {
        String name = unit.getFileName().toString();
        return name.startsWith(SERVICE_PREFIX) && name.endsWith(SERVICE_SUFFIX);
    }

    private boolean runsOnThePipelineHome(Path unit) {
        return textOf(unit).lines().map(String::strip).filter(line -> line.startsWith(START_COMMAND)).anyMatch(this::namesThePipelineHome);
    }

    private boolean namesThePipelineHome(String startCommand) {
        List<String> words = Arrays.asList(startCommand.split("\\s+"));
        int option = words.indexOf(ROOT_OPTION);
        return option >= 0 && option + 1 < words.size() && words.get(option + 1).equals(pipelineHome);
    }

    private static Stream<Path> filesIn(Path directory) {
        try (Stream<Path> files = Files.list(directory)) {
            return files.toList().stream();
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }

    private static String textOf(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }
}
