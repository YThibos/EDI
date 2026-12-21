package io.github.ythibos.edi.web.console;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriUtils;

import io.github.ythibos.edi.adapter.home.MachineProfile;
import io.github.ythibos.edi.domain.delivery.StepReference.ToAPathOnTheMachine;

@Component
public class FileAddresses {

    private static final String WSL_FILES = "file://wsl.localhost/";
    private static final String LOCAL_FILES = "file://";
    private static final String THE_SYSTEMS_WSL_DISTRIBUTION = "WSL_DISTRO_NAME";

    private final MachineProfile machine;
    private final Environment system;
    private final Path userHome;

    public FileAddresses(MachineProfile machine, Environment system, @Value("${user.home}") Path userHome) {
        this.machine = machine;
        this.system = system;
        this.userHome = userHome;
    }

    public Path pathOf(ToAPathOnTheMachine written) {
        return written.startsAtTheHome() ? userHome.resolve(written.pathFromTheHome()) : Path.of(written.path());
    }

    public String addressOf(Path path) {
        String encodedPath = UriUtils.encodePath(path.toAbsolutePath().normalize().toString(), StandardCharsets.UTF_8);
        return wslDistribution().map(distribution -> WSL_FILES + UriUtils.encodePathSegment(distribution, StandardCharsets.UTF_8) + encodedPath)
                .orElse(LOCAL_FILES + encodedPath);
    }

    private Optional<String> wslDistribution() {
        return machine.wslDistribution().or(this::theSystemsWslDistribution);
    }

    private Optional<String> theSystemsWslDistribution() {
        return Optional.ofNullable(system.getProperty(THE_SYSTEMS_WSL_DISTRIBUTION)).filter(name -> !name.isBlank());
    }
}
