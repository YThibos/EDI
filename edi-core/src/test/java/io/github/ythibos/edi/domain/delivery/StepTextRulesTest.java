package io.github.ythibos.edi.domain.delivery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.testing.DeliveryNotes;

class StepTextRulesTest {

    private static final TaskId HANG_LAMP = new TaskId("hang-lamp");

    @Test
    void passesStepsThatEachStandOnTheirOwn() {
        DeliveryNote note = DeliveryNotes.read("""
                ## After the merge

                1. Word (server): Run `harbour load` on the desktop so the core loads the new store.
                2. Look (looks): Open [the sitrep page](http://localhost:8080) and check that the new column shows each step's kind.
                3. Word (server): Delete `cache/old-index.json` on the test server before the next run.
                4. Word (server): Read the evidence in [the evidence section](#evidence) of this note.
                   - the unit tests;
                   - the end-to-end check.

                ## Evidence

                - Tests pass.
                """);

        assertThat(StepTextRules.gapsIn(note, List.of(), List.of())).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"above", "Below", "EARLIER", "previous", "the following", "The  following", "that directory", "this directory"})
    void refusesAStepThatPointsElsewhereWhateverTheCaseOfItsWord(String pointer) {
        assertThat(gapsOf("Word (server): Run the scripts named " + pointer + " on the server.")).containsExactly("step 1 after the merge points elsewhere with `"
                + pointer + "`, so name in the step itself what it points at, or link to it with a link that opens,"
                + " as in \"Word (server): Restart the gateway on the test server so it loads the new mapping.\"");
    }

    @Test
    void takesAPointerOnlyAsAWholeWordOutsideCodeSpansAndLinks() {
        assertThat(gapsOf("Word (server): Run `cleanup --above` on the server, then check [the list above](https://example.org/list) and the previously failing job."))
                .isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Word (server): `docs/notes/the-store.md`", "Word (server): Restart the gateway.", "Word (server): Run `harbour load` [here](https://example.org/up)."})
    void refusesAStepWithFewerThanFourWordsOutsideCodeSpansAndLinks(String step) {
        assertThat(gapsOf(step)).containsExactly("step 1 after the merge has fewer than 4 words outside code spans and links,"
                + " so say the act in a sentence, with the folder or file it works on as a code span,"
                + " as in \"Look (reads): Review the new wording in `config/notices.yml` before the next release.\"");
    }

    @ParameterizedTest
    @ValueSource(strings = {"notes/store.md", "board.HTML", "guide.pdf", "shot.png", "~/.edi/out.txt", "package.json"})
    void refusesAStepThatNamesADocumentPathOutsideALink(String path) {
        assertThat(gapsOf("Word (server): Read " + path + " before you restart the core.")).containsExactly("step 1 after the merge names `" + path
                + "` outside a link, so link to the document with a link that opens,"
                + " as in \"Look (reads): Read [the notice](https://example.org/notice) before it is sent.\","
                + " or put the path in a code span when the act works on it, as in \"Word (deletion): Delete `cache/old-index.json` on the test server.\"");
    }

    @Test
    void takesAFencedBlockUnderAStepAsCodeRatherThanProse() {
        assertThat(gapsOf("Word (server): Run the migration on the test server:\n   ```\n   psql -f migrate.sql > out.txt\n   cat below.json\n   ```")).isEmpty();
    }

    @Test
    void takesAPathInACodeSpanOfAnyNumberOfBackticksAsTheObjectOfTheAct() {
        assertThat(gapsOf("Word (server): Delete ``cache/old-index.json`` and `notes/draft.md` on the test server.")).isEmpty();
    }

    @Test
    void refusesADocumentPathInAStepsChecklistToo() {
        assertThat(gapsOf("Word (server): Review the three new mappings on the test server:\n   - mapping.json\n   - `routes.json`"))
                .singleElement().asString().startsWith("step 1 after the merge names `mapping.json` outside a link");
    }

    @Test
    void refusesALinkToAHeadingTheNoteDoesNotHaveNamingTheHeadingsItHas() {
        DeliveryNote note = DeliveryNotes.read("## After the merge\n\n1. Word (server): Run the checks in [the checks](#checks) on the desktop.\n\n## Evidence\n\n- Tests.\n");

        assertThat(inWords(StepTextRules.gapsIn(note, List.of(), List.of()))).containsExactly("step 1 after the merge links to `#checks`, which no heading of this"
                + " note has, so link to one of the note's headings, `#after-the-merge`, `#evidence`, or say in the step itself what the link points at");
    }

    @Test
    void passesAStopKeptWordForWordWhoseLinkOpensInTheNoteThatWroteIt() {
        WrittenStep stop = new WrittenStep(StepKind.LOOK, "looks", "See the lamp as [the checks](#checks) show it, above the quay.", List.of());
        DeliveryNote note = note("Look (looks): See the lamp as [the checks](#checks) show it, above the quay.");

        assertThat(StepTextRules.gapsIn(note, List.of(), List.of(new StepAfterLanding(HANG_LAMP, 1, stop)))).isEmpty();
        assertThat(StepTextRules.gapsIn(note, List.of(), List.of())).hasSize(2);
    }

    @Test
    void refusesTwoStepsOfOneNoteThatDifferOnlyInCaseOrWhitespace() {
        DeliveryNote note = DeliveryNotes.read("## After the merge\n\n1. Word (server): Run `harbour load` on the desktop machine.\n"
                + "2. Look (looks): Open the sitrep page and check the column.\n3. Word (server): run `harbour load`  on the Desktop machine.\n");

        assertThat(inWords(StepTextRules.gapsIn(note, List.of(), List.of())))
                .containsExactly("step 3 after the merge repeats step 1, so drop it, since step 1 asks it already");
    }

    @Test
    void refusesAStepEqualToAnOpenStepOfAnotherTaskBesideIt() {
        StepAfterLanding open = new StepAfterLanding(HANG_LAMP, 2, WrittenStep.unmarked("Run `harbour load` on the desktop machine."));

        assertThat(inWords(StepTextRules.gapsIn(note("Word (server): RUN `harbour load` on the desktop   machine."), List.of(open), List.of()))).containsExactly(
                "step 1 after the merge repeats the open step `step:hang-lamp:2` of another ship of its ticket, or on an evergreen key another task on that key,"
                        + " so drop it, since that step stays open until it is ticked");
    }

    @Test
    void passesTwoStepsOfOneNoteThatShareTheirTextButNotTheirKindOrTheirChecklist() {
        DeliveryNote note = DeliveryNotes.read("""
                ## After the merge

                1. Word (server): Restart the gateway on the test server.
                2. Look (looks): Restart the gateway on the test server.
                3. Look (looks): Open each page and check that it follows the dark theme:
                   - the sitrep page;
                   - the board page.
                4. Look (looks): Open each page and check that it follows the dark theme:
                   - the settings page.
                """);

        assertThat(StepTextRules.gapsIn(note, List.of(), List.of())).isEmpty();
    }

    @Test
    void passesAStepWhoseChecklistDiffersFromThatOfAnOpenStepWithTheSameLeadIn() {
        WrittenStep themed = new WrittenStep(StepKind.LOOK, "looks", "Open each page and check that it follows the dark theme:",
                List.of("the sitrep page;", "the board page."));
        DeliveryNote note = DeliveryNotes.read("## After the merge\n\n1. Look (looks): Open each page and check that it follows the dark theme:\n"
                + "   - the settings page.\n");

        assertThat(StepTextRules.gapsIn(note, List.of(new StepAfterLanding(HANG_LAMP, 1, themed)), List.of())).isEmpty();
    }

    @Test
    void refusesAStepOfEitherKindEqualToAnUnmarkedOpenStepWithTheSameTextAndChecklist() {
        StepAfterLanding open = new StepAfterLanding(HANG_LAMP, 3,
                new WrittenStep(StepKind.UNMARKED, "Restart the core on both machines:", List.of("on the desktop;", "on the laptop.")));
        DeliveryNote note = DeliveryNotes.read("## After the merge\n\n1. Look (looks): Restart the core on both  machines:\n   1. On the desktop;\n"
                + "   2. on the laptop.\n");

        assertThat(StepTextRules.gapsIn(note, List.of(open), List.of())).extracting(StepGap::step, StepGap::breaks).containsExactly(tuple(1,
                "repeats the open step `step:hang-lamp:3` of another ship of its ticket, or on an evergreen key another task on that key"));
    }

    @Test
    void namesEveryBrokenStepAndEveryRuleItBreaksAtOnce() {
        DeliveryNote note = DeliveryNotes.read("## After the merge\n\n1. See above.\n2. Word (server): Restart the gateway on the test server.\n3. Look (looks): notes.md\n");

        assertThat(StepTextRules.gapsIn(note, List.of(), List.of())).extracting(StepGap::step, StepGap::breaks).containsExactly(
                tuple(1, "does not say whom it needs"),
                tuple(1, "points elsewhere with `above`"),
                tuple(1, "has fewer than 4 words outside code spans and links"),
                tuple(3, "has fewer than 4 words outside code spans and links"),
                tuple(3, "names `notes.md` outside a link"));
    }

    @Test
    void refusesACheckThatAnotherShipOfTheTicketLeftOpenWithThePrimary() {
        StepAfterLanding open = new StepAfterLanding(HANG_LAMP, 1, new WrittenStep(StepKind.CHECK, "`edi health` -> it names the worker user", List.of()));

        assertThat(StepTextRules.gapsIn(note("Check: `edi health` -> it names the worker user"), List.of(open), List.of())).extracting(StepGap::breaks)
                .containsExactly("repeats the open step `step:hang-lamp:1` of another ship of its ticket, or on an evergreen key another task on that key");
    }

    private static List<String> gapsOf(String step) {
        return inWords(StepTextRules.gapsIn(note(step), List.of(), List.of()));
    }

    private static DeliveryNote note(String step) {
        return DeliveryNotes.read("## After the merge\n\n1. " + step + "\n");
    }

    private static List<String> inWords(List<StepGap> gaps) {
        return gaps.stream().map(StepGap::inWords).toList();
    }
}
