package io.github.ythibos.edi.domain.delivery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.testing.DeliveryNotes;

class DeliveryNoteTest {

    @Test
    void readsTheNumberedStepsOfTheAfterTheMergeSectionJoiningTheirIndentedContinuations() {
        DeliveryNote note = DeliveryNotes.read("""
                # Delivery note

                ## What changed

                - The lamp is fitted.

                ## After the merge

                1. Run `edi up` so the core loads the new store.
                2. Watch the next two merges and confirm the cancelled jobs,
                   then close the follow-up.
                3. Tell the crew.

                worked: 2026-11-18T11:00 -> 2026-11-18T11:11 = 0h11m
                """);

        assertThat(note.stepsAfterLanding()).extracting(WrittenStep::text).containsExactly("Run `edi up` so the core loads the new store.",
                "Watch the next two merges and confirm the cancelled jobs, then close the follow-up.", "Tell the crew.");
        assertThat(note.landingOrder()).isNull();
    }

    @Test
    void readsTheStepsOfItsSubsectionsTooAndStopsAtTheNextSectionOfItsLevel() {
        DeliveryNote note = DeliveryNotes.read("""
                ## After the merge

                1. Run the migration.
                2. Restart the core.

                ### On the desktop

                3. Restart there too.

                ## Merge order

                Merges after #329 (V34).

                ## Evidence

                - Tests pass.
                worked: 2026-11-18T11:00 -> 2026-11-18T11:11 = 0h11m
                """);

        assertThat(note.stepsAfterLanding()).extracting(WrittenStep::text).containsExactly("Run the migration.", "Restart the core.", "Restart there too.");
        assertThat(note.landingOrder()).isEqualTo("Merges after #329 (V34).");
    }

    @Test
    void readsAFencedBlockIndentedUnderAStepAsOneCodeSpanOfItsText() {
        DeliveryNote note = DeliveryNotes.read("""
                ## After the merge

                1. Do: Run the migration on the test server:
                   ```bash
                   psql -f migrate.sql > out.txt
                   ```
                2. Do: Add the lamp worker to the crew file:
                   ```yaml
                   workers:
                     - name: lamp
                   ```
                """);

        assertThat(note.stepsAfterLanding()).extracting(WrittenStep::text).containsExactly(
                "Run the migration on the test server: `psql -f migrate.sql > out.txt`",
                "Add the lamp worker to the crew file: `workers: - name: lamp`");
        assertThat(note.stepsAfterLanding()).allSatisfy(step -> assertThat(step.checklist()).isEmpty());
        assertThat(note.linesOutsideTheStepsFormat()).isEmpty();
    }

    @Test
    void readsAFencedBlockUnderAChecklistItemAsPartOfThatItem() {
        DeliveryNote note = DeliveryNotes.read("""
                ## After the merge

                1. Do: Check the new routes on the test server:
                   - the lamp route answers
                     ```
                     curl -s `hostname`/lamp
                     ```
                """);

        assertThat(note.stepsAfterLanding().getFirst().checklist()).containsExactly("the lamp route answers `` curl -s `hostname`/lamp ``");
    }

    @Test
    void endsAnUnclosedFenceUnderAStepAtTheNextStepSoNoStepIsDropped() {
        DeliveryNote note = DeliveryNotes.read("""
                ## After the merge

                1. Do: Run the migration on the test server:
                   ```bash
                   psql -f migrate.sql
                2. Do: Restart the gateway on the test server.
                """);

        assertThat(note.stepsAfterLanding()).extracting(WrittenStep::text).containsExactly(
                "Run the migration on the test server: `psql -f migrate.sql`",
                "Restart the gateway on the test server.");
        assertThat(note.linesOutsideTheStepsFormat()).isEmpty();
    }

    @Test
    void endsAnUnclosedFenceUnderAStepBeforeTheNextHeadingSoTheNoteKeepsItsSections() {
        DeliveryNote note = DeliveryNotes.read("""
                ## After the merge

                1. Word (server): Run the migration on the test server:
                   ```bash
                   psql -f migrate.sql
                2. Word (server): Restart the gateway on the test server, as [the note says](#good-to-know-after-the-merge).

                ## Good to know after the merge

                - The laptop needs nothing.
                """);

        assertThat(note.statesTheStepsAfterLanding()).isTrue();
        assertThat(note.stepsAfterLanding()).extracting(WrittenStep::text).containsExactly(
                "Run the migration on the test server: `psql -f migrate.sql`",
                "Restart the gateway on the test server, as [the note says](#good-to-know-after-the-merge).");
        assertThat(note.goodToKnow()).containsExactly("The laptop needs nothing.");
        assertThat(StepTextRules.gapsIn(note, List.of(), List.of())).isEmpty();
    }

    @Test
    void keepsTheCodeOfAnUnclosedFenceThatRunsToTheEndOfTheSectionInItsStep() {
        DeliveryNote note = DeliveryNotes.read("""
                ## After the merge

                1. Do: Run the migration on the test server:
                   ```bash
                   psql -f migrate.sql
                """);

        assertThat(note.stepsAfterLanding()).extracting(WrittenStep::text).containsExactly(
                "Run the migration on the test server: `psql -f migrate.sql`");
    }

    @Test
    void closesTheCodeUnderAStepAtAClosingFenceLessIndentedThanItsOpeningOne() {
        DeliveryNote note = DeliveryNotes.read("""
                ## After the merge

                1. Word (server): Run the migration on the test server:
                   ```bash
                   psql -f migrate.sql
                ```
                2. Word (server): Check the log on the test server:
                   ```sh
                   cat out.txt
                   ```
                """);

        assertThat(note.stepsAfterLanding()).extracting(WrittenStep::text).containsExactly(
                "Run the migration on the test server: `psql -f migrate.sql`",
                "Check the log on the test server: `cat out.txt`");
        assertThat(note.linesOutsideTheStepsFormat()).isEmpty();
        assertThat(StepTextRules.gapsIn(note, List.of(), List.of())).isEmpty();
    }

    @Test
    void addsNothingToAStepForAnEmptyFencedBlockUnderIt() {
        DeliveryNote note = DeliveryNotes.read("""
                ## After the merge

                1. Do: Restart the gateway on the test server.
                   ```

                   ```
                """);

        assertThat(note.stepsAfterLanding()).extracting(WrittenStep::text).containsExactly("Restart the gateway on the test server.");
    }

    @Test
    void readsAFencedCommentAsALineOutsideTheStepsRatherThanAsAHeadingThatEndsTheSection() {
        DeliveryNote note = DeliveryNotes.read("""
                ## After the merge

                1. Restart the core:

                ```bash
                # restart the core
                edi up
                ```

                2. Tell the crew.

                ## Evidence

                - Tests pass.
                """);

        assertThat(note.stepsAfterLanding()).extracting(WrittenStep::text).containsExactly("Restart the core:", "Tell the crew.");
        assertThat(note.linesOutsideTheStepsFormat()).containsExactly("# restart the core", "edi up");
    }

    @Test
    void writesEachAdditionWithoutItsDecisionAndLeavesTheRestOfTheNoteAsItIs() {
        String note = """
                The lamp is fitted, as D212: a dimmer was asked.

                ## Added beyond the item

                - D212: a dimmer on the hall switch
                  * D214: the lamp's colour on the hall page

                ### Measured

                - D215: a brighter bulb

                ```text
                - D216: kept in its fence
                ```

                ## After the merge

                1. Do: Read D217: on the desktop before the restart.
                """;

        assertThat(DeliveryNote.asAProjectsReadersSeeIt(note)).isEqualTo("""
                The lamp is fitted, as D212: a dimmer was asked.

                ## Added beyond the item

                - a dimmer on the hall switch
                  * the lamp's colour on the hall page

                ### Measured

                - a brighter bulb

                ```text
                - D216: kept in its fence
                ```

                ## After the merge

                1. Do: Read D217: on the desktop before the restart.""");
    }

    @Test
    void findsNothingInANoteWithoutEitherSection() {
        DeliveryNote note = DeliveryNotes.read("# Delivery note\n\n## What changed\n\n- The lamp is fitted.\n\nworked: 2026-11-18T11:00 -> 2026-11-18T11:11 = 0h11m\n");

        assertThat(note).isEqualTo(new DeliveryNote(List.of(), List.of(), List.of(), null, false, List.of(), List.of("delivery-note", "what-changed"), null,
                AdditionsStatement.UNWRITTEN, StopsLeftOut.NONE, CriteriaAccount.UNWRITTEN));
    }

    @Test
    void readsTheSingleLineNothingAsASectionWithoutSteps() {
        DeliveryNote note = DeliveryNotes.read("""
                ## After the merge

                Nothing.

                worked: 2026-11-18T11:00 -> 2026-11-18T11:11 = 0h11m
                """);

        assertThat(note.stepsAfterLanding()).isEmpty();
        assertThat(note.statesTheStepsAfterLanding()).isTrue();
    }

    @Test
    void statesTheStepsWhenTheSectionNumbersThem() {
        DeliveryNote note = DeliveryNotes.read("## After the merge\n\n1. Run the script.\n2. Restart the gateway.\n");

        assertThat(note.stepsAfterLanding()).extracting(WrittenStep::text).containsExactly("Run the script.", "Restart the gateway.");
        assertThat(note.statesTheStepsAfterLanding()).isTrue();
    }

    @Test
    void doesNotStateTheStepsWhenTheSectionIsMissingOrEmpty() {
        assertThat(DeliveryNotes.read("## What changed\n\n- The lamp is fitted.\n").statesTheStepsAfterLanding()).isFalse();
        assertThat(DeliveryNotes.read("## After the merge\n\n## Evidence\n\n- Tests pass.\n").statesTheStepsAfterLanding()).isFalse();
        assertThat(DeliveryNote.BLANK.statesTheStepsAfterLanding()).isFalse();
    }

    @Test
    void namesTheLinesOfTheSectionThatAreNeitherNumberedStepsNorTheNothingLine() {
        DeliveryNote note = DeliveryNotes.read("## After the merge\n\nThese follow the merge:\n\n1. Run the script.\n- Restart the gateway.\n");

        assertThat(note.statesTheStepsAfterLanding()).isFalse();
        assertThat(note.linesOutsideTheStepsFormat()).containsExactly("These follow the merge:", "- Restart the gateway.");
        assertThat(note.stepsAfterLanding()).extracting(WrittenStep::text).containsExactly("Run the script.");
    }

    @Test
    void refusesNoneAndNothingWithAStepAndAnyOtherSpellingOfTheNothingLine() {
        assertThat(DeliveryNotes.read("## After the merge\n\nNone.\n").linesOutsideTheStepsFormat()).containsExactly("None.");
        assertThat(DeliveryNotes.read("## After the merge\n\nNothing.\n1. Run the script.\n").linesOutsideTheStepsFormat()).containsExactly("Nothing.");
        assertThat(DeliveryNotes.read("## After the merge\n\nnothing.\n").statesTheStepsAfterLanding()).isFalse();
    }

    @Test
    void keepsAnIndentedLineAsTheContinuationOfTheStepAboveIt() {
        DeliveryNote note = DeliveryNotes.read("## After the merge\n\n1. Run the script\n   on the test server.\n2. Restart.\n");

        assertThat(note.statesTheStepsAfterLanding()).isTrue();
        assertThat(note.stepsAfterLanding()).extracting(WrittenStep::text).containsExactly("Run the script on the test server.", "Restart.");
    }

    @Test
    void readsAnIndentedLineAfterABlankLineAsTheContinuationOfTheStepAboveItInTheCheckAndInTheSteps() {
        DeliveryNote note = DeliveryNotes.read("## After the merge\n\n1. Install the mapping on the test server:\n\n   ./install-mapping.sh\n\n2. Restart the gateway.\n");

        assertThat(note.statesTheStepsAfterLanding()).isTrue();
        assertThat(note.stepsAfterLanding()).extracting(WrittenStep::text).containsExactly("Install the mapping on the test server: ./install-mapping.sh", "Restart the gateway.");
    }

    @Test
    void takesOnlyTheSectionTitledExactlyAfterTheMergeOrStepsThatRemainAfterTheMergeAndNotAHeadingThatMerelyContainsTheWords() {
        DeliveryNote note = DeliveryNotes.read("""
                ## Fixed after the merge request's first review

                1. Renamed the port.
                2. Dropped the alias.

                ## after the MERGE

                Nothing.
                """);

        assertThat(note.stepsAfterLanding()).isEmpty();
        assertThat(note.statesTheStepsAfterLanding()).isTrue();
        assertThat(DeliveryNotes.read("## Fixed after the merge request's first review\n\n1. Renamed the port.\n").hasTheSectionAfterLanding()).isFalse();
    }

    @Test
    void readsTheOlderTitleAndTakesTheFirstOfTheTwoTitlesWhenBothExist() {
        assertThat(DeliveryNotes.read("## Steps that remain after the merge\n\n1. Run `edi up`.\n").stepsAfterLanding()).extracting(WrittenStep::text).containsExactly("Run `edi up`.");
        assertThat(DeliveryNotes.read("## Steps that remain after the merge\n\n1. First.\n\n## After the merge\n\n1. Second.\n").stepsAfterLanding())
                .extracting(WrittenStep::text).containsExactly("First.");
    }

    @Test
    void readsTheKindEachStepOpensWithAndKeepsAStepWithoutOneUnmarked() {
        DeliveryNote note = DeliveryNotes.read("## After the merge\n\n1. Test: Open the sitrep page and check the new column.\n2. Do: Run `edi up` on the desktop.\n"
                + "3. Restart the gateway on the test server.\n");

        assertThat(note.stepsAfterLanding()).extracting(WrittenStep::kind, WrittenStep::text).containsExactly(
                tuple(StepKind.TEST, "Open the sitrep page and check the new column."), tuple(StepKind.DO, "Run `edi up` on the desktop."),
                tuple(StepKind.UNMARKED, "Restart the gateway on the test server."));
    }

    @Test
    void keepsAnIndentedListUnderAStepAsItsChecklistWhetherBulletedOrNumbered() {
        DeliveryNote note = DeliveryNotes.read("""
                ## After the merge

                1. Test: Open each page and check that it follows the dark theme:
                   - the sitrep page;
                   - the board page,
                     with its open round.
                2. Do: Restart the core on both machines:
                   1. on the desktop;
                   2. on the laptop.
                3. Do: Tell the crew that the theme changed.
                """);

        assertThat(note.statesTheStepsAfterLanding()).isTrue();
        assertThat(note.stepsAfterLanding()).extracting(WrittenStep::text, WrittenStep::checklist).containsExactly(
                tuple("Open each page and check that it follows the dark theme:", List.of("the sitrep page;", "the board page, with its open round.")),
                tuple("Restart the core on both machines:", List.of("on the desktop;", "on the laptop.")),
                tuple("Tell the crew that the theme changed.", List.of()));
    }

    @Test
    void wordsAStepWithItsChecklistOnOneLineWithoutTheClosingPunctuationOfEachItem() {
        DeliveryNote note = DeliveryNotes.read("""
                ## After the merge

                1. Test: Open each page and check that it follows the dark theme:
                   - the sitrep page;
                   - the board page, with its open round.
                """);

        assertThat(note.stepsAfterLanding()).extracting(WrittenStep::wording)
                .containsExactly("Test: Open each page and check that it follows the dark theme: (the sitrep page; the board page, with its open round)");
        assertThat(note.stepsAfterLanding().getFirst().checklist()).containsExactly("the sitrep page;", "the board page, with its open round.");
    }

    @Test
    void readsStepsThatAreAllIndentedAlikeAsStepsOfTheirOwnWithoutAChecklist() {
        DeliveryNote note = DeliveryNotes.read("""
                ## After the merge

                  1. Do: Restart the gateway on the test server.
                  2. Do: Run the migration on the desktop machine.
                """);

        assertThat(note.statesTheStepsAfterLanding()).isTrue();
        assertThat(note.stepsAfterLanding()).extracting(WrittenStep::text, WrittenStep::checklist).containsExactly(
                tuple("Restart the gateway on the test server.", List.of()), tuple("Run the migration on the desktop machine.", List.of()));
    }

    @Test
    void readsTheBulletsOfTheGoodToKnowSectionAsNotesAndNeverAsSteps() {
        DeliveryNote note = DeliveryNotes.read("""
                ## After the merge

                1. Do: Run `edi up` on the desktop so the core loads the new store.

                ## Good to know after the merge

                - The next change to the store adds a column,
                  so the migration takes a second longer.
                - Nothing else changes on the laptop.
                """);

        assertThat(note.stepsAfterLanding()).hasSize(1);
        assertThat(note.goodToKnow()).containsExactly("The next change to the store adds a column, so the migration takes a second longer.",
                "Nothing else changes on the laptop.");
    }

    @Test
    void namesTheAnchorOfEachHeadingAsTheForgeLinksIt() {
        DeliveryNote note = DeliveryNotes.read("# Delivery note\n\n## What's new: the `lamp`\n\n## Evidence\n\n## Evidence\n\n```\n# not a heading\n```\n");

        assertThat(note.headingAnchors()).containsExactly("delivery-note", "whats-new-the-lamp", "evidence", "evidence-1");
    }

    @Test
    void takesItsAnchorsFromTheHeadingsItIsGivenAndFindsTheStepsByTheirText() {
        DeliveryNote note = DeliveryNote.of("Evidence\n--------\n\n## After the merge\n\n- Run `edi up`.\n",
                List.of(new NoteHeading("Evidence", "evidence"), new NoteHeading(" After the Merge ", "after-the-merge")));

        assertThat(note.headingAnchors()).containsExactly("evidence", "after-the-merge");
        assertThat(note.anchorOfTheSteps()).isEqualTo("after-the-merge");
    }

    @Test
    void namesTheAnchorOfTheHeadingOfItsStepsAfterTheMerge() {
        DeliveryNote note = DeliveryNotes.read("# Delivery note\n\n## Evidence\n\n## Steps that remain after the merge\n\n- Run `edi up`.\n");

        assertThat(note.anchorOfTheSteps()).isEqualTo("steps-that-remain-after-the-merge");
    }
}
