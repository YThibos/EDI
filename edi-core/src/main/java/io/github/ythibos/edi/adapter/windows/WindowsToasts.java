package io.github.ythibos.edi.adapter.windows;

import org.springframework.context.annotation.ImportRuntimeHints;
import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.home.MachineProfile;
import io.github.ythibos.edi.adapter.process.ExternalPrograms;
import io.github.ythibos.edi.adapter.process.ProgramFailure;
import io.github.ythibos.edi.domain.presence.CaptainNotice;

@Component
@ImportRuntimeHints(WindowsScripts.class)
public class WindowsToasts {

    private final ExternalPrograms programs;
    private final MachineProfile machine;
    private final WindowsPowerShell powershell;

    public WindowsToasts(ExternalPrograms programs, MachineProfile machine, WindowsPowerShell powershell) {
        this.programs = programs;
        this.machine = machine;
        this.powershell = powershell;
    }

    public boolean show(CaptainNotice notice) {
        if (!machine.windowsSide().toasts() || !powershell.windowsIsMounted()) {
            return false;
        }
        String script = WindowsScripts.read(WindowsScripts.TOAST)
                .replace("__TITLE__", WindowsScripts.encodedText(notice.title()))
                .replace("__TEXT__", WindowsScripts.encodedText(notice.text()));
        try {
            return programs.run(powershell.call(WindowsScripts.encodedCommand(script))).succeeded();
        } catch (ProgramFailure unable) {
            return false;
        }
    }
}
