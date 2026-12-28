package io.github.ythibos.edi.adapter.process;

import java.io.IOException;
import java.time.Duration;
import java.util.OptionalInt;
import java.util.concurrent.TimeUnit;

public final class RunningProgram {

    private final Program program;
    private final Process process;

    RunningProgram(Program program, Process process) {
        this.program = program;
        this.process = process;
    }

    public long pid() {
        return process.pid();
    }

    public OptionalInt exitCode() {
        return process.isAlive() ? OptionalInt.empty() : OptionalInt.of(process.exitValue());
    }

    public void end(Duration grace) {
        process.destroy();
        process.onExit().orTimeout(grace.toMillis(), TimeUnit.MILLISECONDS).exceptionally(_ -> killed());
        letGoOfItsInput();
    }

    private Process killed() {
        process.destroyForcibly();
        return process;
    }

    private void letGoOfItsInput() {
        try {
            process.getOutputStream().close();
        } catch (IOException alreadyClosed) {
            throw new ProgramFailure(program.executable() + " would not let go of its input: " + alreadyClosed.getMessage(), alreadyClosed);
        }
    }
}
