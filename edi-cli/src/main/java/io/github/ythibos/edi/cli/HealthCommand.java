package io.github.ythibos.edi.cli;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.Callable;

import picocli.CommandLine.Command;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.ParentCommand;
import picocli.CommandLine.Spec;

@Command(name = "health", description = "Reports whether EDI's core is running and healthy, whether the primary's edi wait is live, which user the workers launch as,"
        + " how many deny-list terms each project's pushes are checked against, and says so when no browser starts for the workers to open a page in,"
        + " the dispatch rules name no route for urgent work or Windows PowerShell cannot be found where the machine profile uses the Windows side;"
        + " --metrics adds the core's own health over the last seven days, and --dump-recording writes out its flight recording for profiling.")
final class HealthCommand implements Callable<Integer> {

    private static final int HEALTHY = 0;
    private static final int UNHEALTHY = 1;

    @ParentCommand
    private Edi edi;

    @Spec
    private CommandSpec spec;

    @Option(names = "--metrics", description = "Also print the core's own health over the last seven days: request, wake, store, supervision"
            + " and launch times, and memory.")
    private boolean metrics;

    @Option(names = "--dump-recording", description = "Also write out the core's flight recording into the EDI home and print where it is.")
    private boolean dumpRecording;

    @Override
    public Integer call() {
        Path portFile = CoreAddress.portFileIn(edi.home());
        Optional<CoreAddress> core = CoreAddress.recordedIn(portFile);
        if (core.isEmpty()) {
            return unhealthy("EDI core is not running: " + portFile + " records no port.");
        }
        return report(core.get(), new CoreClient().health(core.get()));
    }

    private Integer report(CoreAddress core, CoreHealth health) {
        return switch (health) {
            case UP -> healthy("EDI core is up on " + core + ".");
            case DOWN -> unhealthy("EDI core on " + core + " reports that it is not healthy.");
            case UNREACHABLE -> unhealthy("EDI core is not answering on " + core + ".");
        };
    }

    private Integer healthy(String message) {
        spec.commandLine().getOut().println(message);
        nameAWorkingDirectoryAwayFromTheHome();
        if (reported("/api/primary/wait", "whether the primary's edi wait is live")) {
            reported("/api/workers/questions", "which worker questions wait on an answer");
            reported("/api/workers/user", "which user the workers launch as");
            reported("/api/workers/browser", "whether a browser starts for the workers to open a page in");
            reported("/api/publish-checks/terms", "how many deny-list terms each project's pushes are checked against");
            reported("/api/dispatch-rules/urgent-route", "whether the dispatch rules name a route for urgent work");
            reported("/api/windows", "whether Windows PowerShell can be found");
        }
        boolean measured = !metrics || reported("/api/telemetry", "the core's own health");
        boolean dumped = !dumpRecording || written("/api/telemetry/recordings", "for the core's flight recording");
        return measured && dumped ? HEALTHY : UNHEALTHY;
    }

    private void nameAWorkingDirectoryAwayFromTheHome() {
        CorePidFile.in(edi.home()).workingDirectoryOfItsProcess().filter(this::isAwayFromTheHome).ifPresent(directory -> spec.commandLine().getOut()
                .println("EDI core works in " + directory + ", not in its home " + edi.home() + "; it moves into its home when it restarts."));
    }

    private boolean isAwayFromTheHome(Path directory) {
        try {
            return !Files.isSameFile(directory, edi.home());
        } catch (IOException unreadable) {
            return true;
        }
    }

    private Integer unhealthy(String message) {
        spec.commandLine().getErr().println(message);
        return UNHEALTHY;
    }

    private boolean reported(String path, String what) {
        try {
            return printed(new CoreClient().get(edi.core(), path, "text/plain"), what);
        } catch (CoreUnavailable unavailable) {
            return cannotAsk(what, unavailable.getMessage());
        }
    }

    private boolean written(String path, String what) {
        try {
            return printed(new CoreClient().post(edi.core(), path, "{}", "text/plain"), what);
        } catch (CoreUnavailable unavailable) {
            return cannotAsk(what, unavailable.getMessage());
        }
    }

    private boolean printed(CoreReply reply, String what) {
        if (reply.succeeded()) {
            printedWhenItSaysAnything(reply.body());
            return true;
        }
        return cannotAsk(what, reply.body().stripTrailing());
    }

    private void printedWhenItSaysAnything(String body) {
        if (!body.isBlank()) {
            spec.commandLine().getOut().println(body.stripTrailing());
        }
    }

    private boolean cannotAsk(String what, String reason) {
        spec.commandLine().getErr().println("Cannot ask " + what + ": " + reason);
        return false;
    }
}
