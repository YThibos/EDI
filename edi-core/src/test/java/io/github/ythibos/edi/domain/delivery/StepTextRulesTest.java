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

                1. Do: Run `edi up` on the desktop so the core loads the new store.
                2. Test: Open [the sitrep page](http://localhost:8080) and check that the new column shows each step's kind.
                3. Do: Delete `cache/old-index.json` on the test server before the next run.
                4. Do: Read the evidence in [the evidence section](#evidence) of this note.
                   - the unit tests;
                   - the end-to-end check.

                ## Evidence

                - Tests pass.
                """);

        assertThat(StepTextRules.gapsIn(note, List.of())).isEmpty();
    }

    @Test
    void refusesAStepThatOpensWithNeitherKindAndWritesItAsBoth() {
        assertThat(gapsOf("Restart the gateway on the test server.")).containsExactly("step 1 after the merge opens with neither `Test:` nor `Do:`,"
                + " so write `Do: Restart the gateway on the test server.` when the captain acts,"
                + " or `Test: Restart the gateway on the test server.` when the captain checks");
    }

    @Test
    void quotesTheRewriteOfAStepThatHoldsACodeSpanAsOneSpan() {
        assertThat(gapsOf("Run `edi up` on the desktop so the core loads the new store.")).containsExactly(
                "step 1 after the merge opens with neither `Test:` nor `Do:`,"
                        + " so write `` Do: Run `edi up` on the desktop so the core loads the new store. `` when the captain acts,"
                        + " or `` Test: Run `edi up` on the desktop so the core loads the new store. `` when the captain checks");
    }

    @ParameterizedTest
    @ValueSource(strings = {"above", "Below", "EARLIER", "previous", "the following", "The  following", "that directory", "this directory"})
    void refusesAStepThatPointsElsewhereWhateverTheCaseOfItsWord(String pointer) {
        assertThat(gapsOf("Do: Run the scripts named " + pointer + " on the server.")).containsExactly("step 1 after the merge points elsewhere with `"
                + pointer + "`, so name in the step itself what it points at, or link to it with a link that opens,"
                + " as in \"Do: Restart the gateway on the test server so it loads the new mapping.\"");
    }

    @Test
    void takesAPointerOnlyAsAWholeWordOutsideCodeSpansAndLinks() {
        assertThat(gapsOf("Do: Run `cleanup --above` on the server, then check [the list above](https://example.org/list) and the previously failing job."))
                .isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Do: `docs/notes/the-store.md`", "Do: Restart the gateway.", "Do: Run `edi up` [here](https://example.org/up)."})
    void refusesAStepWithFewerThanFourWordsOutsideCodeSpansAndLinks(String step) {
        assertThat(gapsOf(step)).containsExactly("step 1 after the merge has fewer than 4 words outside code spans and links,"
                + " so say the act in a sentence, with the folder or file it works on as a code span,"
                + " as in \"Do: Review the new mapping in `config/mapping.yml` before the next release.\"");
    }

    @ParameterizedTest
    @ValueSource(strings = {"notes/store.md", "board.HTML", "guide.pdf", "shot.png", "~/.edi/out.txt", "package.json"})
    void refusesAStepThatNamesADocumentPathOutsideALink(String path) {
        assertThat(gapsOf("Do: Read " + path + " before you restart the core.")).containsExactly("step 1 after the merge names `" + path
                + "` outside a link, so link to the document with a link that opens,"
                + " as in \"Do: Read [the migration guide](https://example.org/migration) before the restart.\","
                + " or put the path in a code span when the act works on it, as in \"Do: Delete `cache/old-index.json` on the test server.\"");
    }

    @Test
    void takesAFencedBlockUnderAStepAsCodeRatherThanProse() {
        assertThat(gapsOf("Do: Run the migration on the test server:\n   ```\n   psql -f migrate.sql > out.txt\n   cat below.json\n   ```")).isEmpty();
    }

    @Test
    void takesAPathInACodeSpanOfAnyNumberOfBackticksAsTheObjectOfTheAct() {
        assertThat(gapsOf("Do: Delete ``cache/old-index.json`` and `notes/draft.md` on the test server.")).isEmpty();
    }

    @Test
    void refusesADocumentPathInAStepsChecklistToo() {
        assertThat(gapsOf("Do: Review the three new mappings on the test server:\n   - mapping.json\n   - `routes.json`"))
                .singleElement().asString().startsWith("step 1 after the merge names `mapping.json` outside a link");
    }

    @Test
    void refusesALinkToAHeadingTheNoteDoesNotHaveNamingTheHeadingsItHas() {
        DeliveryNote note = DeliveryNotes.read("## After the merge\n\n1. Do: Run the checks in [the checks](#checks) on the desktop.\n\n## Evidence\n\n- Tests.\n");

        assertThat(inWords(StepTextRules.gapsIn(note, List.of()))).containsExactly("step 1 after the merge links to `#checks`, which no heading of this"
                + " note has, so link to one of the note's headings, `#after-the-merge`, `#evidence`, or say in the step itself what the link points at");
    }

    @Test
    void refusesTwoStepsOfOneNoteThatDifferOnlyInCaseOrWhitespace() {
        DeliveryNote note = DeliveryNotes.read("## After the merge\n\n1. Do: Run `edi up` on the desktop machine.\n"
                + "2. Test: Open the sitrep page and check the column.\n3. Do: run `edi up`  on the Desktop machine.\n");

        assertThat(inWords(StepTextRules.gapsIn(note, List.of())))
                .containsExactly("step 3 after the merge repeats step 1, so drop it, since step 1 asks it already");
    }

    @Test
    void refusesAStepEqualToAnOpenStepOfAnotherTaskBesideIt() {
        StepAfterLanding open = new StepAfterLanding(HANG_LAMP, 2, WrittenStep.unmarked("Run `edi up` on the desktop machine."));

        assertThat(inWords(StepTextRules.gapsIn(note("Do: RUN `edi up` on the desktop   machine."), List.of(open)))).containsExactly(
                "step 1 after the merge repeats the open step `step:hang-lamp:2` of another slice of its ticket, or on an evergreen key another task on that key,"
                        + " so drop it, since the captain's list holds that step until it is ticked");
    }

    @Test
    void passesTwoStepsOfOneNoteThatShareTheirTextButNotTheirKindOrTheirChecklist() {
        DeliveryNote note = DeliveryNotes.read("""
                ## After the merge

                1. Do: Restart the gateway on the test server.
                2. Test: Restart the gateway on the test server.
                3. Test: Open each page and check that it follows the dark theme:
                   - the sitrep page;
                   - the board page.
                4. Test: Open each page and check that it follows the dark theme:
                   - the settings page.
                """);

        assertThat(StepTextRules.gapsIn(note, List.of())).isEmpty();
    }

    @Test
    void passesAStepWhoseChecklistDiffersFromThatOfAnOpenStepWithTheSameLeadIn() {
        WrittenStep themed = new WrittenStep(StepKind.TEST, "Open each page and check that it follows the dark theme:",
                List.of("the sitrep page;", "the board page."));
        DeliveryNote note = DeliveryNotes.read("## After the merge\n\n1. Test: Open each page and check that it follows the dark theme:\n"
                + "   - the settings page.\n");

        assertThat(StepTextRules.gapsIn(note, List.of(new StepAfterLanding(HANG_LAMP, 1, themed)))).isEmpty();
    }

    @Test
    void refusesAStepOfEitherKindEqualToAnUnmarkedOpenStepWithTheSameTextAndChecklist() {
        StepAfterLanding open = new StepAfterLanding(HANG_LAMP, 3,
                new WrittenStep(StepKind.UNMARKED, "Restart the core on both machines:", List.of("on the desktop;", "on the laptop.")));
        DeliveryNote note = DeliveryNotes.read("## After the merge\n\n1. Test: Restart the core on both  machines:\n   1. On the desktop;\n"
                + "   2. on the laptop.\n");

        assertThat(StepTextRules.gapsIn(note, List.of(open))).extracting(StepGap::step, StepGap::breaks).containsExactly(tuple(1,
                "repeats the open step `step:hang-lamp:3` of another slice of its ticket, or on an evergreen key another task on that key"));
    }

    @Test
    void namesEveryBrokenStepAndEveryRuleItBreaksAtOnce() {
        DeliveryNote note = DeliveryNotes.read("## After the merge\n\n1. See above.\n2. Do: Restart the gateway on the test server.\n3. Test: notes.md\n");

        assertThat(StepTextRules.gapsIn(note, List.of())).extracting(StepGap::step, StepGap::breaks).containsExactly(
                tuple(1, "opens with neither `Test:` nor `Do:`"),
                tuple(1, "points elsewhere with `above`"),
                tuple(1, "has fewer than 4 words outside code spans and links"),
                tuple(3, "has fewer than 4 words outside code spans and links"),
                tuple(3, "names `notes.md` outside a link"));
    }

    private static List<String> gapsOf(String step) {
        return inWords(StepTextRules.gapsIn(note(step), List.of()));
    }

    private static DeliveryNote note(String step) {
        return DeliveryNotes.read("## After the merge\n\n1. " + step + "\n");
    }

    private static List<String> inWords(List<StepGap> gaps) {
        return gaps.stream().map(StepGap::inWords).toList();
    }
}
