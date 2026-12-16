package io.github.ythibos.edi.cli;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PrimaryWindowTest {

    private static final Path HOME = Path.of("/edi/home");
    private static final Path KEY_FILE = Path.of("/edi/home/state/primary-launch.handover");
    private static final String THE_SCRIPT = "<the script>";
    private static final PrimaryLaunch LAUNCH = new PrimaryLaunch("edi-261028-0737", Path.of("/edi/home"), Path.of("/edi/home/settings.json"),
            "launch-key-of-the-primary", null);

    @TempDir
    private Path home;

    @Test
    void opensTheTitledSessionDetachedWithTheHomeAndTheLaunchKeyFileItTakesTheKeyFrom() {
        PrimaryWindow outsideTmux = new PrimaryWindow(Map.of(), HOME, UpLaunch.WITH_THE_BOARD);

        assertThat(withTheScriptNamed(outsideTmux.newSession(LAUNCH, KEY_FILE))).containsExactly("tmux", "new-session", "-d", "-s", "edi-261028-0737", "-c", "/edi/home",
                "-e", "EDI_HOME=/edi/home",
                "sh", "-c", THE_SCRIPT, "edi-primary", "/edi/home/state/primary-launch.handover", "edi-261028-0737",
                "env", "EDI_PRIMARY_LAUNCH=edi-up",
                "claude", "--settings", "/edi/home/settings.json", "--name", "edi-261028-0737",
                ";", "set-option", "-t", "edi-261028-0737", "set-titles", "on",
                ";", "set-option", "-t", "edi-261028-0737", "set-titles-string", "#S");
    }

    @Test
    void attachesTheTerminalToTheSessionFromOutsideTmux() {
        PrimaryWindow outsideTmux = new PrimaryWindow(Map.of(), HOME, UpLaunch.WITH_THE_BOARD);

        assertThat(outsideTmux.clientJoining(LAUNCH)).containsExactly("tmux", "attach-session", "-t", "edi-261028-0737");
    }

    @Test
    void switchesTheCurrentClientToTheSessionInsideTmux() {
        PrimaryWindow insideTmux = new PrimaryWindow(Map.of("TMUX", "/tmp/tmux-1000/default,1,0"), HOME, UpLaunch.WITH_THE_BOARD);

        assertThat(insideTmux.clientJoining(LAUNCH)).containsExactly("tmux", "switch-client", "-t", "edi-261028-0737");
    }

    @Test
    void resumesAnEarlierSessionWithTheSameHomeLaunchKeySettingsAndAnchor() {
        UUID earlier = UUID.fromString("0f6c3b2a-0000-4000-8000-00000000c0de");
        PrimaryWindow outsideTmux = new PrimaryWindow(Map.of(), HOME, UpLaunch.WITH_THE_BOARD);

        assertThat(withTheScriptNamed(outsideTmux.newSession(LAUNCH.resuming(earlier), KEY_FILE))).containsExactly("tmux", "new-session", "-d", "-s", "edi-261028-0737", "-c", "/edi/home",
                "-e", "EDI_HOME=/edi/home",
                "sh", "-c", THE_SCRIPT, "edi-primary", "/edi/home/state/primary-launch.handover", "edi-261028-0737",
                "env", "EDI_PRIMARY_LAUNCH=edi-up",
                "claude", "--settings", "/edi/home/settings.json", "--name", "edi-261028-0737",
                "--resume", "0f6c3b2a-0000-4000-8000-00000000c0de",
                ";", "set-option", "-t", "edi-261028-0737", "set-titles", "on",
                ";", "set-option", "-t", "edi-261028-0737", "set-titles-string", "#S");
    }

    @Test
    void tellsTheSessionItsStartWasAskedToLeaveTheBoardClosed() {
        PrimaryWindow withoutTheBoard = new PrimaryWindow(Map.of(), HOME, UpLaunch.WITHOUT_THE_BOARD);

        assertThat(withoutTheBoard.newSession(LAUNCH, KEY_FILE)).contains("env", "EDI_PRIMARY_LAUNCH=edi-up-no-board");
    }

    @Test
    void keepsTheLaunchKeyOffEveryCommandLine() {
        PrimaryWindow window = new PrimaryWindow(Map.of("TMUX", "/tmp/tmux-1000/default,1,0"), HOME, UpLaunch.WITH_THE_BOARD);

        assertThat(Stream.of(window.newSession(LAUNCH, KEY_FILE), window.clientJoining(LAUNCH)).flatMap(List::stream))
                .noneMatch(word -> word.contains("launch-key-of-the-primary"));
    }

    @Test
    void writesTheLaunchKeyForTheSessionToTakeIntoTheOwnerOnlyHandOverFileOfTheState() throws IOException {
        Files.createDirectories(home.resolve("state"));

        Path file = new PrimaryWindow(Map.of(), home, UpLaunch.WITH_THE_BOARD).writtenLaunchKey(LAUNCH);

        assertThat(file).isEqualTo(home.resolve("state/primary-launch.handover"));
        assertThat(PosixFilePermissions.toString(Files.getPosixFilePermissions(file))).isEqualTo("rw-------");
        assertThat(Files.readString(file)).isEqualTo("set-environment -t 'edi-261028-0737' EDI_PRIMARY_LAUNCH_KEY 'launch-key-of-the-primary'\n");
    }

    @Test
    void replacesAHandOverFileLeftByAStartThatNeverRanItsSession() throws IOException {
        Path left = Files.createDirectories(home.resolve("state")).resolve("primary-launch.handover");
        Files.writeString(left, "set-environment -t 'edi-261027-0900' EDI_PRIMARY_LAUNCH_KEY 'the-launch-key-of-an-earlier-start'\n");
        Files.setPosixFilePermissions(left, PosixFilePermissions.fromString("rw-r--r--"));

        Path file = new PrimaryWindow(Map.of(), home, UpLaunch.WITH_THE_BOARD).writtenLaunchKey(LAUNCH);

        assertThat(file).isEqualTo(left);
        assertThat(PosixFilePermissions.toString(Files.getPosixFilePermissions(file))).isEqualTo("rw-------");
        assertThat(Files.readString(file)).isEqualTo("set-environment -t 'edi-261028-0737' EDI_PRIMARY_LAUNCH_KEY 'launch-key-of-the-primary'\n");
    }

    @Test
    void leavesNoLaunchKeyFileBehindWhenTheSessionCannotBeStarted() throws IOException {
        Files.createDirectories(home.resolve("state"));
        PrimaryLaunch nowhere = new PrimaryLaunch("edi-261028-0737", home.resolve("no-such-directory"), home.resolve("settings.json"), "launch-key-of-the-primary",
                null);

        assertThatThrownBy(() -> new PrimaryWindow(Map.of(), home, UpLaunch.WITH_THE_BOARD).open(nowhere)).isInstanceOf(CommandFailure.class);

        try (Stream<Path> kept = Files.list(home.resolve("state"))) {
            assertThat(kept).isEmpty();
        }
    }

    @Test
    void refusesALaunchKeyThatTmuxCannotBeToldInOneQuotedWord() throws IOException {
        Files.createDirectories(home.resolve("state"));
        PrimaryLaunch quoting = new PrimaryLaunch("edi-261028-0737", home, home.resolve("settings.json"), "it's-not-a-key", null);

        assertThatThrownBy(() -> new PrimaryWindow(Map.of(), home, UpLaunch.WITH_THE_BOARD).writtenLaunchKey(quoting)).isInstanceOf(CommandFailure.class);
        try (Stream<Path> kept = Files.list(home.resolve("state"))) {
            assertThat(kept).isEmpty();
        }
    }

    private static List<String> withTheScriptNamed(List<String> command) {
        List<String> named = new ArrayList<>(command);
        named.set(command.indexOf("sh") + 2, THE_SCRIPT);
        return named;
    }
}
