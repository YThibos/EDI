package io.github.ythibos.edi.cli;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class PrimaryWindowTest {

    private static final Path HOME = Path.of("/edi/home");
    private static final Path KEY_FILE = Path.of("/edi/home/state/primary-launch-1.handover");
    private static final String TAKING_THE_KEY_FROM_ITS_FILE = "EDI_PRIMARY_LAUNCH_KEY=$(cat \"$1\") && rm -f \"$1\" || exit; export EDI_PRIMARY_LAUNCH_KEY;"
            + " shift; exec \"$@\"";
    private static final PrimaryLaunch LAUNCH = new PrimaryLaunch("edi-261028-0737", Path.of("/edi/home"), Path.of("/edi/home/settings.json"),
            "launch-key-of-the-primary", null);

    @Test
    void opensTheTitledSessionDetachedThenAttachesTheTerminalToItFromOutsideTmux() {
        PrimaryWindow outsideTmux = new PrimaryWindow(Map.of(), HOME, UpLaunch.WITH_THE_BOARD);

        assertThat(outsideTmux.openingSteps(LAUNCH, KEY_FILE)).containsExactly(
                List.of("tmux", "new-session", "-d", "-s", "edi-261028-0737", "-c", "/edi/home",
                        "-e", "EDI_HOME=/edi/home",
                        "sh", "-c", TAKING_THE_KEY_FROM_ITS_FILE, "edi-primary", "/edi/home/state/primary-launch-1.handover",
                        "env", "EDI_PRIMARY_LAUNCH=edi-up",
                        "claude", "--settings", "/edi/home/settings.json",
                        ";", "set-option", "-t", "edi-261028-0737", "set-titles", "on",
                        ";", "set-option", "-t", "edi-261028-0737", "set-titles-string", "#S"),
                List.of("tmux", "attach-session", "-t", "edi-261028-0737"));
    }

    @Test
    void opensTheTitledSessionDetachedThenSwitchesTheCurrentClientToItInsideTmux() {
        PrimaryWindow insideTmux = new PrimaryWindow(Map.of("TMUX", "/tmp/tmux-1000/default,1,0"), HOME, UpLaunch.WITH_THE_BOARD);

        assertThat(insideTmux.openingSteps(LAUNCH, KEY_FILE)).containsExactly(
                List.of("tmux", "new-session", "-d", "-s", "edi-261028-0737", "-c", "/edi/home",
                        "-e", "EDI_HOME=/edi/home",
                        "sh", "-c", TAKING_THE_KEY_FROM_ITS_FILE, "edi-primary", "/edi/home/state/primary-launch-1.handover",
                        "env", "EDI_PRIMARY_LAUNCH=edi-up",
                        "claude", "--settings", "/edi/home/settings.json",
                        ";", "set-option", "-t", "edi-261028-0737", "set-titles", "on",
                        ";", "set-option", "-t", "edi-261028-0737", "set-titles-string", "#S"),
                List.of("tmux", "switch-client", "-t", "edi-261028-0737"));
    }

    @Test
    void resumesAnEarlierSessionWithTheSameHomeLaunchKeySettingsAndAnchor() {
        UUID earlier = UUID.fromString("0f6c3b2a-0000-4000-8000-00000000c0de");
        PrimaryWindow outsideTmux = new PrimaryWindow(Map.of(), HOME, UpLaunch.WITH_THE_BOARD);

        assertThat(outsideTmux.newSession(LAUNCH.resuming(earlier), KEY_FILE)).containsExactly("tmux", "new-session", "-d", "-s", "edi-261028-0737", "-c", "/edi/home",
                "-e", "EDI_HOME=/edi/home",
                        "sh", "-c", TAKING_THE_KEY_FROM_ITS_FILE, "edi-primary", "/edi/home/state/primary-launch-1.handover",
                "env", "EDI_PRIMARY_LAUNCH=edi-up",
                "claude", "--settings", "/edi/home/settings.json",
                "--resume", "0f6c3b2a-0000-4000-8000-00000000c0de",
                ";", "set-option", "-t", "edi-261028-0737", "set-titles", "on",
                ";", "set-option", "-t", "edi-261028-0737", "set-titles-string", "#S");
    }

    @Test
    void keepsTheLaunchKeyOffEveryStepsCommandLine() {
        PrimaryWindow outsideTmux = new PrimaryWindow(Map.of(), HOME, UpLaunch.WITH_THE_BOARD);

        assertThat(outsideTmux.openingSteps(LAUNCH, KEY_FILE).stream().flatMap(List::stream)).noneMatch(word -> word.contains("launch-key-of-the-primary"));
    }

    @Test
    void tellsTheSessionItsStartWasAskedToLeaveTheBoardClosed() {
        PrimaryWindow withoutTheBoard = new PrimaryWindow(Map.of(), HOME, UpLaunch.WITHOUT_THE_BOARD);

        assertThat(withoutTheBoard.newSession(LAUNCH, KEY_FILE)).contains("env", "EDI_PRIMARY_LAUNCH=edi-up-no-board");
    }
}
