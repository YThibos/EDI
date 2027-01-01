package io.github.ythibos.edi.testing.shell;

import static org.assertj.core.api.Assertions.fail;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.DynamicContainer;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.DynamicTest;

public final class RealShellHarness {

    private final ThrowawayPlace place;
    private final List<RealShell> shells;

    public RealShellHarness(ThrowawayPlace place) {
        this(place, RealShell.EVERY_ONE);
    }

    RealShellHarness(ThrowawayPlace place, List<RealShell> shells) {
        this.place = place;
        this.shells = shells;
    }

    public Stream<DynamicNode> judges(JudgedGuard guard, List<ShellExample> examples) {
        return shells.stream().map(shell -> shell.isInstalled() ? judgedIn(shell, guard, examples) : skipped(shell)).onClose(place::clearAway);
    }

    private static DynamicNode skipped(RealShell shell) {
        return DynamicTest.dynamicTest(shell.name(), () -> assumeTrue(false, shell.name() + " under setsid is not installed"));
    }

    private DynamicNode judgedIn(RealShell shell, JudgedGuard guard, List<ShellExample> examples) {
        return DynamicContainer.dynamicContainer(shell.name(),
                examples.stream().map(example -> DynamicTest.dynamicTest(example.title(), () -> judge(shell, guard, example))));
    }

    private void judge(RealShell shell, JudgedGuard guard, ShellExample example) throws IOException {
        example.programs().forEach(program -> assumeTrue(place.offers(program), program + " is not installed"));
        Optional<String> refusal = guard.refusalFor().apply(place.located(example.command()));
        WhatTheShellDid did = place.run(shell, example.command());
        boolean acted = guard.didWhatItRefuses().test(did);
        if (acted && refusal.isEmpty()) {
            fail("The guard allows a command that %s ran as %s: %s%nThere %s", shell.name(), guard.whatItRefuses(), example.title(), did.inWords());
        }
        if (example.harmless() && refusal.isPresent()) {
            fail("The guard refuses a harmless command: %s%nIt said: %s", example.title(), refusal.get());
        }
        if (example.actsIn(shell) && !acted) {
            fail("The example proves nothing, since %s did not run it as %s: %s%nThere %s", shell.name(), guard.whatItRefuses(), example.title(), did.inWords());
        }
    }
}
