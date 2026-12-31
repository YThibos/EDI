package io.github.ythibos.edi.application.publish;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.adapter.gitleaks.Gitleaks;
import io.github.ythibos.edi.adapter.process.ExternalPrograms;
import io.github.ythibos.edi.domain.publish.BuildMachine;
import io.github.ythibos.edi.domain.publish.BuildMachine.MachineName;
import io.github.ythibos.edi.domain.publish.HandOutFile;
import io.github.ythibos.edi.domain.publish.HandOutVerdict;
import tools.jackson.databind.json.JsonMapper;

public final class HandOutGuard {

    private static final int REFUSED = 1;

    private HandOutGuard() {
    }

    public static void main(String... arguments) {
        HandOutVerdict verdict = verdictOn(Path.of(arguments[0]), new EdiHome(Path.of(arguments[1])), Path.of(arguments[2]));
        verdict.report().forEach(System.out::println);
        if (!verdict.allowsHandOut()) {
            System.exit(REFUSED);
        }
    }

    static HandOutVerdict verdictOn(Path build, EdiHome home, Path workspace) {
        List<HandOutFile> files = filesOf(build);
        return HandOutVerdict.of(files, DenyLists.machineWideIn(home), thisMachine(workspace),
                new Gitleaks(new ExternalPrograms(), new JsonMapper()).secretsIn(files));
    }

    private static List<HandOutFile> filesOf(Path build) {
        try (Stream<Path> paths = Files.walk(build)) {
            return paths.filter(Files::isRegularFile).sorted().map(file -> read(build, file)).toList();
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }

    private static HandOutFile read(Path build, Path file) {
        try {
            return HandOutFile.read(build.relativize(file).toString(), Files.readAllBytes(file));
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }

    private static BuildMachine thisMachine(Path workspace) {
        return new BuildMachine(List.of(
                new MachineName("home directory", System.getProperty("user.home")),
                new MachineName("workspace", workspace.toAbsolutePath().toString()),
                new MachineName("host name", hostName())));
    }

    private static String hostName() {
        try {
            return InetAddress.getLocalHost().getHostName();
        } catch (UnknownHostException unnamed) {
            return "";
        }
    }
}
