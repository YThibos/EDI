package io.github.ythibos.edi.domain.delivery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.domain.delivery.StepPiece.Code;
import io.github.ythibos.edi.domain.delivery.StepPiece.Link;
import io.github.ythibos.edi.domain.delivery.StepPiece.Prose;
import io.github.ythibos.edi.domain.delivery.StepReference.ToAHeading;
import io.github.ythibos.edi.domain.delivery.StepReference.ToAPathOnTheMachine;
import io.github.ythibos.edi.domain.delivery.StepReference.ToARepositoryFile;
import io.github.ythibos.edi.domain.delivery.StepReference.ToTheWeb;

class StepTextTest {

    @Test
    void readsAStepWithoutMarkupAsOnePieceOfProse() {
        assertThat(StepText.piecesOf("Do: Restart the gateway on the test server.")).containsExactly(new Prose("Do: Restart the gateway on the test server."));
    }

    @Test
    void readsALinkToAHeadingOfItsOwnNote() {
        assertThat(StepText.piecesOf("Test: Check the lamps [in the list](#the-lamps) one by one."))
                .containsExactly(new Prose("Test: Check the lamps "), new Link("in the list", new ToAHeading("the-lamps")), new Prose(" one by one."));
    }

    @Test
    void readsARelativeLinkAsAFileOfTheRepository() {
        assertThat(StepText.piecesOf("Do: Read [the guide](./docs/lamps.md#fitting) first."))
                .contains(new Link("the guide", new ToARepositoryFile("docs/lamps.md#fitting")));
    }

    @Test
    void readsAnAbsoluteOrHomeOrFileLinkAsAPathOnTheMachine() {
        assertThat(StepText.piecesOf("Test: Open [the board](/srv/edi/tasks/lamp/board.html), [the log](~/logs/lamp.log) and [the map](<file:///srv/maps/cave map.png>)."))
                .filteredOn(Link.class::isInstance)
                .containsExactly(new Link("the board", new ToAPathOnTheMachine("/srv/edi/tasks/lamp/board.html")),
                        new Link("the log", new ToAPathOnTheMachine("~/logs/lamp.log")),
                        new Link("the map", new ToAPathOnTheMachine("/srv/maps/cave map.png")));
    }

    @Test
    void readsWebAddressesWrittenAsLinksAutolinksOrBare() {
        assertThat(StepText.piecesOf("Test: Read [the request](https://forge.example.org/team/lamp/pull/7), <https://example.org/a> and https://example.org/b."))
                .filteredOn(Link.class::isInstance)
                .containsExactly(new Link("the request", new ToTheWeb("https://forge.example.org/team/lamp/pull/7")),
                        new Link("https://example.org/a", new ToTheWeb("https://example.org/a")),
                        new Link("https://example.org/b", new ToTheWeb("https://example.org/b")));
    }

    @Test
    void readsCodeSpansAndKnowsWhichNameAPathOnTheMachine() {
        assertThat(StepText.piecesOf("Do: Run `edi up` and keep ``/srv/edi/a`b.txt``, `~/notes/lamp.txt`, `~/lamp.log`, `/srv` and `config/lamp.yml`."))
                .filteredOn(Code.class::isInstance)
                .map(Code.class::cast)
                .extracting(Code::code, Code::namesAPathOnTheMachine)
                .containsExactly(tuple("edi up", false), tuple("/srv/edi/a`b.txt", true),
                        tuple("~/notes/lamp.txt", true), tuple("~/lamp.log", true), tuple("/srv", false), tuple("config/lamp.yml", false));
    }

    @Test
    void keepsALinkInsideACodeSpanAsCode() {
        assertThat(StepText.piecesOf("Do: Keep `[x](#y)` as written.")).containsExactly(new Prose("Do: Keep "), new Code("[x](#y)"), new Prose(" as written."));
    }

    @Test
    void keepsACodeSpanInsideTheWordsOfALinkPartOfTheLink() {
        assertThat(StepText.piecesOf("Do: Read [the `lamp` guide](docs/lamps.md) first."))
                .contains(new Link("the `lamp` guide", new ToARepositoryFile("docs/lamps.md")));
    }

    @Test
    void readsALongStepAndALongPathWithoutBacktrackingOrOverflowingTheStack() {
        String longPath = "/srv" + "/lamp".repeat(50_000);
        String unclosedTicks = "Do: Check `` the lamp " + "and its wick ".repeat(50_000);

        assertThat(StepText.piecesOf("Do: Keep `" + longPath + "` safe.")).filteredOn(Code.class::isInstance).map(Code.class::cast)
                .allMatch(Code::namesAPathOnTheMachine);
        assertThat(StepText.piecesOf(unclosedTicks)).containsExactly(new Prose(unclosedTicks));
    }
}
