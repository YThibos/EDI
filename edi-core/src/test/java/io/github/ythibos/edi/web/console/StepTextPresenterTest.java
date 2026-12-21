package io.github.ythibos.edi.web.console;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.application.fleet.TaskLinks;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.web.PresenterFixtures;
import io.github.ythibos.edi.web.console.ConsoleSitrep.Piece;

class StepTextPresenterTest {

    private static final TaskId LAMP = new TaskId("fit-lamp");
    private static final EdiHome HOME = new EdiHome(PresenterFixtures.INVENTED_HOME);
    private static final TaskLinks MERGED = new TaskLinks("SVC-7", null, null, null, null, null, List.of(),
            "https://forge.example.org/team/harness/-/blob/3333/");
    private static final StepTextPresenter ON_PLAIN_LINUX = PresenterFixtures.stepTextPresenter(HOME, "");
    private static final StepTextPresenter ON_WSL = PresenterFixtures.stepTextPresenter(HOME, "Lantern OS");

    @Test
    void opensALinkToAHeadingOfItsNoteOnTheNotesTabOfTheTask() {
        assertThat(ON_PLAIN_LINUX.piecesOf(LAMP, "Test: Check every lamp of [the list](#the-lamps).", MERGED)).containsExactly(
                new Piece(Piece.PROSE, "Test: Check every lamp of ", null, null, null),
                new Piece(Piece.HEADING, "the list", "/task/fit-lamp/report", "the-lamps", null),
                new Piece(Piece.PROSE, ".", null, null, null));
    }

    @Test
    void opensARelativeLinkOnTheForgeAtTheMergedCommit() {
        assertThat(ON_PLAIN_LINUX.piecesOf(LAMP, "Do: Read [the fitting guide](docs/lamps.md) first.", MERGED))
                .contains(new Piece(Piece.LINK, "the fitting guide", "https://forge.example.org/team/harness/-/blob/3333/docs/lamps.md", null, null));
    }

    @Test
    void showsARelativeLinkAsCodeWhileNoMergedCommitIsKnown() {
        assertThat(ON_PLAIN_LINUX.piecesOf(LAMP, "Do: Read [the fitting guide](docs/lamps.md) first.", null))
                .contains(new Piece(Piece.CODE, "docs/lamps.md", null, null, null));
    }

    @Test
    void opensAFileOfTheTasksDirectoryFromTheConsole() {
        String written = "Test: Look at [the board](</srv/edi-home/data/tasks/fit-lamp/round 2/board.html>) once more.";

        assertThat(ON_PLAIN_LINUX.piecesOf(LAMP, written, MERGED))
                .contains(new Piece(Piece.LINK, "the board", "/api/tasks/fit-lamp/files/round%202/board.html", null, null));
    }

    @Test
    void offersAPathThatLeavesTheTasksDirectoryAsAnAddressToCopy() {
        String written = "Test: Open [the other note](/srv/edi-home/data/tasks/fit-lamp/../other/report.md) beside it.";

        assertThat(ON_PLAIN_LINUX.piecesOf(LAMP, written, MERGED)).contains(new Piece(Piece.PATH, "/srv/edi-home/data/tasks/fit-lamp/../other/report.md",
                null, null, "file:///srv/edi-home/data/tasks/other/report.md"));
    }

    @Test
    void buildsTheAddressOfAPathOnTheMachineForAPlainLinuxMachine() {
        assertThat(ON_PLAIN_LINUX.piecesOf(LAMP, "Do: Keep [the map](</srv/maps/cave map.png>) and `~/notes/lamp.txt` safe.", MERGED))
                .filteredOn(piece -> piece.kind().equals(Piece.PATH))
                .extracting(Piece::text, Piece::address)
                .containsExactly(tuple("/srv/maps/cave map.png", "file:///srv/maps/cave%20map.png"),
                        tuple("~/notes/lamp.txt", "file:///srv/captain/notes/lamp.txt"));
    }

    @Test
    void buildsTheAddressOfAPathOnTheMachineForWslWithTheDistributionsName() {
        assertThat(ON_WSL.piecesOf(LAMP, "Do: Keep `/srv/maps/cave.png` safe.", MERGED))
                .contains(new Piece(Piece.PATH, "/srv/maps/cave.png", null, null, "file://wsl.localhost/Lantern%20OS/srv/maps/cave.png"));
    }

    @Test
    void keepsCodeThatNamesNoPathAndWebLinksAsWritten() {
        assertThat(ON_PLAIN_LINUX.piecesOf(LAMP, "Do: Run `edi up` and read https://example.org/lamps.", MERGED)).containsExactly(
                new Piece(Piece.PROSE, "Do: Run ", null, null, null),
                new Piece(Piece.CODE, "edi up", null, null, null),
                new Piece(Piece.PROSE, " and read ", null, null, null),
                new Piece(Piece.LINK, "https://example.org/lamps", "https://example.org/lamps", null, null),
                new Piece(Piece.PROSE, ".", null, null, null));
    }
}
