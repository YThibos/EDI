package io.github.ythibos.edi.cli;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.Test;

class PrimaryWindowTest {

    private static final PrimaryLaunch LAUNCH = new PrimaryLaunch("edi-261028-0737", Path.of("/edi/home"), Path.of("/edi/home/settings.json"));

    @Test
    void titlesTheSessionWithItsNameBeforeTheTerminalAttaches() {
        PrimaryWindow outsideTmux = new PrimaryWindow(Map.of(), UpLaunch.WITH_THE_BOARD);

        assertThat(outsideTmux.newSession(LAUNCH)).containsExactly("tmux", "new-session", "-d", "-s", "edi-261028-0737", "-c", "/edi/home",
                "env", "EDI_PRIMARY_LAUNCH=edi-up",
                "claude", "--settings", "/edi/home/settings.json",
                ";", "set-option", "-t", "edi-261028-0737", "set-titles", "on",
                ";", "set-option", "-t", "edi-261028-0737", "set-titles-string", "#S",
                ";", "attach-session", "-t", "edi-261028-0737");
    }

    @Test
    void opensTheSessionDetachedInsideTmuxTitledWithItsNameAndLeavesTheSwitchToTheCurrentClient() {
        PrimaryWindow insideTmux = new PrimaryWindow(Map.of("TMUX", "/tmp/tmux-1000/default,1,0"), UpLaunch.WITH_THE_BOARD);

        assertThat(insideTmux.newSession(LAUNCH)).containsExactly("tmux", "new-session", "-d", "-s", "edi-261028-0737", "-c", "/edi/home",
                "env", "EDI_PRIMARY_LAUNCH=edi-up",
                "claude", "--settings", "/edi/home/settings.json",
                ";", "set-option", "-t", "edi-261028-0737", "set-titles", "on",
                ";", "set-option", "-t", "edi-261028-0737", "set-titles-string", "#S");
    }

    @Test
    void tellsTheSessionItsStartWasAskedToLeaveTheBoardClosed() {
        PrimaryWindow withoutTheBoard = new PrimaryWindow(Map.of(), UpLaunch.WITHOUT_THE_BOARD);

        assertThat(withoutTheBoard.newSession(LAUNCH)).contains("env", "EDI_PRIMARY_LAUNCH=edi-up-no-board");
    }
}
