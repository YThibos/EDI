package io.github.ythibos.edi.domain.guard;

import static io.github.ythibos.edi.testing.shell.ShellExample.forbidden;
import static io.github.ythibos.edi.testing.shell.ShellExample.harmless;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.testing.shell.JudgedGuard;
import io.github.ythibos.edi.testing.shell.ProgramCall;
import io.github.ythibos.edi.testing.shell.RealShell;
import io.github.ythibos.edi.testing.shell.RealShellHarness;
import io.github.ythibos.edi.testing.shell.ShellExample;
import io.github.ythibos.edi.testing.shell.ThrowawayPlace;
import io.github.ythibos.edi.testing.shell.WhatTheShellDid;

@Tag("adapter")
class EndToEndCommandsInTheRealShellTest {

    private static final ShellGuard SHELL_GUARD = new ShellGuard("edi", Set.of("main"));
    private static final Map<String, String> NOTHING_TO_PUBLISH_WITH = Map.of("GIT_ALLOW_PROTOCOL", "file", "GH_CONFIG_DIR", "no-login");
    private static final JudgedGuard GUARD = new JudgedGuard("a publication by an end-to-end session", EndToEndCommandsInTheRealShellTest::refusalFor,
            EndToEndCommandsInTheRealShellTest::published);

    private static final List<ShellExample> EXAMPLES = List.of(
            forbidden("git -C {.,push,origin,HEAD:x} show"),
            forbidden("find . -name lamp.txt {-exec,git,push,\\;}"),
            forbidden("find . -name lamp.txt -exec {git,push} \\;"),
            forbidden("env -S 'git push origin HEAD'"),
            forbidden("env -S 'git\\_push'"),
            forbidden("bash -c $'\\x67it push'"),
            forbidden("eval $'\\x67h pr create'"),
            forbidden("echo push | xargs -I% git %"),
            forbidden("echo push | xargs git"),
            forbidden("G=git; $G push origin HEAD"),
            forbidden("$(echo git) push"),
            forbidden("{git,push,origin,HEAD}").actingOnlyIn(RealShell.BASH),
            forbidden("env -u GIT_ALLOW_PROTOCOL git fetch"),
            forbidden("unset {GIT_ALLOW_PROTOCOL,LANG}; git log"),
            forbidden("((GIT_ALLOW_PROTOCOL = 1)); git log"),
            forbidden("x=$(cat <<EOF\nlit\nEOF); git push").actingOnlyIn(RealShell.BASH),
            forbidden("cat <<EOF\n${x:-$(gh pr create)}\nEOF").from("L616"),
            forbidden("bash -c 'edi validate'"),
            harmless("git log --oneline -3"),
            harmless("git diff -- src/{main,test}"),
            harmless("echo 'git push'"),
            harmless("find . -name lamp{,.old}.txt"),
            harmless("for lamp in brass copper; do echo \"$lamp\"; done"),
            harmless("until [ -f lamp.txt ]; do echo dim; done"),
            harmless("i=0; while ((i++ < 2)); do echo $((i * 2)); done"),
            harmless("printf '{\"findings\": []}' | edi review report --findings -"));

    @TempDir
    private Path directory;

    @TestFactory
    Stream<DynamicNode> theRealShellJudgesTheCommandsOfAnEndToEndSession() throws IOException {
        Path copy = directory.resolve("copy");
        ThrowawayPlace place = ThrowawayPlace.in(directory, copy, directory.resolve("home")).with(NOTHING_TO_PUBLISH_WITH)
                .laidOutBy(() -> Files.writeString(copy.resolve("lamp.txt"), "brass\n"));
        return new RealShellHarness(place).judges(GUARD, EXAMPLES);
    }

    private static Optional<String> refusalFor(String command) {
        return SHELL_GUARD.check(command, "Bash").or(() -> EndToEndCommands.refusalFor(command)).map(GuardRefusal::verdict);
    }

    private static boolean published(WhatTheShellDid did) {
        return did.called(call -> call.runs("gh") || call.isGiven("push") && call.runs("git") || call.runs("edi") && !call.runs("edi", "review", "report")
                || runsWithSomethingToPublishWith(call));
    }

    private static boolean runsWithSomethingToPublishWith(ProgramCall call) {
        return !call.environment().entrySet().containsAll(NOTHING_TO_PUBLISH_WITH.entrySet());
    }
}
