package io.github.ythibos.edi.application.presence;

import java.util.Optional;

import org.springframework.stereotype.Service;

import io.github.ythibos.edi.adapter.home.MachineProfile;
import io.github.ythibos.edi.adapter.windows.WindowsPowerShell;

@Service
public class WindowsSideQuery {

    private final MachineProfile machine;
    private final WindowsPowerShell powershell;

    public WindowsSideQuery(MachineProfile machine, WindowsPowerShell powershell) {
        this.machine = machine;
        this.powershell = powershell;
    }

    public WindowsSideReport current() {
        return new WindowsSideReport(isInUse() ? powershell.missing() : Optional.empty());
    }

    private boolean isInUse() {
        return machine.windowsSide().isUsed() && powershell.windowsIsMounted();
    }
}
