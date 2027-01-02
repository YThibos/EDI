package io.github.ythibos.edi.web.console;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.testing.InstalledPrograms;
import io.github.ythibos.edi.testing.StandInScripts;
import io.github.ythibos.edi.testing.TestProcesses;

@Tag("adapter")
class ThrowawayConsoleScriptTest {

    private static final Path SCRIPT = Path.of(System.getProperty("edi.repository.root", "..")).toAbsolutePath().normalize().resolve("ops/throwaway-console.mjs");
    private static final String REAL_KEY = "the-key-of-the-real-home";
    private static final String STAND_IN_CORE = """
            import { mkdirSync, writeFileSync } from 'node:fs';
            import { createServer } from 'node:http';
            const state = `${process.env.EDI_HOME}/state`;
            mkdirSync(state);
            writeFileSync(`${state}/core.token`, 'throwaway-token');
            writeFileSync(`${state}/primary-launch.key`, 'throwaway-key');
            writeFileSync('%s', [...process.argv.slice(2), ...Object.entries(process.env).map(([name, value]) => `${name}=${value}`)].join('\\n'));
            let links = 0;
            const core = createServer((request, answer) => {
              const signed = request.headers.authorization === 'Bearer throwaway-token' && request.headers['edi-primary-launch-key'] === 'throwaway-key';
              answer.writeHead(request.url === '/api/health' || (signed && %s) ? 200 : 403);
              answer.end(JSON.stringify({ signInLink: `http://console/login#link-${++links}` }));
            });
            core.listen(0, '127.0.0.1', () => writeFileSync(`${state}/core.port`, `${core.address().port}`));
            """;

    @RegisterExtension
    private final TestProcesses processes = new TestProcesses();

    @TempDir
    private Path directory;

    private Path homes;
    private Path realHome;
    private Path seenByTheCore;

    @BeforeEach
    void keepARealHomeBesideTheThrowawayOnes() throws IOException {
        assumeTrue(InstalledPrograms.answers("node", "--version"), "node is not installed");
        homes = Files.createDirectories(directory.resolve("homes"));
        realHome = Files.createDirectories(directory.resolve("real-home"));
        Files.writeString(Files.createDirectories(realHome.resolve("state")).resolve("primary-launch.key"), REAL_KEY);
        seenByTheCore = directory.resolve("seen-by-the-core");
    }

    @Test
    void printsASignInLinkToACoreInAHomeOfItsOwnAndDeletesThatHomeWhenItIsStopped() throws IOException {
        Process console = opened(standInCoreThatSignsIn("true"));
        BufferedReader output = console.inputReader();

        assertThat(output.readLine()).startsWith("Home: " + homes.toRealPath() + "/throwaway-home-");
        assertThat(output.readLine()).startsWith("Console: http://127.0.0.1:");
        assertThat(output.readLine()).startsWith("Sign in: http://console/login#link-");
        assertThat(output.readLine()).contains("kill -USR2 " + console.pid());
        assertThat(entriesOf(homes)).hasSize(1);

        signal(console, "-USR2");
        assertThat(output.readLine()).startsWith("Sign in: http://console/login#link-");

        signal(console, "-TERM");
        assertThat(TestProcesses.awaitExit(console.toHandle())).isTrue();
        assertThat(console.exitValue()).isZero();
        assertThat(entriesOf(homes)).isEmpty();
    }

    @Test
    void answersARequestForANewLinkTheMomentItSaysHowToAskForOne() throws IOException {
        Path asking = Files.writeString(directory.resolve("asking.mjs"), """
                const log = console.log;
                console.log = (text) => {
                  log(text);
                  if (text.includes('kill -USR2')) process.kill(process.pid, 'SIGUSR2');
                };
                """);
        Process console = started(List.of("node", "--import", asking.toUri().toString(), SCRIPT.toString(), homes.toRealPath().toString(),
                "--core", standInCoreThatSignsIn("true").toString()));
        BufferedReader output = console.inputReader();

        assertThat(List.of(output.readLine(), output.readLine(), output.readLine(), output.readLine())).last().asString().contains("kill -USR2");
        assertThat(output.readLine()).startsWith("Sign in: http://console/login#link-");

        signal(console, "-TERM");
        assertThat(TestProcesses.awaitExit(console.toHandle())).isTrue();
    }

    @Test
    void handsTheCoreNothingOfTheWorkerTheRealHomeOrTheWorkersTmuxServer() throws IOException {
        Process console = opened(standInCoreThatSignsIn("true"));
        console.inputReader().readLine();

        assertThat(Files.readString(seenByTheCore)).contains("EDI_HOME=" + homes.toRealPath() + "/throwaway-home-", "SERVER_PORT=0",
                        "--edi.workers.socket=throwaway-" + console.pid(), "--edi.console.desktop-display=")
                .doesNotContain("EDI_ROLE", "EDI_TOKEN_FILE", "FORGE_TOKEN", realHome.toString(), REAL_KEY);

        signal(console, "-TERM");
        assertThat(TestProcesses.awaitExit(console.toHandle())).isTrue();
    }

    @Test
    void stopsTheCoreAndDeletesItsHomeWhenTheCoreGivesNoSignInLink() throws IOException {
        Process console = opened(standInCoreThatSignsIn("false"));

        assertThat(TestProcesses.awaitExit(console.toHandle())).isTrue();
        assertThat(console.exitValue()).isEqualTo(1);
        assertThat(console.errorReader().readLine()).startsWith("The core gave no sign-in link: ");
        assertThat(entriesOf(homes)).isEmpty();
    }

    @Test
    void showsTheLastLinesOfACoreThatEndsByItselfAndDeletesItsHome() throws IOException {
        Process console = opened(StandInScripts.installed(directory.resolve("bin/edi-core"), "#!/bin/sh\necho 'the store cannot be opened'\nexit 1\n"));

        assertThat(TestProcesses.awaitExit(console.toHandle())).isTrue();
        assertThat(console.exitValue()).isEqualTo(1);
        assertThat(console.errorReader().lines()).containsExactly("The core ended by itself:", "the store cannot be opened");
        assertThat(entriesOf(homes)).isEmpty();
    }

    @Test
    void saysWhyACoreCannotBeStartedAndDeletesItsHome() throws IOException {
        Process console = opened(directory.resolve("bin/mistyped-core"));

        assertThat(TestProcesses.awaitExit(console.toHandle())).isTrue();
        assertThat(console.exitValue()).isEqualTo(1);
        assertThat(console.errorReader().lines())
                .containsExactly("The core could not be started: spawn " + directory.resolve("bin/mistyped-core") + " ENOENT");
        assertThat(entriesOf(homes)).isEmpty();
    }

    @Test
    void asksNoOtherServerOfTheMachineWhileTheCoreHasNotNamedItsPort() throws IOException {
        Path asked = directory.resolve("asked");
        Path recording = Files.writeString(directory.resolve("recording.mjs"), """
                import { appendFileSync } from 'node:fs';
                const fetched = globalThis.fetch;
                globalThis.fetch = (address, ...rest) => {
                  appendFileSync('%s', `${address}\\n`);
                  return fetched(address, ...rest);
                };
                """.formatted(asked));
        Process console = started(List.of("node", "--import", recording.toUri().toString(), SCRIPT.toString(), homes.toRealPath().toString(),
                "--core", standInCoreThatSignsIn("true").toString()));
        console.inputReader().readLine();
        String address = console.inputReader().readLine().substring("Console: ".length());

        assertThat(Files.readAllLines(asked)).isNotEmpty().allMatch(request -> request.startsWith(address));

        signal(console, "-TERM");
        assertThat(TestProcesses.awaitExit(console.toHandle())).isTrue();
    }

    @Test
    void refusesToStartWithoutADirectoryForItsHome() throws IOException {
        Process console = started(List.of("node", SCRIPT.toString()));

        assertThat(TestProcesses.awaitExit(console.toHandle())).isTrue();
        assertThat(console.exitValue()).isEqualTo(1);
        assertThat(console.errorReader().readLine()).startsWith("Usage: node ops/throwaway-console.mjs <directory>");
    }

    private Path standInCoreThatSignsIn(String signsIn) throws IOException {
        Path core = Files.writeString(directory.resolve("core.mjs"), STAND_IN_CORE.formatted(seenByTheCore, signsIn));
        return StandInScripts.installed(directory.resolve("bin/edi-core"), "#!/bin/sh\nexec node '" + core + "' \"$@\"\n");
    }

    private Process opened(Path core) throws IOException {
        return started(List.of("node", SCRIPT.toString(), homes.toRealPath().toString(), "--core", core.toString()));
    }

    private Process started(List<String> command) throws IOException {
        ProcessBuilder script = new ProcessBuilder(new ArrayList<>(command)).directory(directory.toFile());
        script.environment().put("EDI_HOME", realHome.toString());
        script.environment().put("EDI_ROLE", "worker");
        script.environment().put("EDI_TOKEN_FILE", realHome.resolve("state/worker.token").toString());
        script.environment().put("FORGE_TOKEN", "a-forge-token");
        return processes.register(script.start());
    }

    private void signal(Process console, String signal) throws IOException {
        Process kill = processes.register(new ProcessBuilder("kill", signal, Long.toString(console.pid())).start());
        assertThat(TestProcesses.awaitExit(kill.toHandle())).isTrue();
    }

    private static List<Path> entriesOf(Path directory) throws IOException {
        try (Stream<Path> entries = Files.list(directory)) {
            return entries.toList();
        }
    }
}
