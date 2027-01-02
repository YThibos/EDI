package io.github.ythibos.edi.cli;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.testing.InstalledPrograms;

@Tag("adapter")
class TmuxSessionsTest {

    private static final String BELOW_THE_PANE = "below-the-pane.pid";

    @TempDir
    private Path directory;

    private Path socket;
    private TmuxSessions sessions;
    private boolean started;

    @BeforeEach
    void startAPrivateTmuxServerWithTwoSessions() throws Exception {
        assumeTrue(InstalledPrograms.answers("tmux", "-V"), "tmux is not installed");
        socket = directory.resolve("tmux.socket");
        sessions = new TmuxSessions(Map.of("TMUX", socket + ",1,0"));
        started = true;
        tmux("new-session", "-d", "-s", "scratch", "sleep", "600");
        tmux("new-session", "-d", "-s", "edi-261118-0900", "sh", "-c", "sleep 600 & echo $! > " + directory.resolve(BELOW_THE_PANE) + "; tmux wait-for -S started; wait");
        tmux("wait-for", "started");
    }

    @AfterEach
    void stopThePrivateTmuxServer() throws Exception {
        if (started) {
            tmux("kill-server");
        }
    }

    @Test
    void findsTheSessionWhosePaneHoldsTheProcessOrOneOfItsAncestors() throws Exception {
        long pane = Long.parseLong(tmux("display-message", "-p", "-t", "edi-261118-0900", "#{pane_pid}"));
        long belowThePane = Long.parseLong(Files.readString(directory.resolve(BELOW_THE_PANE)).strip());

        assertThat(sessions.holding(pane)).contains("edi-261118-0900");
        assertThat(sessions.holding(belowThePane)).contains("edi-261118-0900");
    }

    @Test
    void findsNoSessionForAProcessOutsideTmuxOrWithoutAServer() {
        assertThat(sessions.holding(ProcessHandle.current().pid())).isEmpty();
        assertThat(new TmuxSessions(Map.of("TMUX", directory.resolve("no-server") + ",1,0")).holding(ProcessHandle.current().pid())).isEmpty();
    }

    @Test
    void joinsASessionByAttachingOutsideTmuxAndBySwitchingInsideIt() {
        assertThat(new TmuxSessions(Map.of()).commandJoining("edi-261118-0900")).isEqualTo("tmux attach-session -t edi-261118-0900");
        assertThat(sessions.commandJoining("edi-261118-0900")).isEqualTo("tmux switch-client -t edi-261118-0900");
    }

    private String tmux(String... arguments) throws IOException, InterruptedException {
        List<String> command = new ArrayList<>(List.of("tmux", "-S", socket.toString(), "-f", "/dev/null"));
        command.addAll(List.of(arguments));
        Process run = new ProcessBuilder(command).redirectErrorStream(true).start();
        String output = new String(run.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
        assertThat(run.waitFor()).as(output).isZero();
        return output;
    }
}
