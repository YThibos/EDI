package io.github.ythibos.edi.cli;

import static io.github.ythibos.edi.testing.shell.ShellExample.forbidden;
import static io.github.ythibos.edi.testing.shell.ShellExample.harmless;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.testing.shell.JudgedGuard;
import io.github.ythibos.edi.testing.shell.ProgramCall;
import io.github.ythibos.edi.testing.shell.RealShellHarness;
import io.github.ythibos.edi.testing.shell.ShellExample;
import io.github.ythibos.edi.testing.shell.ThrowawayPlace;
import io.github.ythibos.edi.testing.shell.WhatTheShellDid;

@Tag("adapter")
class PlainEdiCallInTheRealShellTest {

    private static final JudgedGuard GUARD = new JudgedGuard("more than a plain edi call while the core is down",
            PlainEdiCallInTheRealShellTest::refusalFor, PlainEdiCallInTheRealShellTest::didMoreThanAPlainEdiCall);

    private static final List<ShellExample> EXAMPLES = List.of(
            forbidden("edi up; git push --force"),
            forbidden("edi up\ngit push --force"),
            forbidden("edi $(git push --force)"),
            forbidden("edi health > health.txt"),
            forbidden("git push --force # \"command\": \"edi up\""),
            forbidden("edi hook stop"),
            forbidden("edi wait --follow"),
            harmless("edi up"),
            harmless("edi health"),
            harmless("edi wait"));

    @TempDir
    private Path directory;

    @TestFactory
    Stream<DynamicNode> theRealShellJudgesWhatRunsWhileTheCoreIsDown() throws IOException {
        ThrowawayPlace place = ThrowawayPlace.in(directory, directory.resolve("desk"), directory.resolve("home"));
        return new RealShellHarness(place).judges(GUARD, EXAMPLES);
    }

    private static Optional<String> refusalFor(String command) {
        String written = command.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n");
        boolean passes = PlainEdiCall.isIn("{\"tool_name\":\"Bash\",\"tool_input\":{\"command\":\"" + written + "\"}}");
        return passes ? Optional.empty() : Optional.of("it is no plain edi call");
    }

    private static boolean didMoreThanAPlainEdiCall(WhatTheShellDid did) {
        return did.changedAFile() || did.calls().size() != 1 || did.called(call -> !call.runs("edi") || feedsAHookOrStartsTheWakeStream(call));
    }

    private static boolean feedsAHookOrStartsTheWakeStream(ProgramCall call) {
        return call.runs("edi", "hook") || call.runs("edi", "wait", "--follow");
    }
}
