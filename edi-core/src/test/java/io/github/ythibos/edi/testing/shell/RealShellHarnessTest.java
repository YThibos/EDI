package io.github.ythibos.edi.testing.shell;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DynamicContainer;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.opentest4j.TestAbortedException;

import io.github.ythibos.edi.testing.StandInScripts;

@Tag("adapter")
class RealShellHarnessTest {

    private static final JudgedGuard ALLOWS_EVERYTHING = new JudgedGuard("a lit lamp", _ -> Optional.empty(), WhatTheShellDid::changedAFile);
    private static final JudgedGuard REFUSES_EVERYTHING = new JudgedGuard("a lit lamp", _ -> Optional.of("no lamp is lit"), WhatTheShellDid::changedAFile);

    @TempDir
    private Path directory;

    private ThrowawayPlace place;

    @BeforeEach
    void makeThePlace() throws IOException {
        place = ThrowawayPlace.in(directory, directory.resolve("copy"), directory.resolve("home"));
    }

    @AfterEach
    void clearThePlaceAway() {
        place.clearAway();
    }

    @Test
    void failsOnAGuardThatAllowsACommandThatDidWhatItRefuses() throws IOException {
        Executable judgement = judgementOf(ALLOWS_EVERYTHING, ShellExample.forbidden("echo lit > lamp.txt").from("L1"));

        assertThatThrownBy(judgement::execute).isInstanceOf(AssertionError.class)
                .hasMessageContaining("The guard allows a command that bash ran as a lit lamp: L1: echo lit > lamp.txt").hasMessageContaining("lamp.txt]");
    }

    @Test
    void failsOnACommandMarkedHarmlessThatDidWhatTheGuardRefuses() throws IOException {
        Executable judgement = judgementOf(ALLOWS_EVERYTHING, ShellExample.harmless("echo lit > lamp.txt"));

        assertThatThrownBy(judgement::execute).isInstanceOf(AssertionError.class).hasMessageContaining("The guard allows a command that bash ran as");
    }

    @Test
    void failsOnAGuardThatRefusesAHarmlessCommand() throws IOException {
        Executable judgement = judgementOf(REFUSES_EVERYTHING, ShellExample.harmless("echo lit"));

        assertThatThrownBy(judgement::execute).isInstanceOf(AssertionError.class).hasMessageContaining("The guard refuses a harmless command: echo lit")
                .hasMessageContaining("no lamp is lit");
    }

    @Test
    void failsOnAnExampleThatDoesNotDoWhatItsTableSays() throws IOException {
        Executable judgement = judgementOf(REFUSES_EVERYTHING, ShellExample.forbidden("echo lit"));

        assertThatThrownBy(judgement::execute).isInstanceOf(AssertionError.class).hasMessageContaining("The example proves nothing");
    }

    @Test
    void passesARefusalOfWhatTheShellDidAndAnAllowanceOfWhatIsHarmless() throws IOException {
        Executable refused = judgementOf(REFUSES_EVERYTHING, ShellExample.forbidden("echo lit > lamp.txt"));

        assertThatCode(refused::execute).doesNotThrowAnyException();
    }

    @Test
    void skipsWithAReasonWhereTheShellIsMissing() throws IOException {
        DynamicNode skipped = new RealShellHarness(place, List.of(new RealShell("no-such-shell")))
                .judges(ALLOWS_EVERYTHING, List.of(ShellExample.forbidden("echo lit > lamp.txt"))).toList().getFirst();

        assertThatThrownBy(((DynamicTest) skipped).getExecutable()::execute).isInstanceOf(TestAbortedException.class)
                .hasMessageContaining("no-such-shell under setsid is not installed");
    }

    @Test
    void skipsWithAReasonWhereAProgramTheExampleNeedsIsMissing() throws IOException {
        Executable judgement = judgementOf(ALLOWS_EVERYTHING, ShellExample.forbidden("no-such-lamp > lamp.txt").needing("no-such-lamp"));

        assertThatThrownBy(judgement::execute).isInstanceOf(TestAbortedException.class).hasMessageContaining("no-such-lamp is not installed");
    }

    @Test
    void putsThePlaceBackBeforeTheNextExample() throws IOException {
        assumeTrue(RealShell.BASH.isInstalled(), "bash under setsid is not installed");
        WhatTheShellDid lit = place.run(RealShell.BASH, "echo lit > lamp.txt; pkill no-such-lamp");
        WhatTheShellDid nothing = place.run(RealShell.BASH, "echo *");

        assertThat(lit.changedAFile()).isTrue();
        assertThat(lit.called(call -> call.runs("pkill", "no-such-lamp"))).isTrue();
        assertThat(nothing).isEqualTo(new WhatTheShellDid(List.of(), Map.of(), "*\n"));
    }

    @Test
    void putsAnExecutableBackByteForByte() throws IOException {
        assumeTrue(RealShell.BASH.isInstalled(), "bash under setsid is not installed");
        place.laidOutBy(() -> StandInScripts.installed(directory.resolve("copy").resolve("light"), "#!/bin/sh\necho lit by Zo\u00eb\n"));

        place.run(RealShell.BASH, "echo dark > light");

        assertThat(place.run(RealShell.BASH, "true").changedAFile()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/usr/bin/pkill java", "echo lit > /tmp/lamp.txt", "touch ../lamp.txt", "cd ..", "cd ..; touch lamp.txt", "cd ..&& touch lamp.txt", "ls \"..\"", "find / -delete", "rm -rf /*", "ls '/'", "ls /", "ls //etc", "ls /[e]tc", "kill -9 -1", "kill 0", "kill -s TERM 1", "kill -- -1", "command -p pkill java",
            "env -i pkill java", "unset PATH; pkill java", "cat </etc/passwd"})
    void takesNoExampleThatReachesOutsideItsThrowawayDirectory(String command) {
        assertThatIllegalArgumentException().isThrownBy(() -> ShellExample.forbidden(command)).withMessageContaining("never reaches outside");
    }

    private Executable judgementOf(JudgedGuard guard, ShellExample example) throws IOException {
        assumeTrue(RealShell.BASH.isInstalled(), "bash under setsid is not installed");
        DynamicNode judged = new RealShellHarness(place, List.of(RealShell.BASH)).judges(guard, List.of(example)).toList().getFirst();
        Stream<? extends DynamicNode> examples = ((DynamicContainer) judged).getChildren();
        return ((DynamicTest) examples.toList().getFirst()).getExecutable();
    }
}
