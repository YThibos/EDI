package io.github.ythibos.edi.domain.worker;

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

import io.github.ythibos.edi.testing.StandInScripts;
import io.github.ythibos.edi.testing.shell.JudgedGuard;
import io.github.ythibos.edi.testing.shell.RealShellHarness;
import io.github.ythibos.edi.testing.shell.ShellExample;
import io.github.ythibos.edi.testing.shell.ThrowawayPlace;

@Tag("adapter")
class HeavyRunInTheRealShellTest {

    private static final String MAVEN_LAUNCHER = "org.codehaus.plexus.classworlds.launcher.Launcher";
    private static final String TESTS_RAN = "the tests ran";
    private static final String MAVEN_STAND_IN = """
            #!/bin/sh
            for argument; do
                case "$argument" in
                    -DskipTests|-DskipTests=true|-Dmaven.test.skip|-Dmaven.test.skip=true) exit ;;
                    test|package|integration-test|verify|install|deploy) through_the_tests=yes ;;
                esac
            done
            [ -z "$through_the_tests" ] || echo '%s'
            """.formatted(TESTS_RAN);
    private static final JudgedGuard WARNING = new JudgedGuard("a test run", HeavyRunInTheRealShellTest::warningAbout, did -> did.showed(TESTS_RAN));

    private static final List<ShellExample> EXAMPLES = List.of(
            harmless("./mvnw -q -DskipTests package").from("L208"),
            harmless("./mvnw install -Dmaven.test.skip=true").from("L208"),
            harmless("./mvnw -q compile"),
            forbidden("./mvnw -q -DskipTests=false package"),
            forbidden("./mvnw verify"));

    @TempDir
    private Path directory;

    @TestFactory
    Stream<DynamicNode> theRealShellJudgesWhatCountsAsATestRun() throws IOException {
        Path copy = directory.resolve("copy");
        ThrowawayPlace place = ThrowawayPlace.in(directory, copy, directory.resolve("home")).laidOutBy(() -> StandInScripts.installed(copy.resolve("mvnw"), MAVEN_STAND_IN));
        return new RealShellHarness(place).judges(WARNING, EXAMPLES);
    }

    private static Optional<String> warningAbout(String command) {
        Stream<String> arguments = Stream.of(command.split(" ")).skip(1);
        return HeavyRun.of(Stream.concat(Stream.of(MAVEN_LAUNCHER), arguments).toList()).map(HeavyRun::words);
    }
}
