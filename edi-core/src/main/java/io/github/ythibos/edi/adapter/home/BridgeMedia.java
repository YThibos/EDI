package io.github.ythibos.edi.adapter.home;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.domain.bridge.BridgeMedium;

@Component
public class BridgeMedia {

    private final EdiHome home;
    private final MachineProfile machine;

    public BridgeMedia(EdiHome home, MachineProfile machine) {
        this.home = home;
        this.machine = machine;
    }

    public Optional<Path> fileOf(BridgeMedium medium) {
        Path root = home.root().toAbsolutePath().normalize();
        return machine.bridgeMedium(medium)
                .map(root::resolve)
                .filter(file -> DirectoryBounds.hold(root, file))
                .filter(Files::isRegularFile);
    }
}
