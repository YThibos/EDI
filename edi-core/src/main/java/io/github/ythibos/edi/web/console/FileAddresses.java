package io.github.ythibos.edi.web.console;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriUtils;

import io.github.ythibos.edi.domain.delivery.StepReference.ToAPathOnTheMachine;

@Component
public class FileAddresses {

    private static final String WSL_FILES = "file://wsl.localhost/";
    private static final String LOCAL_FILES = "file://";

    private final String wslDistribution;
    private final Path userHome;

    public FileAddresses(@Value("${edi.console.wsl-distribution:${WSL_DISTRO_NAME:}}") String wslDistribution, @Value("${user.home}") Path userHome) {
        this.wslDistribution = wslDistribution;
        this.userHome = userHome;
    }

    public Path pathOf(ToAPathOnTheMachine written) {
        return written.startsAtTheHome() ? userHome.resolve(written.pathFromTheHome()) : Path.of(written.path());
    }

    public String addressOf(Path path) {
        String encodedPath = UriUtils.encodePath(path.toAbsolutePath().normalize().toString(), StandardCharsets.UTF_8);
        return runsUnderWsl() ? WSL_FILES + UriUtils.encodePathSegment(wslDistribution, StandardCharsets.UTF_8) + encodedPath
                : LOCAL_FILES + encodedPath;
    }

    private boolean runsUnderWsl() {
        return wslDistribution != null && !wslDistribution.isBlank();
    }
}
